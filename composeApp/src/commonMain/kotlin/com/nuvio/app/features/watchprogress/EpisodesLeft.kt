package com.nuvio.app.features.watchprogress

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** One episode of a show, as far as counting needs it. */
internal data class CountedEpisode(val season: Int, val episode: Int, val releasedMs: Long?)

/** The show's numbered episodes, without specials (season 0) or duplicates. */
internal fun countedEpisodes(videos: List<MetaVideo>): List<CountedEpisode> = videos.mapNotNull { video ->
    val season = video.season?.takeIf { it > 0 } ?: return@mapNotNull null
    val episode = video.episode ?: return@mapNotNull null
    CountedEpisode(season, episode, parseEpisodeReleaseEpochMs(video.released))
}.distinctBy { it.season to it.episode }

/**
 * How many episodes already out come after [season] × [episode]: 0 on the newest one. Null when the
 * episode is a special or the show has no list. An episode without a date counts as out, unless a
 * later-dated one shows the list is still being filled in.
 */
internal fun episodesLeftAfter(episodes: List<CountedEpisode>, season: Int, episode: Int, nowMs: Long): Int? {
    if (season <= 0 || episodes.isEmpty()) return null
    val hasUnaired = episodes.any { (it.releasedMs ?: Long.MIN_VALUE) > nowMs }
    return episodes.count { next ->
        (next.season > season || (next.season == season && next.episode > episode)) &&
            (next.releasedMs?.let { it <= nowMs } ?: !hasUnaired)
    }
}

/** Episode lists for the "episodes left" badge, read once per show while the app runs. */
internal object EpisodesLeftRepository {
    private const val RETRY_AFTER_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val permits = Semaphore(2)
    private val lock = Mutex()
    private val askedAt = mutableMapOf<String, Long>()
    private val _shows = MutableStateFlow<Map<String, List<CountedEpisode>>>(emptyMap())
    val shows: StateFlow<Map<String, List<CountedEpisode>>> = _shows.asStateFlow()

    fun request(type: String, id: String) {
        if (id.isBlank() || id in _shows.value) return
        scope.launch {
            val now = WatchProgressClock.nowEpochMs()
            lock.withLock {
                if (id in _shows.value || now - (askedAt[id] ?: 0L) < RETRY_AFTER_MS) return@launch
                askedAt[id] = now
            }
            val videos = permits.withPermit {
                try {
                    MetaDetailsRepository.fetch(type, id)?.videos
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            }
            val episodes = episodesOf(videos)
            if (episodes.isNotEmpty()) _shows.update { it + (id to episodes) }
        }
    }

    private fun episodesOf(videos: List<MetaVideo>?) = videos?.let(::countedEpisodes).orEmpty()
}

/** Episodes left after the one on [item]'s card, or null when it isn't an episode or isn't known (yet). */
@Composable
internal fun rememberEpisodesLeft(item: ContinueWatchingItem): Int? {
    val season = item.seasonNumber ?: return null
    val episode = item.episodeNumber ?: return null
    if (!item.parentMetaType.isSeriesTypeForContinueWatching()) return null
    val nowMs = WatchProgressClock.nowEpochMs()
    // A card for an episode that isn't out yet already says when it airs.
    if ((parseEpisodeReleaseEpochMs(item.released) ?: 0L) > nowMs) return null
    LaunchedEffect(item.parentMetaId) {
        EpisodesLeftRepository.request(item.parentMetaType, item.parentMetaId)
    }
    val episodes by remember(item.parentMetaId) {
        EpisodesLeftRepository.shows.map { it[item.parentMetaId] }
    }.collectAsStateWithLifecycle(initialValue = EpisodesLeftRepository.shows.value[item.parentMetaId])
    return remember(episodes, season, episode) { episodes?.let { episodesLeftAfter(it, season, episode, nowMs) } }
}
