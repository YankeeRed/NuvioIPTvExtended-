package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.CurioDiceResult
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicks
import com.nuvio.app.features.curio.engine.CurioShelf
import com.nuvio.app.features.curio.engine.CurioTitleKind
import com.nuvio.app.features.curio.engine.CurioView
import com.nuvio.app.features.insights.HistoryTitle
import com.nuvio.app.features.insights.TitleFacts
import com.nuvio.app.features.insights.WatchPlay
import com.nuvio.app.features.watched.WatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CurioStatsTest {
    private val day = 24 * 60 * 60_000L
    private val dayOf = { ms: Long -> ms / day }

    private fun play(title: String, onDay: Int, minutes: Int, episode: Int? = null, finished: Boolean = true) = WatchPlay(
        title = title, videoId = "$title:$episode", season = episode?.let { 1 }, episode = episode,
        startedAtMs = onDay * day, endedAtMs = onDay * day + 1, watchedMs = minutes * 60_000L, finished = finished,
    )

    private val titles = listOf(HistoryTitle("a", "movie", "Film A"), HistoryTitle("s", "series", "Show S", "poster")).associateBy { it.key }
    private val facts = mapOf(
        "movie:a" to TitleFacts(minutes = 100, genres = listOf("Drama")),
        "series:s" to TitleFacts(minutes = 24, genres = listOf("Anime"), episodes = 12),
    )

    @Test
    fun onlyTheChosenDaysCount() {
        val plays = listOf(
            play("movie:a", onDay = 90, minutes = 100),
            play("series:s", onDay = 99, minutes = 20, episode = 1),
            play("series:s", onDay = 100, minutes = 24, episode = 2),
            // The same episode again adds time, but it is still one episode.
            play("series:s", onDay = 100, minutes = 24, episode = 2),
            // Opened by mistake.
            play("movie:a", onDay = 100, minutes = 0, finished = false),
        )
        val week = curioStatsOfLast(7, plays, titles, facts, nowMs = 100 * day, dayOf = dayOf)
        assertEquals(0, week.films)
        assertEquals(2, week.episodes)
        assertEquals(68, week.minutes)
        assertEquals(listOf("Anime" to 100), week.genres.map { it.name to it.percent })
        val month = curioStatsOfLast(30, plays, titles, facts, nowMs = 100 * day, dayOf = dayOf)
        assertEquals(1, month.films)
        assertEquals(100, month.filmMinutes)
        assertEquals(setOf("Anime" to 50, "Drama" to 50), month.genres.map { it.name to it.percent }.toSet())
        assertTrue(curioStatsOfLast(7, plays, titles, facts, nowMs = 200 * day, dayOf = dayOf).isEmpty)
    }

    @Test
    fun allTimeCountsWhatIsMarkedWatched() {
        val watched = listOf(
            WatchedItem(id = "a", type = "movie", name = "Film A", markedAtEpochMs = 1),
            WatchedItem(id = "s", type = "series", name = "Show S", season = 1, episode = 1, markedAtEpochMs = 1),
            WatchedItem(id = "s", type = "series", name = "Show S", season = 1, episode = 2, markedAtEpochMs = 1),
        )
        val stats = curioStatsOfAll(watched, emptyList(), titles, facts)
        assertEquals(100, stats.filmMinutes)
        assertEquals(48, stats.showMinutes)
        assertEquals(1, stats.films)
        assertEquals(2, stats.episodes)
        assertEquals("poster", stats.genres.first { it.name == "Anime" }.titles.single().poster)
        // The player timed more than the marks say.
        assertEquals(300, curioStatsOfAll(watched, listOf(play("movie:a", 1, 300)), titles, facts).filmMinutes)
        assertTrue(curioStatsOfAll(emptyList(), emptyList(), emptyMap(), emptyMap()).isEmpty)
    }

    @Test
    fun everyLevelTakesMoreThanTheOneBefore() {
        assertEquals(1, CurioLevels.levelOf(0))
        assertEquals(1, CurioLevels.levelOf(199))
        assertEquals(2, CurioLevels.levelOf(200))
        assertEquals(3, CurioLevels.levelOf(600))
        assertEquals(0.5f, CurioLevels.progress(400))
        assertEquals(CurioLevels.rankStarts.size, CurioRankNames.size)
        assertEquals(0, CurioLevels.rankOf(2))
        assertEquals(1, CurioLevels.rankOf(3))
        assertEquals(CurioRankNames.lastIndex, CurioLevels.rankOf(200))
    }

    @Test
    fun aGenreOfTheTasteCanBeRolled() {
        val available = listOf("Comedy", "Sci-Fi", "Anime")
        assertEquals("Sci-Fi", diceFilterFor("Science Fiction", available)?.genre)
        assertEquals(AnyDiceFilter.copy(anime = true), diceFilterFor("Anime", available))
        assertNull(diceFilterFor("Western", available))
        assertNull(diceFilterFor("Anime", emptyList()))
    }

    @Test
    fun otherMoodsOnlyShowWhatIsNotOnThePageYet() {
        fun picks(range: IntRange) = range.map(::curioTestPick)
        val picks = CurioPicks(
            1, 0L, false,
            listOf(
                CurioShelf(CurioView.General, CurioMoodId.ForYou, picks(1..10), null),
                CurioShelf(CurioView.General, CurioMoodId.Cozy, picks(8..14), null),
                // Two are left of these once Cozy, the first of the two, has its own.
                CurioShelf(CurioView.General, CurioMoodId.Funny, picks(12..16), null),
            ),
        )
        val rows = picks.moodRows(CurioType.All, CurioMoodId.ForYou)
        assertEquals(listOf(CurioMoodId.Cozy), rows.map { it.mood })
        assertEquals((11..14).map { "movie:tt$it" }, rows.single().picks.map { it.key })
        assertTrue(picks.moodRows(CurioType.Anime, CurioMoodId.ForYou).isEmpty())
    }

    @Test
    fun theDiceAskOneQuestionAtATimeAndAChangedAnswerGoesStraightBack() {
        val rolls = CurioDiceRolls { _, _ -> CurioDiceResult(null, emptyList(), 0, null) }
        assertFalse(rolls.canGoBack)
        rolls.answerStep(rolls.filter.copy(kind = CurioTitleKind.Series))
        assertEquals(CurioDiceStep.Mood, rolls.step)
        rolls.back()
        assertEquals(CurioDiceStep.Type, rolls.step)
        repeat(3) { rolls.answerStep(rolls.filter) }
        assertEquals(CurioDiceStep.Ready, rolls.step)
        rolls.change(CurioDiceStep.Type)
        assertTrue(rolls.canGoBack)
        rolls.answerStep(rolls.filter.copy(kind = CurioTitleKind.Movie))
        assertEquals(CurioDiceStep.Ready, rolls.step)
        assertEquals(CurioTitleKind.Movie, rolls.filter.kind)
    }

    @Test
    fun aDieHasAsManyDotsAsItsSide() = (1..6).forEach { assertEquals(it, dieDots(it).toSet().size) }
}

internal fun curioTestPick(n: Int) = CurioPick(
    key = "movie:tt$n", metaId = "tt$n", metaType = "movie", kind = CurioTitleKind.Movie, title = "Title $n", year = 2000 + n,
    poster = "https://example.com/p$n.jpg", backdrop = "https://example.com/b$n.jpg", logo = null,
    overview = "Somebody finds something they were not looking for, and nothing in their quiet town is the same after that night.",
    runtimeMinutes = 104, genres = listOf("Drama", "Mystery"), rating = 7.8f, certification = null, reason = "Because you loved Title ${n + 1}",
    reasonTitleKey = null, isDiscovery = false, scoreParts = emptyList(), trailerHint = null, reasonPoster = "https://example.com/r$n.jpg",
)
