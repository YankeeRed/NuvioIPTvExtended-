package com.nuvio.app.features.downloads

import com.nuvio.app.features.cloud.ReleaseName
import com.nuvio.app.features.debrid.TorboxApiClient
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.search.EverythingKind
import com.nuvio.app.features.streams.STREAM_FILTER_SEASON_PACK
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.namesSeasonPack
import com.nuvio.app.features.streams.releaseResolution
import com.nuvio.app.features.streams.streamPackKind
import com.nuvio.app.features.torrentsearch.TorrentHit
import com.nuvio.app.features.torrentsearch.TorrentSearchClient
import com.nuvio.app.features.torrentsearch.TorrentSearchException
import com.nuvio.app.features.torrentsearch.TorrentSearchProblem
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What was found so far for one season. */
internal data class SeasonPackResults(
    val hits: List<TorrentHit> = emptyList(),
    /** Hashes TorBox has already: those are ready at once. */
    val ready: Set<String> = emptySet(),
    val waiting: Int = 0,
    val hasSites: Boolean = true,
    val problem: TorrentSearchProblem? = null,
) {
    fun isReady(hit: TorrentHit): Boolean = hit.infoHash?.lowercase() in ready

    /** What TorBox has first, then the best picture, then the most seeders. */
    val shown: List<TorrentHit> by lazy {
        mergedPacks(hits).sortedWith(
            compareByDescending<TorrentHit> { isReady(it) }
                .thenByDescending { releaseResolution(it.title)?.removeSuffix("p")?.toIntOrNull() ?: 0 }
                .thenByDescending { it.seeders ?: -1 },
        )
    }
}

/** The same torrent from an add-on and a site is one, with what either of them knows. */
internal fun mergedPacks(hits: List<TorrentHit>): List<TorrentHit> = hits.groupBy { it.key }.values.map { same ->
    same.first().copy(
        sizeBytes = same.firstNotNullOfOrNull { it.sizeBytes },
        seeders = same.mapNotNull { it.seeders }.maxOrNull(),
        links = same.flatMap { it.links }.distinct(),
    )
}

private val SEASONS = Regex("""(?i)\bs(\d{1,2})\s*-\s*s?(\d{1,2})\b|\bseasons?[ ._]*(\d{1,2})\s*(?:-|to|&)\s*(\d{1,2})\b""")
private val COMPLETE_SERIES = Regex("""(?i)\bcomplete[ ._]+(?:tv[ ._]+)?series\b""")

/** Whether a torrent's [name] says that [season] is in it; null when it names no season. */
internal fun packHasSeason(name: String, season: Int): Boolean? {
    SEASONS.find(name)?.let { match ->
        val (from, to) = match.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toInt() }
        if (from <= to) return season in from..to
    }
    ReleaseName.parse(name)?.season?.let { return it == season }
    return if (COMPLETE_SERIES.containsMatchIn(name)) true else null
}

/** What a show is searched by: many torrents leave out what follows a colon. */
internal fun packNames(show: String): List<String> =
    listOf(show, show.substringBefore(": "), show.substringBefore(" - ")).map { name -> name.replace('\u2019', '\'').trim() }.filter { it.isNotEmpty() }.distinct().take(2)

internal fun packQueries(show: String, season: Int): List<String> =
    packNames(show).flatMap { listOf("$it S${season.toString().padStart(2, '0')}", "$it Season $season") }

private val NOT_TITLE = Regex("""(?i)\b\d{2,3}\s?[-~]\s?\d{2,4}\b|\b(?:complete|batch)\b""")

private fun plain(text: String) = text.lowercase().removePrefix("the ").replace("&", "and").filter(Char::isLetterOrDigit)

/** Whether a site's result is a pack of [season] of [show]. */
internal fun isPackOf(name: String, show: String, season: Int): Boolean {
    if (!namesSeasonPack(name)) return false
    val title = ReleaseName.parse(name)?.title ?: return false
    // Both names of an anime are often there: "Original name (English name)", "Original name | English name".
    val titles = (name.split('/', '|').mapNotNull { ReleaseName.parse(it)?.title } + title)
        .flatMap { it.split('(', ')', '[', ']', '/', '|') }
        .map { plain(it.replace(NOT_TITLE, " ")) }
    // The whole name has to be the same: "Naruto Shippuden" is another show than "Naruto".
    val sameShow = packNames(show).map(::plain).any { it.isNotEmpty() && it in titles }
    // A pack that names no season is the only one there is.
    return sameShow && (packHasSeason(name, season) ?: (season == 1))
}

