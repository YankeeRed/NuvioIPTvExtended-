package com.nuvio.app.features.torrentsearch

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.debrid.DebridMagnetBuilder
import com.nuvio.app.features.debrid.TorboxApiClient
import com.nuvio.app.features.debrid.encodePathSegment
import com.nuvio.app.features.debrid.queryString
import com.nuvio.app.features.search.EverythingKind
import com.nuvio.app.features.search.EverythingSearch
import com.nuvio.app.features.usenet.UsenetXml
import com.nuvio.app.features.usenet.UsenetXmlElement
import com.nuvio.app.features.usenet.httpUrlOrNull
import com.nuvio.app.features.usenet.resolveLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A torrent to hand over: [magnet] is null when only its [file] works. */
internal class TorrentToAdd(val magnet: String?, val file: ByteArray?)

internal sealed interface TorboxAddResult {
    /** What TorBox calls the torrent; it may leave either out. */
    data class Added(val id: String? = null, val hash: String? = null) : TorboxAddResult
    data class Refused(val reason: String?) : TorboxAddResult
}

/** Asks Prowlarr, Jackett or a Torznab feed. Failures are [TorrentSearchException]s, which name no key or link. */
internal object TorrentSearchClient {
    private const val ANSWER_MAX_BYTES = 12 * 1024 * 1024
    private const val TORRENT_MAX_BYTES = 12 * 1024 * 1024
    private const val MAX_REDIRECTS = 5
    private val hashPattern = Regex("[0-9a-fA-F]{40}")

    suspend fun search(source: TorrentSearchSource, query: String): List<TorrentHit> = guarded {
        when (source.type) {
            TorrentSearchType.Prowlarr -> prowlarrHits(
                get(source, "/api/v1/search?" + queryString("query" to query, "type" to "search", "limit" to "100")),
            )
            else -> torznabHits(
                get(source, torznabPath(source) + "?" + queryString("t" to "search", "q" to query, "limit" to "100", "apikey" to source.apiKey)),
                source.label,
            )
        }
    }

    /** How many torrent sites the source searches; null when it doesn't say. */
    suspend fun test(source: TorrentSearchSource): Int? = guarded {
        when (source.type) {
            TorrentSearchType.Prowlarr -> (Json.parseToJsonElement(get(source, "/api/v1/indexer")) as JsonArray).count {
                val indexer = it as? JsonObject
                indexer?.text("enable") == "true" && indexer.text("protocol") == "torrent"
            }
            TorrentSearchType.Jackett -> document(
                get(source, torznabPath(source) + "?" + queryString("t" to "indexers", "configured" to "true", "apikey" to source.apiKey)),
            ).elementsNamed("indexer").size
            TorrentSearchType.Torznab -> {
                val root = document(get(source, "?" + queryString("t" to "search", "q" to "test", "limit" to "1", "apikey" to source.apiKey)))
                require(root.localName == "rss")
                null
            }
        }
    }

    /** The magnet link of [hit], or its file when a magnet link wouldn't work. */
    suspend fun torrentOf(hit: TorrentHit): TorrentToAdd = guarded {
        hit.links.firstOrNull(::isMagnet)?.let { return@guarded TorrentToAdd(it, null) }
        val byHash = hit.infoHash?.let { TorrentToAdd(DebridMagnetBuilder.fromHash(it, hit.title), null) }
        val link = hit.links.firstOrNull() ?: return@guarded requireNotNull(byHash)
        try {
            follow(link, hit.title)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            byHash ?: throw error
        }
    }

    suspend fun addToTorbox(apiKey: String, torrent: TorrentToAdd): TorboxAddResult = guarded {
        val response = TorboxApiClient.addTorrent(apiKey, torrent.magnet, torrent.file)
        if (response.isSuccessful && response.body?.success != false) response.body?.data.let { TorboxAddResult.Added(it?.resolvedTorrentId()?.toString(), it?.hash) }
        else TorboxAddResult.Refused(response.body?.detail?.trim()?.take(160)?.ifEmpty { null })
    }

    private suspend fun follow(first: String, title: String): TorrentToAdd {
        var link = first
        repeat(MAX_REDIRECTS) {
            val response = request(link, emptyMap(), TORRENT_MAX_BYTES, followRedirects = false)
            if (response.status in 300..399) {
                val next = response.headers["location"].orEmpty().trim()
                if (isMagnet(next)) return TorrentToAdd(next, null)
                link = requireNotNull(httpUrlOrNull(link)?.resolveLink(next))
                return@repeat
            }
            require(response.status in 200..299)
            val body = response.body.trim()
            if (isMagnet(body)) return TorrentToAdd(body.lineSequence().first(), null)
            val file = requireNotNull(TorrentFile.read(response.bodyBytes))
            val magnet = file.infoHash?.takeUnless { file.isPrivate }?.let { hash ->
                DebridMagnetBuilder.fromHash(hash, file.name ?: title) + file.trackers.joinToString("") { "&tr=" + encodePathSegment(it) }
            }
            return TorrentToAdd(magnet, response.bodyBytes)
        }
        throw TorrentSearchException(TorrentSearchProblem.Answer)
    }

    private fun isMagnet(link: String) = link.startsWith("magnet:?", ignoreCase = true)

    private fun torznabPath(source: TorrentSearchSource) =
        if (source.type == TorrentSearchType.Jackett) "/api/v2.0/indexers/all/results/torznab/api" else ""

