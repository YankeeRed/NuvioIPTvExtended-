package com.nuvio.app.features.insights

import com.nuvio.app.features.watched.WatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WatchHistoryTest {
    private val minute = 60_000L
    private val day = 24 * 60 * minute
    private val show = HistoryTitle("show", "series", "Show")

    private fun at(ms: Long, position: Long, finished: Boolean = false, episode: Int = 1, watched: Long = 0) = WatchPlay(
        title = show.key, videoId = "show:1:$episode", season = 1, episode = episode, startedAtMs = ms, endedAtMs = ms,
        positionMs = position, durationMs = 20 * minute, finished = finished, watchedMs = watched,
    )

    @Test
    fun `a sitting goes on through pauses and jumps, and only counts what was watched`() {
        var play = at(0, 0)
        play = assertNotNull(continued(play, at(minute, minute)))
        // Paused for ten minutes, then a jump ahead.
        play = assertNotNull(continued(play, at(11 * minute, minute)))
        play = assertNotNull(continued(play, at(12 * minute, 15 * minute)))
        play = assertNotNull(continued(play, at(13 * minute, 16 * minute, finished = true)))
        assertEquals(2 * minute, play.watchedMs)
        assertEquals(0L to 13 * minute, play.startedAtMs to play.endedAtMs)
        assertEquals(true, play.finished)
    }

    @Test
    fun `another episode, a long break or starting over is a new one`() {
        val play = at(0, 10 * minute)
        assertNull(continued(null, play))
        assertNull(continued(play, at(minute, 0, episode = 2)))
        assertNull(continued(play, at(31 * minute, 11 * minute)))
        assertNull(continued(at(0, 20 * minute, finished = true), at(minute, minute)))
    }

    private fun mark(episode: Int?, at: Long) =
        WatchedItem(id = "show", type = "series", name = "Show", season = episode?.let { 1 }, episode = episode, markedAtEpochMs = at)

    private fun history(plays: List<WatchPlay>, marks: List<WatchedItem>, facts: TitleFacts?, now: Long = 10 * day) = titleHistories(
        mapOf(show.key to show), plays, marks, emptyList(), facts?.let { mapOf(show.key to it) }.orEmpty(), now,
    ).single()

    @Test
    fun `a show knows what was watched and what is left`() {
        val facts = TitleFacts(minutes = 24, seasons = mapOf(1 to listOf(1, 2, 3, 4)), toCome = 2)
        val item = history(
            plays = listOf(at(8 * day, 20 * minute, finished = true, watched = 20 * minute), at(9 * day, 5 * minute, episode = 3, watched = 5 * minute)),
            marks = listOf(mark(1, 8 * day), mark(2, 2 * day)),
            facts = facts,
        )
        assertEquals(TitleStatus.WATCHING, item.status)
        assertEquals(listOf(4, 2, 2, 2), listOf(item.episodesOut, item.episodesWatched, item.episodesLeft, item.episodesToCome))
        assertEquals(48L, item.minutesLeft)
        assertEquals(2 * day to 9 * day, item.firstAtMs to item.lastAtMs)
        assertEquals(listOf(true to false, true to true, false to false), item.episodes.map { it.finished to it.markedOnly })
        assertEquals(0.25f, item.episodes.last().fraction)
        assertEquals(TitleStatus.PAUSED, history(emptyList(), listOf(mark(1, day)), facts, now = 60 * day).status)
    }

    @Test
    fun `finished means the show ended, up to date that more may come`() {
        val all = listOf(mark(null, day))
        val seasons = mapOf(1 to listOf(1, 2))
        assertEquals(TitleStatus.FINISHED, history(emptyList(), all, TitleFacts(seasons = seasons, ended = true)).status)
        assertEquals(TitleStatus.UP_TO_DATE, history(emptyList(), all, TitleFacts(seasons = seasons)).status)
        assertEquals(2, history(emptyList(), all, TitleFacts(seasons = seasons)).episodesWatched)
        assertEquals(TitleStatus.WATCHING, history(emptyList(), all, null).status)
    }

    @Test
    fun `totals add up by day`() {
        val plays = listOf(1L, 2L, 3L, 8L, 9L, 10L).map { at(it * day, 0, watched = 10 * minute, finished = it == 10L) } +
            at(10 * day + minute, 0, watched = 1000)
        val totals = historyTotals(plays, 10 * day + minute) { it / day }
        assertEquals(10 * minute, totals.todayMs)
        assertEquals(3 to 3, totals.streak to totals.longestStreak)
        val week = stats(plays, 7, 10 * day + minute)
        assertEquals(30 * minute, week.ms)
        assertEquals(1 to 0, week.episodes to week.films)
        assertEquals(listOf(0L, 0L, 0L, 0L, 10L, 10L, 10L), week.bars.map { it.ms / minute })
        assertEquals(listOf(show.key to 30 * minute), week.top)
        assertEquals(3, week.activeDays)
        // Nothing is known of the whole week before.
        assertEquals(null, week.beforeMs)
        assertEquals(30 * minute, stats(plays, 5, 10 * day + minute).beforeMs)
        assertEquals(60 * minute, stats(plays, null, 10 * day + minute).ms)
    }

    private fun stats(plays: List<WatchPlay>, days: Int?, now: Long) =
        spanStats(plays, days, now, dayOf = { it / day }, hourOf = { (it % day / (60 * minute)).toInt() }, monthOf = { (it / 30).toString() })

    @Test
    fun `episodes after each other are one sitting`() {
        fun play(start: Long, minutes: Int, title: String = show.key) = WatchPlay(
            title = title, videoId = "$start", season = 1, episode = start.toInt(), startedAtMs = 5 * day + start * minute,
            endedAtMs = 5 * day + (start + minutes) * minute, watchedMs = minutes * minute, finished = true,
        )
        val stats = stats(listOf(play(600, 20), play(625, 20), play(700, 30), play(1300, 90, "movie:x")), 7, 6 * day)
        assertEquals(90 * minute, stats.longestSittingMs)
        assertEquals(40 * minute, stats(listOf(play(600, 20), play(625, 20), play(700, 30)), 7, 6 * day).longestSittingMs)
        assertEquals(StatsBar(5, 90 * minute, 70 * minute), stats.bestDay)
        assertEquals(40 * minute, stats.hours[10])
        assertEquals(listOf("movie:x", show.key), stats.top.map { it.first })
    }

    @Test
    fun `everything is shown by month once there is more than a month`() {
        val stats = stats(listOf(at(10 * day, 0, watched = 10 * minute), at(100 * day, 0, watched = 20 * minute)), null, 100 * day)
        assertEquals(true, stats.monthly)
        assertEquals(listOf(10L, 0L, 0L, 20L), stats.bars.map { it.ms / minute })
        assertEquals(30, stats(listOf(at(90 * day, 0, watched = 10 * minute)), null, 100 * day).bars.size)
    }

    @Test
    fun `a running show is read again every day`() {
        assertEquals(true, TitleFacts(readAtMs = 0).isOld(isShow = true, nowMs = 2 * day))
        assertEquals(false, TitleFacts(readAtMs = 0, ended = true).isOld(isShow = true, nowMs = 2 * day))
        assertEquals(false, TitleFacts(readAtMs = 0).isOld(isShow = false, nowMs = 400 * day))
    }
}
