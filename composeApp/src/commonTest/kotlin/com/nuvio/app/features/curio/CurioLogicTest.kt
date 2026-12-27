/*
 * Adapted from Nuvio One by zoga2o3-ops and contributors (GPLv3).
 * https://github.com/zoga2o3-ops/Nuvio-One-M
 */
package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.CurioDiceEra
import com.nuvio.app.features.curio.engine.CurioDiceResult
import com.nuvio.app.features.curio.engine.CurioHistoryReader
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicks
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.engine.CurioShelf
import com.nuvio.app.features.curio.engine.CurioTitleKind
import com.nuvio.app.features.curio.engine.CurioView
import com.nuvio.app.features.curio.engine.TitleKind
import com.nuvio.app.features.watched.WatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class CurioLogicTest {

    @Test
    fun aTitleHasOneRatingAtATime() {
        val loved = CurioStoredState().withRating("movie:tt1", CurioRating.Loved, at = 1L)
        assertEquals(CurioRating.Loved, loved.ratingOf("movie:tt1"))
        val hidden = loved.withRating("movie:tt1", CurioRating.NotForMe, at = 2L)
        assertEquals(CurioRating.NotForMe, hidden.ratingOf("movie:tt1"))
        assertTrue(hidden.loved.isEmpty())
        val cleared = hidden.withRating("movie:tt1", CurioRating.Cleared, at = 3L)
        assertNull(cleared.ratingOf("movie:tt1"))
        assertTrue(cleared.dismissed.isEmpty())
    }

    @Test
    fun ratingsKeepTheTimeTheyWereGivenAndLoseItWhenCleared() {
        val rated = CurioStoredState(liked = listOf("movie:tt0000001")).withRating("movie:tt0000002", CurioRating.Loved, at = 500L)
        assertEquals(500L, rated.ratedAt?.get("movie:tt0000002"))
        val raw = rated.rawRatings(nowMs = 9_000L).associateBy { it.key }
        assertEquals(CurioRating.Loved, raw.getValue("movie:tt0000002").rating)
        // One from before times were kept is as old as the day they started.
        assertEquals(500L, raw.getValue("movie:tt0000001").ratedAtMs)
        val cleared = rated.withRating("movie:tt0000002", CurioRating.Cleared, at = 600L)
        assertFalse("movie:tt0000002" in cleared.ratedAt.orEmpty())
    }

    @Test
    fun unreadableStateStartsOver() {
        assertEquals(CurioStoredState(), CurioStateCodec.decode(null))
        assertEquals(CurioStoredState(), CurioStateCodec.decode(""))
        assertEquals(CurioStoredState(), CurioStateCodec.decode("{oops"))
        val state = CurioStoredState(loved = listOf("movie:tt1"), mood = "Cozy", homeRows = listOf("Anime"))
        assertEquals(state, CurioStateCodec.decode(CurioStateCodec.encode(state)))
        assertEquals(CurioMoodId.Cozy, state.mood())
    }

    @Test
    fun theQuestionOnlyComesToThoseWhoUseCurioOrSwitchedItOn() {
        assertFalse(CurioStoredState().asksAfterWatching)
        assertTrue(CurioStoredState(opened = true).asksAfterWatching)
        assertFalse(CurioStoredState(opened = true, askAfterWatching = false).asksAfterWatching)
    }

    @Test
    fun everyAddonsNameForASeriesGivesTheSameKey() {
        assertEquals("series:tt1234567", curioKeyOf("tv", " TT1234567 "))
        assertEquals("series:tt1234567", curioKeyOf("anime", "tt1234567:1:2"))
        assertEquals("movie:tmdb:603", curioKeyOf("movie", "tmdb:603"))
        assertEquals("series:kitsu:7", curioKeyOf("series", "kitsu:7:3"))
        assertNull(curioKeyOf("channel", "tt1234567"))
        assertNull(curioKeyOf("movie", "myaddon:99"))
    }

    @Test
    fun watchedMarksCountAsHistoryWithNoPlaybackProgress() {
        fun mark(id: String, type: String, season: Int? = null, episode: Int? = null) =
            WatchedItem(id = id, type = type, name = id, season = season, episode = episode, markedAtEpochMs = 1L)
        val rows = CurioHistoryReader.historyOf(
            progress = emptyList(),
            watched = listOf(
                mark("tt0000001", "movie"),
                mark("tt0000002", "series", 1, 1),
                mark("tt0000002", "series", 1, 2),
                mark("tt0000002", "series", 1, 2),
                mark("tt0000003", "series"),
                mark("channel", "channel"),
            ),
            nowMs = 1_800_000_000_000L,
        ).associateBy { it.id }
        assertEquals(setOf("tt0000001", "tt0000002", "tt0000003"), rows.keys)
        assertEquals(TitleKind.Movie, rows.getValue("tt0000001").kind)
        assertEquals(2, rows.getValue("tt0000002").episodes)
        assertTrue(rows.values.all { it.progress == 1f })
    }

    @Test
    fun asksAtTheEndOfAFilmOrSeasonOnly() {
        fun ended(kind: TitleKind?, at: Long, season: Int? = null, next: Int? = null, known: Boolean = true) =
            finishedSomething(kind, at, 100L, season, next, known)
        assertTrue(ended(TitleKind.Movie, 90))
        assertFalse(ended(TitleKind.Movie, 80))
        assertFalse(ended(TitleKind.Series, 90, season = 1, next = 1))
        assertTrue(ended(TitleKind.Series, 90, season = 1, next = 2))
        assertTrue(ended(TitleKind.Series, 90, season = 2))
        // Nothing follows only because the episodes aren't known.
        assertFalse(ended(TitleKind.Series, 90, season = 2, known = false))
        // Specials are no season.
        assertFalse(ended(TitleKind.Series, 90, season = 0, next = 1))
        assertFalse(ended(null, 90))
        assertFalse(finishedSomething(TitleKind.Movie, 0L, 0L, null, null, true))
    }

    private fun pick(id: Int, kind: CurioTitleKind = CurioTitleKind.Movie) = CurioPick(
        key = "${kind.name.lowercase()}:tt$id", metaId = "tt$id", metaType = kind.name.lowercase(), kind = kind, title = "Title $id", year = 2000,
        poster = null, backdrop = null, logo = null, overview = null, runtimeMinutes = 125, genres = listOf("Comedy", "Drama", "Crime"),
        rating = 7.94f, certification = null, reason = "Hidden gem", reasonTitleKey = null, isDiscovery = false, scoreParts = emptyList(), trailerHint = null,
    )

    private val picks = CurioPicks(
        profileId = 1, builtAtMs = 0L, coldStart = false,
        shelves = listOf(
            CurioShelf(CurioView.General, CurioMoodId.ForYou, listOf(pick(1), pick(2, CurioTitleKind.Series)), null),
            CurioShelf(CurioView.General, CurioMoodId.Cozy, listOf(pick(3)), null),
            CurioShelf(CurioView.Anime, null, listOf(pick(4), pick(5, CurioTitleKind.Series)), null),
        ),
    )

    @Test
    fun typesAndMoodsChooseTheShelf() {
        assertEquals(listOf("tt1", "tt2"), picks.picksFor(CurioType.All, CurioMoodId.ForYou).map { it.metaId })
        assertEquals(listOf("tt2"), picks.picksFor(CurioType.Series, CurioMoodId.ForYou).map { it.metaId })
        // Anime has one shelf, whatever mood was chosen before.
        assertEquals(listOf("tt4", "tt5"), picks.picksFor(CurioType.Anime, CurioMoodId.Cozy).map { it.metaId })
        assertTrue(picks.picksFor(CurioType.Documentary, CurioMoodId.ForYou).isEmpty())
    }

    @Test
    fun homeShowsTheChosenRowsThatHaveSomething() {
        assertTrue(picks.homeRows(emptyList()).isEmpty())
        val rows = picks.homeRows(listOf("Anime", "Series:Cozy", "Movies:Cozy", "unknown"))
        assertEquals(listOf("Movies:Cozy", "Anime"), rows.map { it.key })
    }

    @Test
    fun aPickBecomesATitleOfTheApp() {
        val preview = pick(1).toPreview()
        assertEquals("tt1", preview.id)
        assertEquals("movie", preview.type)
        assertEquals("7.9", preview.imdbRating)
        assertEquals("2000  ·  ★ 7.9  ·  2h 5m  ·  Comedy, Drama", pick(1).facts())
    }

    @Test
    fun theDiceUsesItsBackupsAndNeverRepeats() = runTest {
        val asked = mutableListOf<Set<String>>()
        val rolls = CurioDiceRolls { _, exclude ->
            asked += exclude
            when (asked.size) {
                1 -> CurioDiceResult(pick(1), listOf(pick(2)), 3, null)
                2 -> CurioDiceResult(pick(3), emptyList(), 3, null)
                else -> CurioDiceResult(null, emptyList(), 3, null)
            }
        }
        rolls.next()
        rolls.next()
        assertEquals("tt2", rolls.current?.metaId)
        assertEquals(1, asked.size)
        rolls.next()
        assertEquals(setOf("movie:tt1", "movie:tt2"), asked.last())
        rolls.next()
        // Everything was rolled: the last pick stays.
        assertTrue(rolls.usedUp)
        assertEquals("tt3", rolls.current?.metaId)
        assertEquals(listOf("tt2", "tt1"), rolls.before.map { it.metaId })
    }

    @Test
    fun droppingAnAnswerLeavesTheOthers() {
        val filter = AnyDiceFilter.copy(genre = "Comedy", era = CurioDiceEra.Nineties, anime = true)
        assertEquals(filter.copy(genre = null), filter.without("genre"))
        assertEquals(filter.copy(anime = false), filter.without("kind"))
    }

    @Test
    fun theLongTmdbTokenIsToldApart() {
        assertTrue(isTmdbAccessToken("eyJhbGciOiJIUzI1NiJ9.abc.def"))
        assertFalse(isTmdbAccessToken(" 0123456789abcdef0123456789abcdef "))
    }
}
