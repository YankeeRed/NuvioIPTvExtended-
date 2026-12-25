package com.nuvio.app.features.notifications

import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.features.calendar.CalendarSeries
import com.nuvio.app.features.streams.STREAM_FILTER_DUAL_AUDIO
import com.nuvio.app.features.streams.STREAM_FILTER_ENGLISH_DUB
import com.nuvio.app.features.streams.StreamFilterGroup
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.streamFilterTags
import kotlinx.serialization.Serializable

/** An aired anime episode whose English dub isn't out yet, as far as the app knows. */
@Serializable
internal data class DubWait(
    val videoId: String,
    val contentId: String,
    val contentType: String,
    val show: String,
    val season: Int,
    val episode: Int,
    val title: String? = null,
    val airedAtMs: Long,
    val image: String? = null,
    /** When its sources were last looked at; 0 before the first time. */
    val checkedAtMs: Long = 0,
)

/** What a profile's dub alerts need to go on without the rest of the app running. */
@Serializable
internal data class DubAlertState(
    val waiting: List<DubWait> = emptyList(),
    /** Episodes that need no more looking: dubbed, or given up on. */
    val done: Set<String> = emptySet(),
    /** Shows already looked up, and whether they are anime. */
    val anime: Map<String, Boolean> = emptyMap(),
    /** Where to ask for sources. */
    val addons: List<String> = emptyList(),
)

private const val HOUR_MS = 60 * 60_000L
private const val DAY_MS = 24 * HOUR_MS
internal const val DUB_CHECK_GAP_MS = 5 * HOUR_MS
private const val GIVE_UP_MS = 270 * DAY_MS

/** A dub found on the very first look is only news when the episode is. */
private const val NEWS_MS = 2 * DAY_MS

/** Adds what aired since, and lets go of shows no longer followed. [state].anime says which shows count. */
internal fun DubAlertState.following(series: List<CalendarSeries>, nowMs: Long): DubAlertState {
    val shows = series.filter { anime[it.contentId] == true }
    val known = waiting.mapTo(HashSet()) { it.videoId } + done
    val aired = shows.flatMap { show ->
        show.episodes.mapNotNull { episode ->
            val airedAt = parseEpisodeReleaseEpochMs(episode.released)?.takeIf { it <= nowMs } ?: return@mapNotNull null
            if (episode.videoId in known || episode.season <= 0) return@mapNotNull null
            DubWait(
                videoId = episode.videoId, contentId = show.contentId, contentType = show.contentType,
                show = show.name.ifBlank { show.contentId }, season = episode.season, episode = episode.episode,
                title = episode.title, airedAtMs = airedAt, image = show.background ?: episode.thumbnail ?: show.poster,
            )
        }
    }
    val followed = shows.mapTo(HashSet()) { it.contentId }
    val listed = shows.flatMapTo(HashSet()) { show -> show.episodes.map { it.videoId } }
    val (old, current) = (waiting.filter { it.contentId in followed } + aired).partition { nowMs - it.airedAtMs > GIVE_UP_MS }
    return copy(
        waiting = current,
        done = (done + old.map { it.videoId }).filterTo(LinkedHashSet()) { it in listed },
        anime = anime.filterKeys { id -> series.any { it.contentId == id } },
    )
}

/**
 * The next episode worth looking up: dubs come out in order, so of every show and season only the
 * first two without one, the longest unchecked first.
 */
internal fun DubAlertState.nextToCheck(nowMs: Long, skip: Set<String> = emptySet()): DubWait? =
    waiting.groupBy { it.contentId to it.season }.values
        .flatMap { season -> season.sortedBy { it.episode }.take(2) }
        .filter { it.videoId !in skip && nowMs - it.checkedAtMs >= DUB_CHECK_GAP_MS }
        .minByOrNull { it.checkedAtMs }

internal fun DubAlertState.checked(wait: DubWait, dubbed: Boolean, nowMs: Long): DubAlertState =
    if (dubbed) copy(waiting = waiting.filterNot { it.videoId == wait.videoId }, done = done + wait.videoId)
    else copy(waiting = waiting.map { if (it.videoId == wait.videoId) it.copy(checkedAtMs = nowMs) else it })

internal fun DubWait.isNews(nowMs: Long): Boolean = checkedAtMs > 0 || nowMs - airedAtMs <= NEWS_MS

internal fun hasEnglishDub(streams: List<StreamItem>): Boolean = streams.any { stream ->
    streamFilterTags(stream)[StreamFilterGroup.DUB].orEmpty().any { it == STREAM_FILTER_ENGLISH_DUB || it == STREAM_FILTER_DUAL_AUDIO }
}
