package com.nuvio.app.features.notifications

import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.features.calendar.CalendarEpisode
import com.nuvio.app.features.calendar.CalendarSeries
import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DubAlertStateTest {
    private val now = parseEpisodeReleaseEpochMs("2026-12-20T12:00:00Z")!!
    private val hour = 60 * 60_000L

    private fun series(id: String, vararg released: String) = CalendarSeries(
        contentId = id, contentType = "series", name = id, fetchedAt = 0, nextRefreshAt = 0,
        episodes = released.mapIndexed { i, date -> CalendarEpisode(videoId = "$id:1:${i + 1}", season = 1, episode = i + 1, released = date) },
    )

    private val anime = series("anime", "2026-12-01T12:00:00Z", "2026-12-08T12:00:00Z", "2026-12-19T12:00:00Z", "2026-12-26T12:00:00Z")
    private val drama = series("drama", "2026-12-08T12:00:00Z")
    private val start = DubAlertState(anime = mapOf("anime" to true, "drama" to false))

    @Test
    fun `only aired anime episodes wait for their dub`() {
        val state = start.following(listOf(anime, drama), now)
        assertEquals(listOf("anime:1:1", "anime:1:2", "anime:1:3"), state.waiting.map { it.videoId })
        assertEquals(state, state.following(listOf(anime, drama), now))
        assertEquals(emptyList(), state.following(listOf(drama), now).waiting)
    }

    @Test
    fun `dubs are looked for in order and not all the time`() {
        var state = start.following(listOf(anime), now)
        assertEquals("anime:1:1", state.nextToCheck(now)?.videoId)
        state = state.checked(state.waiting[0], dubbed = true, nowMs = now)
        assertEquals("anime:1:2", state.nextToCheck(now)?.videoId)
        state = state.checked(state.waiting[0], dubbed = false, nowMs = now)
        assertEquals("anime:1:3", state.nextToCheck(now)?.videoId)
        state = state.checked(state.waiting[1], dubbed = false, nowMs = now)
        assertEquals(null, state.nextToCheck(now + hour))
        assertEquals("anime:1:2", state.nextToCheck(now + 6 * hour)?.videoId)
        // One that is done doesn't come back.
        assertEquals(listOf("anime:1:2", "anime:1:3"), state.following(listOf(anime), now).waiting.map { it.videoId })
    }

    @Test
    fun `an old dub found on the first look is not news`() {
        val waiting = start.following(listOf(anime), now).waiting
        assertFalse(waiting[0].isNews(now))
        assertTrue(waiting[2].isNews(now))
        assertTrue(waiting[0].copy(checkedAtMs = now - 6 * hour).isNews(now))
    }

    @Test
    fun `a dub is read from the names of the sources`() {
        fun named(name: String) = listOf(StreamItem(name = name, addonName = "", addonId = ""))
        assertTrue(hasEnglishDub(named("[Group] Show - 05 [Dual Audio][1080p]")))
        assertTrue(hasEnglishDub(named("Show S01E05 1080p English Dub")))
        assertFalse(hasEnglishDub(named("[SubsPlease] Show - 05 (1080p)")))
        assertFalse(hasEnglishDub(emptyList()))
    }
}