    private suspend fun get(source: TorrentSearchSource, path: String): String {
        val headers = if (source.type == TorrentSearchType.Prowlarr) mapOf("X-Api-Key" to source.apiKey) else emptyMap()
        // Redirects aren't followed: they lead to a login page, and would carry the key along.
        val response = request(source.url + path, headers, ANSWER_MAX_BYTES, followRedirects = false)
        when (response.status) {
            in 200..299 -> return response.body
            401, 403 -> throw TorrentSearchException(TorrentSearchProblem.Key)
            else -> throw TorrentSearchException(TorrentSearchProblem.Answer)
        }
    }

    private suspend fun request(url: String, headers: Map<String, String>, maxBytes: Int, followRedirects: Boolean): RawHttpResponse = try {
        httpRequestRaw(
            method = "GET",
            url = url,
            headers = headers + ("Cache-Control" to "no-store"),
            body = "",
            followRedirects = followRedirects,
            maxResponseBodyBytes = maxBytes,
        )
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        throw TorrentSearchException(TorrentSearchProblem.Unreachable)
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = withContext(Dispatchers.Default) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: TorrentSearchException) {
            throw error
        } catch (_: Exception) {
            throw TorrentSearchException(TorrentSearchProblem.Answer)
        }
    }

    internal fun prowlarrHits(json: String): List<TorrentHit> =
        (Json.parseToJsonElement(json) as JsonArray).mapNotNull { element ->
            val release = element as? JsonObject ?: return@mapNotNull null
            if (release.text("protocol").let { it != null && it != "torrent" }) return@mapNotNull null
            hit(
                title = release.text("title"),
                site = release.text("indexer").orEmpty(),
                size = release.text("size")?.toDoubleOrNull()?.toLong(),
                seeders = release.text("seeders")?.toIntOrNull(),
                hash = release.text("infoHash"),
                links = listOf(release.text("magnetUrl"), release.text("guid")?.takeIf(::isMagnet), release.text("downloadUrl")),
                categories = (release["categories"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("id")?.toIntOrNull() },
            )
        }

    internal fun torznabHits(xml: String, label: String): List<TorrentHit> {
        val root = document(xml)
        require(root.localName == "rss")
        return root.elementsNamed("item").mapNotNull { item ->
            fun text(tag: String) = item.elementsNamed(tag).firstOrNull()?.textContent?.trim()?.ifEmpty { null }
            val attributes = item.elementsLocallyNamed("attr").map { it.attribute("name").lowercase() to it.attribute("value") }
            fun attribute(name: String) = attributes.firstOrNull { it.first == name }?.second?.ifEmpty { null }
            val enclosure = item.elementsNamed("enclosure").firstOrNull()
            hit(
                title = text("title"),
                site = text("jackettindexer") ?: text("prowlarrindexer") ?: label,
                size = (text("size") ?: attribute("size") ?: enclosure?.attribute("length"))?.toLongOrNull(),
                seeders = attribute("seeders")?.toIntOrNull(),
                hash = attribute("infohash"),
                links = listOf(
                    attribute("magneturl"), text("guid")?.takeIf(::isMagnet), enclosure?.attribute("url"), text("link"),
                ),
                categories = (item.elementsNamed("category").map { it.textContent.trim() } +
                    attributes.filter { it.first == "category" }.map { it.second }).mapNotNull(String::toIntOrNull),
            )
        }
    }

    private fun hit(
        title: String?, site: String, size: Long?, seeders: Int?, hash: String?, links: List<String?>, categories: List<Int>,
    ): TorrentHit? {
        if (title.isNullOrBlank()) return null
        val infoHash = hash?.trim()?.takeIf(hashPattern::matches)
        val usable = links.filterNotNull().filter { isMagnet(it) || httpUrlOrNull(it) != null }.distinct()
        if (infoHash == null && usable.isEmpty()) return null
        val kind = kindOf(categories, title) ?: return null
        return TorrentHit(title.trim(), site, size?.takeIf { it > 0 }, seeders?.takeIf { it >= 0 }, infoHash, usable, kind)
    }

    /** From the site's categories, else from the name. Null for adult ones, which are left out. */
    internal fun kindOf(categories: List<Int>, title: String): EverythingKind? {
        val known = categories.filter { it in 1000..7999 }
        return when {
            known.any { it / 1000 == 6 } -> null
            3030 in known || known.any { it / 1000 == 7 } -> EverythingKind.Books
            4050 in known || known.any { it / 1000 == 1 } -> EverythingKind.Games
            known.any { it / 1000 == 2 || it / 1000 == 5 } -> EverythingKind.Video
            known.any { it / 1000 == 3 } -> EverythingKind.Music
            else -> EverythingSearch.kindOfName(title)
        }
    }

    private fun document(xml: String): UsenetXmlElement {
        require(!xml.contains("<!DOCTYPE", ignoreCase = true) && !xml.contains("<!ENTITY", ignoreCase = true))
        val root = UsenetXml.parse(xml)
        if (root.localName == "error") {
            val badKey = root.attribute("code").toIntOrNull() in 100..102
            throw TorrentSearchException(if (badKey) TorrentSearchProblem.Key else TorrentSearchProblem.Answer)
        }
        return root
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.ifEmpty { null }
}
