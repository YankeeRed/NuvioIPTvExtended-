package com.nuvio.app.features.tmdb

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals

class TmdbSpecialsTest {
    private fun video(episode: Int, title: String, released: String?, season: Int = 0) =
        MetaVideo(id = "$season:$episode", title = title, released = released, season = season, episode = episode, thumbnail = "own$episode")

    private fun entry(title: String?, day: String?) =
        TmdbEpisodeEnrichment(title = title, overview = "About $title", thumbnail = "tmdb $title", seasonPoster = "poster", airDate = day, runtimeMinutes = 24)

    private fun enriched(videos: List<MetaVideo>, episodes: Map<Pair<Int, Int>, TmdbEpisodeEnrichment>) = TmdbMetadataService.applyEnrichment(
        meta = MetaDetails(id = "tt1", type = "series", name = "KonoSuba", videos = videos),
        enrichment = null, episodeMap = episodes, settings = TmdbSettings(enabled = true),
    ).videos

    /** KonoSuba as its add-on lists it. */
    private val konosuba = listOf(
        video(3, "God's Blessings On This Wonderful Choker!", "2016-06-24T00:00:00.000Z"),
        video(4, "God's Blessings on These Wonderful Works of Art!", "2017-07-24T00:00:00.000Z"),
        video(6, "Red Stream Explosion!", "2025-04-25T00:00:00.000Z"),
        video(7, "Watch Out for Impostors!", "2025-04-25T00:00:00.000Z"),
    )

    @Test
    fun aSpecialKeepsItsNameWhenTmdbNumbersThemDifferently() {
        val tmdb = mapOf((0 to 3) to entry("Red Stream Explosion", "2025-04-25"), (0 to 4) to entry("Watch Out for Impostors!", "2025-04-25"))
        val videos = enriched(konosuba, tmdb)
        assertEquals(konosuba.take(2).map { it.title } + listOf("Red Stream Explosion", "Watch Out for Impostors!"), videos.map { it.title })
        assertEquals(listOf("own3", "own4", "tmdb Red Stream Explosion", "tmdb Watch Out for Impostors!"), videos.map { it.thumbnail })
        assertEquals(setOf<String?>("poster"), videos.map { it.seasonPoster }.toSet())
    }

    @Test
    fun aTranslatedSpecialIsFoundByItsDay() {
        val tmdb = mapOf((0 to 1) to entry("Halsband", "2016-06-23"), (0 to 3) to entry("Rote Explosion", "2025-04-25"))
        // Two came out on the last day, so nobody knows which of them that is.
        assertEquals(listOf("Halsband") + konosuba.drop(1).map { it.title }, enriched(konosuba, tmdb).map { it.title })
    }

    @Test
    fun aNameFromYearsLaterIsAnother() {
        val tmdb = mapOf((0 to 1) to entry("Recap", "2024-01-01"))
        assertEquals("own1", enriched(listOf(video(1, "Recap", "2016-01-01")), tmdb).single().thumbnail)
        // The turn of a year is no distance.
        assertEquals("tmdb Recap", enriched(listOf(video(1, "Recap", "2023-12-31")), tmdb).single().thumbnail)
    }

    @Test
    fun onlyASpecialWithoutNameAndDayGoesByItsNumber() {
        val tmdb = mapOf((0 to 1) to entry("Pilot", "2016-01-01"))
        assertEquals("Pilot", enriched(listOf(video(1, "Episode 1", null)), tmdb).single().title)
        assertEquals("Making of", enriched(listOf(video(1, "Making of", null)), tmdb).single().title)
        // Nothing changes for the seasons.
        assertEquals("Pilot", enriched(listOf(video(1, "Other", "2020-01-01", season = 1)), mapOf((1 to 1) to entry("Pilot", "2016-01-01"))).single().title)
    }
}
