package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.player.sagaPlaying
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SagaPlaylistTest {
    private val story = sagaOrder("Story", "# All\nBlack Clover (2017) show E1-157\nBlack Clover: Sword of the Wizard King (2023)\nBlack Clover (2017) show E158+\nAfter (2024)")
    private val released = sagaOrder("Release", "# All\nBlack Clover (2017) show\nBlack Clover: Sword of the Wizard King (2023)")

    private fun titleId(stop: SagaStop) = when {
        stop.isShow -> "tt1"
        stop.year == 2023 -> "tt2"
        else -> null
    }

    private fun SagaOrder.follow(playing: SagaPlaying) = placeOf(playing, ::titleId)?.let { after(playing, it) }?.map { it.key.substringAfter('|') }

    private fun episode(number: Int, nextSeason: Int? = 4) = SagaPlaying("tt1", "Black Clover", true, season = 4, number = number, nextSeason = nextSeason)

    @Test
    fun theFilmComesBetweenTheEpisodes() {
        assertEquals(emptyList(), story.follow(episode(156)))
        assertEquals(listOf("2023|film", "2017|show|e158-99999", "2024|film"), story.follow(episode(157)))
        assertEquals(listOf("2017|show|e158-99999", "2024|film"), story.follow(SagaPlaying("tt2", "Any", false)))
        assertEquals(emptyList(), story.follow(episode(158)))
        assertEquals(listOf("2024|film"), story.follow(episode(170, nextSeason = null)))
    }

    @Test
    fun theReleaseOrderKeepsTheShowWhole() {
        assertEquals(emptyList(), released.follow(episode(157)))
        assertEquals(listOf("2023|film"), released.follow(episode(170, nextSeason = null)))
        assertEquals(emptyList(), released.follow(SagaPlaying("tt2", "Any", false)))
    }

    @Test
    fun episodesThatFollowEachOtherAreLeftToThePlayer() {
        val order = sagaOrder("Story", "# All\nShow (2017) show S1\nShow (2017) show S2\nFilm (2020)")
        assertEquals(emptyList(), order.follow(SagaPlaying("tt1", "Show", true, season = 1, number = 12, nextSeason = 2)))
        assertEquals(listOf("2020|film"), order.follow(SagaPlaying("tt1", "Show", true, season = 2, number = 24)))
    }

    @Test
    fun aTitleIsFoundByItsNameToo() {
        assertEquals(3, story.placeOf(SagaPlaying("kitsu:9", "After", false), ::titleId))
        assertEquals(0, story.placeOf(episode(3).copy(id = "kitsu:1"), ::titleId))
        assertNull(story.placeOf(SagaPlaying("tt9", "Something else", false), ::titleId))
        // A film that is called like the show.
        assertNull(story.placeOf(SagaPlaying("tt9", "Black Clover", false), ::titleId))
    }

    @Test
    fun episodesAreCountedThroughTheWholeShow() {
        fun video(season: Int, episode: Int, released: String? = "2001-01-01") = MetaVideo(id = "$season:$episode", title = "", released = released, season = season, episode = episode)
        val videos = listOf(video(0, 1), video(2, 1), video(1, 1), video(1, 2), video(2, 2, "2999-01-01"), video(3, 1, "2999-01-01"))
        assertEquals(SagaPlaying("a", "A", true, 1, 2, nextSeason = 2, nextVideoId = "2:1"), sagaPlaying("a", "A", 1, 2, videos))
        // Waited for in a season that goes on, but not between seasons.
        assertEquals(2, sagaPlaying("a", "A", 2, 1, videos)?.nextSeason)
        assertNull(sagaPlaying("a", "A", 2, 2, videos)?.nextSeason)
        assertEquals(specialRef("a", 1), sagaPlaying("a", "A", 0, 1, videos)?.id)
        assertNull(sagaPlaying("a", "A", 0, 9, videos))
        assertNull(sagaPlaying("a", "A", 1, 1, emptyList()))
        assertEquals(SagaPlaying("a", "A", false), sagaPlaying("a", "A", null, null, emptyList()))
    }
}
