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
        assertEquals(3, episodesLeftFrom(list, 1, 1, now))
        assertEquals(2, episodesLeftFrom(list, 1, 2, now))
        assertEquals(1, episodesLeftFrom(list, 2, 1, now))
    }

    @Test
    fun `undated episodes count only when nothing is still to come`() {
        assertEquals(2, episodesLeftFrom(episodes(Triple(1, 1, 1L), Triple(1, 2, null)), 1, 1, now))
        assertEquals(1, episodesLeftFrom(episodes(Triple(1, 1, 1L), Triple(1, 2, 5_000L), Triple(1, 3, null)), 1, 1, now))
    }

    @Test
    fun `specials and unknown shows have no count`() {
        assertNull(episodesLeftFrom(episodes(Triple(1, 1, 1L)), 0, 3, now))
        assertNull(episodesLeftFrom(emptyList(), 1, 1, now))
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

    @Test
    fun `only the newest episode is new, for a week`() {
        val day = 24 * 60 * 60_000L
        val list = episodes(Triple(1, 12, day), Triple(1, 13, 8 * day), Triple(1, 14, 15 * day))
        assertEquals(true, isNewestEpisode(list, 1, 13, 9 * day))
        assertEquals(false, isNewestEpisode(list, 1, 12, 9 * day))
        assertEquals(false, isNewestEpisode(list, 1, 14, 9 * day))
        assertEquals(false, isNewestEpisode(list, 1, 13, 15 * day + 1))
        assertEquals(false, isNewestEpisode(episodes(Triple(1, 1, null)), 1, 1, day))
    }
}
