package com.nuvio.app.features.cloud

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.sagas.FILM_MINUTES
import com.nuvio.app.features.home.sagas.NO_STORY
import com.nuvio.app.features.home.sagas.OVA_MINUTES
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class EpisodeNumber(val season: Int, val episode: Int)

/** Files that are another episode than their name says, picked by hand or found out. Kept on this device. */
internal object CloudEpisodeFixes {
    @Serializable
    private data class Saved(val byHand: Map<String, EpisodeNumber> = emptyMap(), val found: Map<String, EpisodeNumber> = emptyMap())

    private const val FILE = "cloud_episode_fixes.json"
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    @Volatile private var loaded = false
    @Volatile private var saved = Saved()
    private val _numbers = MutableStateFlow<Map<String, EpisodeNumber>>(emptyMap())

    /** By [playbackVideoId]. */
    val numbers: StateFlow<Map<String, EpisodeNumber>> = _numbers.asStateFlow()

    fun isByHand(key: String): Boolean = key in saved.byHand

    suspend fun load() {
        if (!loaded) lock.withLock { read() }
    }

    private fun read() {
        if (loaded) return
        saved = LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { runCatching { json.decodeFromString<Saved>(it) }.getOrNull() } ?: Saved()
        _numbers.value = saved.found + saved.byHand
        loaded = true
    }

    private fun keep(next: Saved) {
        if (next == saved) return
        saved = next
        // What was picked by hand counts more.
        _numbers.value = next.found + next.byHand
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(next)) }
    }

    /** [number] null goes back to what the file's name says, or was found out. */
    suspend fun set(keys: Collection<String>, number: EpisodeNumber?) = withContext(Dispatchers.Default) {
        lock.withLock {
            read()
            keep(saved.copy(byHand = if (number == null) saved.byHand - keys.toSet() else saved.byHand + keys.associateWith { number }))
        }
    }

    /** What was picked by hand; the rest is found out again. */
    suspend fun saved(): Map<String, EpisodeNumber> = lock.withLock { read(); saved.byHand }

    /** Adds the picks of a backup; what was picked here stays. */
    suspend fun add(picks: Map<String, EpisodeNumber>): Boolean = lock.withLock {
        read()
        val all = picks + saved.byHand
        if (all == saved.byHand) return@withLock false
        keep(saved.copy(byHand = all))
        true
    }

    /** Finds the OVAs among [items], all of the show with these [videos]. */
    suspend fun learn(items: List<CloudLibraryItem>, videos: List<MetaVideo>) = withContext(Dispatchers.Default) {
        if (videos.isEmpty() || items.isEmpty()) return@withContext
        val onlySeason = videos.mapNotNull { it.season }.filter { it > 0 }.distinct().singleOrNull()
        val named = items.flatMap { item ->
            item.playableFiles.map { file ->
                val (season, episode) = namedEpisodeOf(item, file)
                item.playbackVideoId(file) to (season ?: onlySeason)?.let { s -> episode?.let { EpisodeNumber(s, it) } }
            }
        }
        val ovas = ovasAfterSeasons(named.mapNotNull { it.second }, videos)
        val now = named.mapNotNull { (key, number) -> ovas[number]?.let { key to EpisodeNumber(0, it.episode!!) } }.toMap()
        lock.withLock {
            read()
            keep(saved.copy(found = saved.found - named.map { it.first }.toSet() + now))
        }
    }
}

private fun MetaVideo.couldBeOva() = season == 0 && episode != null && !released.isNullOrBlank() && !NO_STORY.containsMatchIn(title) &&
    (runtime == null || runtime in OVA_MINUTES until FILM_MINUTES)

/**
 * Releases count the OVA that came after a season of ten as its episode 11, while it is listed as a special. Which one is
 * only said when as many OVAs came out before the next season as there are episodes too many, and they count on without a gap.
 */
internal fun ovasAfterSeasons(numbers: Collection<EpisodeNumber>, videos: List<MetaVideo>): Map<EpisodeNumber, MetaVideo> = numbers.distinct()
    .groupBy { it.season }.filterKeys { it > 0 }
    .flatMap { (season, its) ->
        val listed = videos.filter { it.season == season && it.episode != null }
        val last = listed.maxOfOrNull { it.episode!! } ?: return@flatMap emptyList()
        val extra = its.filter { it.episode > last }.sortedBy { it.episode }
        // One without a date is still to come: the season isn't over.
        if (extra.isEmpty() || extra.map { it.episode } != (last + 1..last + extra.size).toList() || listed.any { it.released.isNullOrBlank() }) return@flatMap emptyList()
        val over = listed.maxOf { it.released!!.take(10) }
        val next = videos.filter { it.season == season + 1 }.mapNotNull { it.released?.take(10)?.ifBlank { null } }.minOrNull()
        val ovas = videos.filter { it.couldBeOva() && it.released!!.take(10).let { day -> day > over && (next == null || day < next) } }
            .distinctBy { it.episode }.sortedWith(compareBy({ it.released!!.take(10) }, { it.episode }))
        if (ovas.size == extra.size) extra.zip(ovas) else emptyList()
    }.toMap()
