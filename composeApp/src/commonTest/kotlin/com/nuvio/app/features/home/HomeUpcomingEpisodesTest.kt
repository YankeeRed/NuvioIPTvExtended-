package com.nuvio.app.features.home

import com.nuvio.app.features.calendar.CalendarDay
import com.nuvio.app.features.calendar.CalendarEntry
import com.nuvio.app.features.calendar.CalendarEpisode
import com.nuvio.app.features.calendar.CalendarUiState
import com.nuvio.app.features.home.components.homeUpcomingEpisodes
import com.nuvio.app.features.livetv.calendar.CalendarKind
import com.nuvio.app.features.livetv.calendar.CalendarReason
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeUpcomingEpisodesTest {
    private val now = 1_000_000L

    private fun own(id: String, name: String, episode: Int, at: Long) = CalendarEntry(
        key = "$id|$episode", contentId = id, contentType = "series", name = name, poster = null, background = null,
        episode = CalendarEpisode(videoId = "$id:1:$episode", season = 1, episode = episode, released = "2030-01-01"),
        releasedAt = at,
    )

    private fun live(id: String, name: String, episode: Int, at: Long, followed: Boolean = true, kind: CalendarKind = CalendarKind.EPISODE) =
        com.nuvio.app.features.livetv.calendar.CalendarEntry(
            key = "live|$id|$episode", kind = kind, contentId = id, type = "series", title = name, poster = null,
            background = null, season = 1, episode = episode, airMs = at, dayMs = at,
            reasons = if (followed) setOf(CalendarReason.BELL) else emptySet(),
        )

    private fun state(vararg entries: CalendarEntry) = CalendarUiState(days = listOf(CalendarDay(1L, entries.toList())))

    @Test
    fun `only the next episode of each show is listed soonest first`() {
        val result = homeUpcomingEpisodes(
            calendar = state(own("tt1", "A", 3, now + 100), own("tt1", "A", 2, now + 100), own("tt1", "A", 4, now + 300), own("tt1", "A", 1, now - 1)),
            listed = listOf(live("tt2", "B", 1, now + 200)),
            continueWatching = emptyList(),
            nowMs = now,
        )
        assertEquals(listOf("tt1|1|2", "tt2|1|1"), result.map { it.key })
    }

    @Test
    fun `an episode in both calendars is listed once even under another id`() {
        val result = homeUpcomingEpisodes(
            calendar = state(own("tmdb:9", "Show", 4, now + 100), own("tmdb:9", "Show", 5, now + 200)),
            listed = listOf(live("tt9", "show ", 4, now + 150), live("tt9", "show ", 5, now + 250)),
            continueWatching = emptyList(),
            nowMs = now,
        )
        assertEquals(listOf("tmdb:9|1|4"), result.map { it.key })
    }

    @Test
    fun `shows on the calendar page are listed without a bell`() {
        val result = homeUpcomingEpisodes(
            calendar = CalendarUiState(),
            listed = listOf(live("tt1", "A", 1, now + 1, followed = false), live("calendar:5", "C", 1, now + 1)),
            continueWatching = emptyList(),
            nowMs = now,
        )
        assertEquals(listOf("tt1|1|1"), result.map { it.key })
    }

    @Test
    fun `the day comes from the calendar page`() {
        val result = homeUpcomingEpisodes(
            calendar = state(own("tt1", "Dexter", 10, now + 500), own("tt2", "Other", 1, now + 400)),
            listed = listOf(live("tt1", "Dexter", 10, now + 300, followed = false)),
            continueWatching = emptyList(),
            nowMs = now,
        )
        assertEquals(listOf("tt1|1|10" to now + 300, "tt2|1|1" to now + 400), result.map { it.key to it.releasedAtMs })
    }

    @Test
    fun `an episode the calendar page has as out does not come back with a later day`() {
        val result = homeUpcomingEpisodes(
            calendar = state(own("tmdb:1", "Dexter", 10, now + 500), own("tmdb:1", "Dexter", 12, now + 900)),
            listed = listOf(live("tt1", "Dexter", 10, now - 1), live("tt1", "Dexter", 11, now + 700)),
            continueWatching = emptyList(),
            nowMs = now,
        )
        assertEquals(listOf("tt1|1|11"), result.map { it.key })
    }

    @Test
    fun `what came out today stays until it is watched`() {
        fun result(vararg seen: String) = homeUpcomingEpisodes(
            calendar = state(own("tt1", "Monogatari", 1, now - 50), own("tt1", "Monogatari", 2, now + 900), own("tt3", "Yesterday", 1, now - 200)),
            listed = listOf(live("tt2", "All day", 1, now - 100), live("tt4", "Seen", 1, now - 10).copy(watched = true)),
            continueWatching = emptyList(),
            nowMs = now,
            todayStartMs = now - 100,
            isWatched = { it.key in seen },
        ).map { it.key }
        assertEquals(listOf("tt2|1|1", "tt1|1|1"), result())
        assertEquals(listOf("tt2|1|1", "tt1|1|2"), result("tt1|1|1"))
    }

    @Test
    fun `a show taken off the calendar is not listed`() {
        val result = homeUpcomingEpisodes(
            calendar = state(own("tt1", "A", 1, now + 100), own("tt2", "B", 1, now + 200)),
            listed = emptyList(),
            continueWatching = emptyList(),
            nowMs = now,
            hiddenIds = setOf("tt1"),
        )
        assertEquals(listOf("tt2|1|1"), result.map { it.key })
    }
}
