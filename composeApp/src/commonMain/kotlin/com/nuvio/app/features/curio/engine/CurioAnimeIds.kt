/*
 * Adapted from Nuvio One by zoga2o3-ops and contributors (GPLv3).
 * https://github.com/zoga2o3-ops/Nuvio-One-M
 */
package com.nuvio.app.features.curio.engine

import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.library.AnimeLink
import com.nuvio.app.features.search.AnimeListEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Turns a Kitsu anime into its TMDB and IMDb ids with Fribb's anime list, and tells the search which seasons belong to
 * one show.
 *
 * The list is asked for only when an anime needs it, and at most once a week. Only the ids used here and the season are
 * kept, one line per id: a bare number is Kitsu's, the others are "mal:1" and "anilist:1". A failed download keeps the
 * last list. The list has no licence, so it is fetched on the device and never bundled.
 */
internal object CurioAnimeIds {
    /** [show] is the show it belongs to, also for an extra that is no show itself: then [tmdbTv] can be unknown. */
    internal class Row(val tmdbTv: Int?, val tmdbMovie: Int?, val imdb: String?, val season: Int? = null, val show: Int? = null)

    private val lock = Mutex()
    private var rows: Map<String, Row>? = null
    private var checkedAt = 0L

    suspend fun idsFor(kitsuId: String, kind: TitleKind): KitsuIds? {
        val row = lock.withLock { current() }[kitsuId] ?: return null
        val tmdb = if (kind == TitleKind.Movie) row.tmdbMovie else row.tmdbTv
        return if (tmdb == null && row.imdb == null) null else KitsuIds(tmdb, row.imdb)
    }

    /** The show and season of the titles in [ids] ("kitsu:1", "mal:1", "anilist:1") that the list knows as a show. */
    suspend fun showsOf(ids: List<String>): Map<String, AnimeListEntry> {
        val list = lock.withLock { current() }
        return ids.mapNotNull { id ->
            val row = list[id.lowercase().split(':').take(2).joinToString(":").removePrefix("kitsu:")]
            row?.show?.let { id to AnimeListEntry("tmdb:$it", row.season) }
        }.toMap()
    }

    /** What the list says about each of [ids] it knows, written as in [showsOf]. */
    suspend fun linksOf(ids: List<String>): Map<String, AnimeLink> {
        val list = lock.withLock { current() }
        return ids.mapNotNull { id ->
            val row = list[id.lowercase().split(':').take(2).joinToString(":").removePrefix("kitsu:")]
            row?.let { id to AnimeLink(it.imdb, it.tmdbTv, it.tmdbMovie, it.season) }
        }.toMap()
    }

    private suspend fun current(): Map<String, Row> = withContext(Dispatchers.Default) {
        if (rows == null) {
            CurioDeviceFolder.file(FILE).read()?.let { text ->
                checkedAt = text.substringBefore('\n').toLongOrNull() ?: 0L
                rows = decode(text.substringAfter('\n', ""))
                // Written by an older version, without the shows.
                if (rows.isNullOrEmpty()) checkedAt = 0L
            }
        }
        val now = curioNowMs()
        if (now - checkedAt >= REFRESH_MS) {
            val fresh = download()
            if (fresh != null) {
                rows = fresh
                checkedAt = now
                runCatching { CurioDeviceFolder.file(FILE).write("$now\n" + encode(fresh)) }
            } else {
                // Not asked again for an hour, so an outage does not mean one large download per title.
                checkedAt = now - REFRESH_MS + RETRY_MS
            }
        }
        rows.orEmpty()
    }

    private suspend fun download(): Map<String, Row>? = try {
        val response = httpRequestRaw(
            method = "GET",
            url = LIST_URL,
            headers = mapOf("Accept" to "application/json"),
            body = "",
            maxResponseBodyBytes = MAX_BYTES,
        )
        if (response.status in 200..299) parse(response.body).takeIf { it.isNotEmpty() } else null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    internal fun parse(json: String): Map<String, Row> {
        val out = HashMap<String, Row>()
        val entries = curioJson.decodeFromString<List<Entry>>(json)
        val titles = entries.map { entry ->
            // TVDB first: TMDB often has all seasons of an anime as one.
            val season = (entry.season as? JsonObject)?.let { it["tvdb"].firstInt() ?: it["tmdb"].firstInt() }
            val slug = (entry.slug as? JsonPrimitive)?.contentOrNull
            AnimeListTitle(slug, (entry.type as? JsonPrimitive)?.contentOrNull, (entry.tmdb as? JsonObject)?.get("tv").firstInt(), entry.tvdb.firstInt(), season)
        }
        val links = AnimeShowLinks(titles)
        entries.forEachIndexed { index, entry ->
            val keys = listOfNotNull(
                entry.kitsu.firstInt()?.toString(),
                entry.mal.firstInt()?.let { "mal:$it" },
                entry.anilist.firstInt()?.let { "anilist:$it" },
            )
            val tmdb = entry.tmdb as? JsonObject
            val imdb = when (val ids = entry.imdb) {
                is JsonArray -> ids.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }
                is JsonPrimitive -> ids.contentOrNull
                else -> null
            }?.trim()?.lowercase()?.takeIf { TitleKeys.isImdb(it) }
            val link = links.find(titles[index])
            val row = Row((tmdb?.get("tv")).firstInt(), (tmdb?.get("movie")).firstInt(), imdb, link?.second ?: titles[index].season, link?.first)
            if (row.tmdbTv != null || row.tmdbMovie != null || row.imdb != null || row.show != null) keys.forEach { out[it] = row }
        }
        return out
    }

    private fun JsonElement?.firstInt(): Int? = when (this) {
        is JsonPrimitive -> intOrNull
        is JsonArray -> firstNotNullOfOrNull { (it as? JsonPrimitive)?.intOrNull }
        else -> null
    }

    internal fun encode(rows: Map<String, Row>): String =
        rows.entries.joinToString("\n") { (key, row) ->
            "$key,${row.tmdbTv ?: ""},${row.tmdbMovie ?: ""},${row.imdb ?: ""},${row.season ?: ""},${row.show ?: ""}"
        }

    internal fun decode(text: String): Map<String, Row> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(',')
        if (parts.size != 6) null
        else parts[0] to Row(
            parts[1].toIntOrNull(), parts[2].toIntOrNull(), parts[3].takeIf { it.isNotEmpty() }, parts[4].toIntOrNull(), parts[5].toIntOrNull(),
        )
    }.toMap()

    @Serializable
    private class Entry(
        @SerialName("kitsu_id") val kitsu: JsonElement? = null,
        @SerialName("mal_id") val mal: JsonElement? = null,
        @SerialName("anilist_id") val anilist: JsonElement? = null,
        @SerialName("tvdb_id") val tvdb: JsonElement? = null,
        @SerialName("anime-planet_id") val slug: JsonElement? = null,
        val type: JsonElement? = null,
        val season: JsonElement? = null,
        @SerialName("imdb_id") val imdb: JsonElement? = null,
        @SerialName("themoviedb_id") val tmdb: JsonElement? = null,
    )

    private const val LIST_URL = "https://raw.githubusercontent.com/Fribb/anime-lists/master/anime-list-full.json"
    private const val FILE = "kitsu_ids.txt"
    private const val MAX_BYTES = 40 * 1024 * 1024
    private const val REFRESH_MS = 7L * 24 * 60 * 60 * 1000
    private const val RETRY_MS = 60L * 60 * 1000
}
