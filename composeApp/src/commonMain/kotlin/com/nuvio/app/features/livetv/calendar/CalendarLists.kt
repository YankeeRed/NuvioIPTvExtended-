package com.nuvio.app.features.livetv.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal fun rememberCalendarUpcomingDays(entries: List<CalendarEntry>, today: Long): List<Pair<Long, List<CalendarEntry>>> =
    remember(entries, today) {
        entries.filter { it.dayMs >= today }.groupBy { it.dayMs }.toList().sortedBy { it.first }
    }

/** Day selection only changes the lookup, not the entries grouped for the grid. */
@Composable
internal fun rememberCalendarEntriesByDay(entries: List<CalendarEntry>): Map<Long, List<CalendarEntry>> =
    remember(entries) { entries.groupBy { it.dayMs } }

/** One line of a day in the ticket look: an entry, or several episodes of one season that came out together. */
internal data class CalendarItem(val episodes: List<CalendarEntry>) {
    /** The first of them: what a tap opens. */
    val entry: CalendarEntry get() = episodes.first()
    val count: Int get() = episodes.sumOf { e -> 1 + ((e.lastEpisode ?: 0) - (e.episode ?: 0)).coerceAtLeast(0) }
    val watched: Boolean get() = episodes.all { it.watched }

    /** "S1 · E1–E7", or "S1 · E1–E3, E5". */
    val code: String?
        get() {
            if (episodes.size == 1) return entry.episodeCode
            val runs = mutableListOf<IntRange>()
            episodes.forEach { e ->
                val first = e.episode ?: return entry.episodeCode
                val last = (e.lastEpisode ?: first).coerceAtLeast(first)
                val before = runs.lastOrNull()
                if (before != null && first <= before.last + 1) runs[runs.lastIndex] = before.first..maxOf(before.last, last) else runs += first..last
            }
            return "S${entry.season} · " + runs.joinToString(", ") { if (it.first == it.last) "E${it.first}" else "E${it.first}–E${it.last}" }
        }
}

/**
 * Puts the episodes of a season that came out on one day together. The ones still to come only
 * when they start at the same time, so each can still be recorded or planned for by itself.
 */
internal fun joinEpisodes(entries: List<CalendarEntry>, now: Long): List<CalendarItem> =
    entries.groupBy { e ->
        if (e.kind != CalendarKind.EPISODE || e.season == null || e.episode == null || e.airingFollowId != null) e.key
        else listOf(e.contentId, e.season, e.dayMs, if ((e.airMs ?: e.dayMs) <= now) null else e.airMs ?: e.dayMs)
    }.values.map { list -> CalendarItem(list.sortedBy { it.episode }) }

/** What there is of a followed show or movie, from the oldest to the newest. */
internal fun calendarEntriesOf(follow: CalendarFollow, entries: List<CalendarEntry>): List<CalendarEntry> =
    entries.filter {
        if (follow.isAiring) it.airingFollowId == follow.id
        else it.airingFollowId == null && (it.contentId == follow.id || it.contentId == follow.imdbId)
    }
