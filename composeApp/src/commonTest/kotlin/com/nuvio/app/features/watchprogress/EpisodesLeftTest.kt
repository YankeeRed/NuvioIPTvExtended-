package com.nuvio.app.features.watchprogress

import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EpisodesLeftTest {
    private val now = 1_000L

    private fun episodes(vararg list: Triple<Int, Int, Long?>) = list.map { CountedEpisode(it.first, it.second, it.third) }

    @Test
    fun `counts episodes that are out across seasons`() {
        val list = episodes(Triple(1, 1, 1L), Triple(1, 2, 2L), Triple(2, 1, 3L), Triple(2, 2, 5_000L))
        assertEquals(2, episodesLeftAfter(list, 1, 1, now))
        assertEquals(1, episodesLeftAfter(list, 1, 2, now))
        assertEquals(0, episodesLeftAfter(list, 2, 1, now))
    }

    @Test
    fun `undated episodes count only when nothing is still to come`() {
        assertEquals(1, episodesLeftAfter(episodes(Triple(1, 1, 1L), Triple(1, 2, null)), 1, 1, now))
        assertEquals(0, episodesLeftAfter(episodes(Triple(1, 1, 1L), Triple(1, 2, 5_000L), Triple(1, 3, null)), 1, 1, now))
    }

    @Test
    fun `specials and unknown shows have no count`() {
        assertNull(episodesLeftAfter(episodes(Triple(1, 1, 1L)), 0, 3, now))
        assertNull(episodesLeftAfter(emptyList(), 1, 1, now))
    }

    @Test
    fun `specials and duplicates are left out of the list`() {
        val videos = listOf(
            MetaVideo(id = "a", title = "Special", season = 0, episode = 1),
            MetaVideo(id = "b", title = "One", season = 1, episode = 1),
            MetaVideo(id = "c", title = "One again", season = 1, episode = 1),
            MetaVideo(id = "d", title = "No number", season = 1),
        )
        assertEquals(listOf(1 to 1), countedEpisodes(videos).map { it.season to it.episode })
    }
}
