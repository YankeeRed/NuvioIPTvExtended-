package com.nuvio.app.features.library

import com.nuvio.app.features.tracking.TrackingListStatus
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleTwinsTest {
    private val imdb = KnownTitle("tt19370222", "series", "Trapped in a Dating Sim", "2022")
    private val kitsu = KnownTitle("kitsu:45000", "anime", "Trapped in a Dating Sim", "2022")

    private fun ids(vararg titles: KnownTitle, anime: Map<String, AnimeLink> = emptyMap()) =
        TitleTwins.find(titles.toList(), anime).groups.map { group -> group.map { it.id } }

    private fun progress(id: String, type: String, season: Int?, episode: Int?, at: Long) = WatchProgressEntry(
        contentType = type, parentMetaId = id, parentMetaType = type, videoId = if (episode == null) id else "$id:$episode", title = "T",
        seasonNumber = season, episodeNumber = episode, lastPositionMs = 10, durationMs = 100, lastUpdatedEpochMs = at,
    )

    @Test
    fun aShowSavedFromTwoSourcesIsOne() {
        assertEquals(listOf(listOf("tt19370222", "kitsu:45000")), ids(kitsu, imdb))
        val twins = TitleTwins.find(listOf(kitsu, imdb))
        val shown = twins.library(
            listOf(
                LibraryItem("kitsu:45000", "anime", "Trapped in a Dating Sim", releaseInfo = "2022-2026", savedAtEpochMs = 9, status = TrackingListStatus.WATCHING, statusUpdatedAt = 9),
                LibraryItem("tt19370222", "series", "Trapped in a Dating Sim", releaseInfo = "2022–2026", savedAtEpochMs = 5, status = TrackingListStatus.PLAN_TO_WATCH, statusUpdatedAt = 5),
                LibraryItem("tt1", "series", "Other", savedAtEpochMs = 1),
            ),
        )
        assertEquals(listOf("tt19370222", "tt1"), shown.map { it.id })
        assertEquals(9L, shown.first().savedAtEpochMs)
        assertEquals(TrackingListStatus.WATCHING, shown.first().status)
    }

    @Test
    fun remakesFilmsAndUnknownYearsStayApart() {
        assertTrue(ids(imdb, kitsu.copy(year = "1998")).isEmpty())
        assertTrue(ids(imdb, kitsu.copy(year = null)).isEmpty())
        assertTrue(ids(imdb, kitsu.copy(type = "movie")).isEmpty())
        assertTrue(ids(imdb, imdb.copy(id = "tt2")).isEmpty(), "IMDb gave them two ids")
    }

    @Test
    fun theAnimeListLinksAnotherNameButNoLaterSeason() {
        val first = KnownTitle("kitsu:1", "anime", "Otome Game Sekai")
        val second = KnownTitle("kitsu:2", "anime", "Otome Game Sekai 2nd Season")
        val half = KnownTitle("kitsu:3", "anime", "Otome Game Sekai Part 2")
        val list = mapOf("kitsu:1" to AnimeLink(imdb.id, 10, season = 1), "kitsu:2" to AnimeLink(imdb.id, 10, season = 2), "kitsu:3" to AnimeLink(imdb.id, 10, season = 1))
        assertEquals(listOf(listOf(imdb.id, "kitsu:1")), ids(second, half, first, imdb, anime = list))
        assertEquals(listOf(listOf("tmdb:10", "kitsu:1")), ids(first, KnownTitle("tmdb:10", "series"), anime = list))
    }

    @Test
    fun aTitleCanHaveThreeIds() {
        val tmdb = KnownTitle("tmdb:7", "series", "Trapped in a Dating Sim!", "2022")
        assertEquals(listOf(listOf(imdb.id, "tmdb:7", kitsu.id)), ids(kitsu, tmdb, imdb))
    }

    @Test
    fun theHistoryOfBothIsOne() {
        val twins = TitleTwins.find(listOf(imdb, kitsu))
        val shown = twins.progress(listOf(progress(kitsu.id, "anime", 1, 3, 20), progress(imdb.id, "series", 1, 3, 10), progress(kitsu.id, "anime", 1, 4, 30)))
        assertEquals(setOf("tt19370222:1:3" to 20L, "tt19370222:1:4" to 30L), shown.map { it.videoId to it.lastUpdatedEpochMs }.toSet())
        assertEquals("kitsu:45000_s1e4", shown.first { it.episodeNumber == 4 }.progressKey, "still found where it is stored")

        fun mark(id: String, type: String, season: Int?, episode: Int?) = WatchedItem(id, type, "T", season = season, episode = episode, markedAtEpochMs = 1)
        val watched = twins.watched(listOf(mark(kitsu.id, "anime", 1, 1), mark(imdb.id, "series", 1, 1), mark(kitsu.id, "anime", null, null)))
        assertEquals(listOf(imdb.id to 1, kitsu.id to null), watched.map { it.id to it.episode }, "one anime season is not the whole show")
        assertEquals(1, twins.otherKeys(watched).size)
    }

    @Test
    fun onlyTwinsHaveAnotherId() {
        val twins = TitleTwins.find(listOf(imdb, kitsu))
        assertEquals(imdb.id, twins.main("series", kitsu.id)?.id)
        assertNull(twins.main("movie", kitsu.id))
        assertEquals(listOf("tt5"), twins.of("series", "tt5").map { it.id })
        assertEquals(setOf(imdb.id, kitsu.id), twins.of(kitsu.id).toSet())
    }
}
