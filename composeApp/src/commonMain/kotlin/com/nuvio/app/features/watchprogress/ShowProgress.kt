package com.nuvio.app.features.watchprogress

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.watchedItemKeys
import kotlinx.coroutines.flow.map

/** How far someone is in a show: [watched] of the [total] episodes that are out. [at] is which one comes next, counted from the first. */
internal data class ShowProgress(val watched: Int, val total: Int, val at: Int?)

/** Null when no episode is out or known. */
internal fun showProgress(episodes: List<CountedEpisode>, nowMs: Long, isWatched: (season: Int, episode: Int) -> Boolean): ShowProgress? {
    // As with the episodes left: no date counts as out, unless the list still has some to come.
    val hasUnaired = episodes.any { (it.releasedMs ?: Long.MIN_VALUE) > nowMs }
    val seen = episodes.filter { episode -> episode.releasedMs?.let { it <= nowMs } ?: !hasUnaired }.sortedWith(compareBy({ it.season }, { it.episode })).map { isWatched(it.season, it.episode) }
    if (seen.isEmpty()) return null
    val last = seen.lastIndexOf(true)
    val at = when {
        last < 0 -> null
        last < seen.lastIndex -> last + 2
        // The newest one is watched: what's left are the ones that were skipped.
        else -> (seen.indexOf(false) + 1).takeIf { it > 0 }
    }
    return ShowProgress(seen.count { it }, seen.size, at)
}

/** The shows with a watched episode; only those can have a count to show. */
internal fun startedShows(watched: List<WatchedItem>): Set<String> = watched.mapNotNullTo(HashSet()) { item -> item.id.takeIf { (item.season ?: 0) > 0 } }

/** "60/170" for a show of [started] that isn't finished. */
@Composable
internal fun watchedCount(type: String, id: String, started: Set<String>, watchedKeys: Set<String>): String? =
    if (id !in started) null
    else rememberShowProgress(type, id, watchedKeys)?.takeIf { it.watched in 1 until it.total }?.let { "${it.watched}/${it.total}" }

/** Null while the episodes of the show aren't known. */
@Composable
internal fun rememberShowProgress(type: String, id: String, watchedKeys: Set<String>): ShowProgress? {
    LaunchedEffect(type, id) { EpisodesLeftRepository.request(type, id) }
    val episodes by remember(id) { EpisodesLeftRepository.shows.map { it[id] } }
        .collectAsStateWithLifecycle(initialValue = EpisodesLeftRepository.shows.value[id])
    return remember(episodes, type, id, watchedKeys) {
        showProgress(episodes.orEmpty(), WatchProgressClock.nowEpochMs()) { season, episode ->
            watchedItemKeys(type, id, season, episode).any(watchedKeys::contains)
        }
    }
}
