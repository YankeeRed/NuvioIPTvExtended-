package com.nuvio.app.features.insights

import com.nuvio.app.features.curio.curioStatsOfAll
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.watched.WatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals

class InsightsTest {
    private fun mark(id: String, type: String, season: Int? = null, episode: Int? = null) =
        WatchedItem(id = id, type = type, name = id, season = season, episode = episode, markedAtEpochMs = 1)

    @Test
    fun marksBecomeTitlesWithTheirEpisodes() {
        val titles = watchedTitles(
            listOf(mark("film", "movie"), mark("show", "series"), mark("show", "tv", 1, 1), mark("show", "series", 1, 1), mark("show", "series", 1, 2), mark("torbox:1", "cloud")),
        )
        assertEquals(listOf(WatchedTitle("film", "movie", 0), WatchedTitle("show", "series", 2)), titles)
    }

    @Test
    fun timeAndGenresAreAddedUp() {
        val summary = curioStatsOfAll(
            listOf(mark("a", "movie"), mark("b", "series", 1, 1), mark("b", "series", 1, 2), mark("b", "series", 1, 3), mark("c", "series"), mark("d", "movie")),
            emptyList(), emptyMap(),
            mapOf(
                "movie:a" to TitleFacts(100, listOf("Comedy", "Drama")),
                "series:b" to TitleFacts(20, listOf("Drama"), episodes = 10),
                "series:c" to TitleFacts(30, listOf("Comedy", "Drama"), episodes = 4),
            ),
        )
        assertEquals(100L + 60 + 120, summary.minutes)
        assertEquals(2 to 7, summary.films to summary.episodes)
        assertEquals(listOf("Drama" to 67, "Comedy" to 33), summary.genres.map { it.name to it.percent })
        assertEquals(0, summary.othersPercent)
    }

    @Test
    fun percentagesAlwaysAddUpTo100() {
        assertEquals(100, wholePercents(List(7) { 1.0 }).sum())
        assertEquals(listOf(0, 0), wholePercents(listOf(0.0, 0.0)))
    }

    @Test
    fun japaneseAnimationIsAnime() {
        val meta = MetaDetails(id = "tt1", type = "series", name = "x", genres = listOf("Animation", "Action"), country = "Japan", runtime = "24 min")
        assertEquals(TitleFacts(24, listOf("Anime", "Action"), ended = true), factsOf(meta, emptyList()))
        assertEquals(listOf("Animation", "Action"), factsOf(meta.copy(country = "United States"), emptyList()).genres)
    }
}