/** "👤 12", as most add-ons write it. */
private val SEEDERS = Regex("""👤\s*(\d+)""")
private val HASH = Regex("""(?<![0-9a-zA-Z])[0-9a-fA-F]{40}(?![0-9a-zA-Z])""")

/** The torrent behind an add-on's source. Links to a debrid service usually have it in them. */
internal fun torrentHashOf(stream: StreamItem): String? {
    val told = listOfNotNull(stream.infoHash, stream.clientResolve?.infoHash).map { it.trim() }.firstOrNull { HASH.matches(it) }
    return (told ?: stream.url?.let { url -> HASH.findAll(url).map { it.value.lowercase() }.distinct().singleOrNull() })?.lowercase()
}

/** An add-on's source for one episode as the pack it is part of. Null for anything else, or when its torrent isn't known. */
internal fun packOf(stream: StreamItem, season: Int): TorrentHit? {
    if (stream.cloudFileKey != null || streamPackKind(stream) != STREAM_FILTER_SEASON_PACK) return null
    val hash = torrentHashOf(stream) ?: return null
    val raw = stream.clientResolve?.stream?.raw
    val lines = listOfNotNull(stream.title, stream.description, stream.name).flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
    val title = listOfNotNull(stream.clientResolve?.torrentName, raw?.torrentName, stream.debridCacheStatus?.cachedName).firstOrNull { it.isNotBlank() }
        ?: lines.firstOrNull(::namesSeasonPack) ?: lines.firstOrNull() ?: return null
    if (packHasSeason(title, season) == false) return null
    val magnet = listOfNotNull(stream.clientResolve?.magnetUri, stream.url).firstOrNull { it.startsWith("magnet:?", ignoreCase = true) }
    return TorrentHit(title, stream.addonName, raw?.folderSize, lines.firstNotNullOfOrNull { SEEDERS.find(it) }?.groupValues?.get(1)?.toIntOrNull(), hash, listOfNotNull(magnet), EverythingKind.Video)
}

/** Looks for a whole season in the add-ons and on the torrent sites. */
internal object SeasonPackSearch {
    /** Tells [results] what it finds as it goes. [episode] is one of the season: add-ons are only asked for episodes. */
    suspend fun search(
        type: String,
        showId: String,
        show: String,
        season: Int,
        episode: MetaVideo,
        torboxKey: String,
        results: MutableStateFlow<SeasonPackResults>,
    ) = coroutineScope {
        TorrentSearchRepository.ensureLoaded()
        val sites = TorrentSearchRepository.sources.value
        results.value = SeasonPackResults(waiting = 1 + sites.size, hasSites = sites.isNotEmpty())

        suspend fun found(hits: List<TorrentHit>) {
            if (hits.isEmpty()) return
            results.update { it.copy(hits = it.hits + hits) }
            val ready = readyIn(torboxKey, hits.mapNotNull { it.infoHash?.lowercase() }.distinct())
            if (ready.isNotEmpty()) results.update { it.copy(ready = it.ready + ready) }
        }
        launch {
            try {
                val streams = SmartDownloads.sourcesOf(type, showId, episode)
                found(withContext(Dispatchers.Default) { streams.mapNotNull { packOf(it, season) } })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The sites may still have it.
            } finally {
                results.update { it.copy(waiting = it.waiting - 1) }
            }
        }
        sites.forEach { site ->
            launch {
                try {
                    // One after another: every search reaches all the sites behind it.
                    for (query in packQueries(show, season)) {
                        found(TorrentSearchClient.search(site, query).filter { isPackOf(it.title, show, season) })
                    }
                } catch (error: TorrentSearchException) {
                    results.update { it.copy(problem = error.problem) }
                } finally {
                    results.update { it.copy(waiting = it.waiting - 1) }
                }
            }
        }
    }

    private suspend fun readyIn(torboxKey: String, hashes: List<String>): Set<String> = try {
        if (hashes.isEmpty() || torboxKey.isBlank()) emptySet()
        else TorboxApiClient.checkCached(torboxKey, hashes).body?.data.orEmpty().keys.map { it.lowercase() }.toSet()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptySet()
    }
}
