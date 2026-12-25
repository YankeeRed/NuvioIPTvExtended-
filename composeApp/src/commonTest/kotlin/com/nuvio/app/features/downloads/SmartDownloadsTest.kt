package com.nuvio.app.features.downloads

import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SmartDownloadsTest {
    private fun video(season: Int, episode: Int, released: String? = "2020-01-01T00:00:00Z") =
        MetaVideo(id = "$season:$episode", title = "Episode", season = season, episode = episode, released = released)

    private val now = 1_700_000_000_000L
    private val videos = listOf(
        video(0, 1), video(1, 2), video(1, 1), video(1, 3), video(2, 1), video(2, 2, "2099-01-01T00:00:00Z"), video(2, 3, null),
    )

    private fun window(season: Int, episode: Int, includeCurrent: Boolean, count: Int, watched: Set<String> = emptySet()) =
        smartDownloadWindow(videos, season, episode, includeCurrent, count, now) { it.id in watched }.map { it.id }

    @Test
    fun `an unstarted next episode is included and one being watched is not`() {
        assertEquals(listOf("1:2", "1:3"), window(1, 2, includeCurrent = true, count = 2))
        assertEquals(listOf("1:3", "2:1"), window(1, 2, includeCurrent = false, count = 2))
    }

    @Test
    fun `specials and episodes that are not out are never picked`() {
        assertEquals(listOf("1:1", "1:2", "1:3", "2:1"), window(1, 1, includeCurrent = true, count = 9))
        assertEquals(emptyList(), window(2, 1, includeCurrent = false, count = 3))
    }

    @Test
    fun `watched episodes do not use up the window`() {
        assertEquals(listOf("1:3", "2:1"), window(1, 1, includeCurrent = false, count = 2, watched = setOf("1:2")))
        assertEquals(emptyList(), window(1, 1, includeCurrent = true, count = 0))
    }

    @Test
    fun `the size comes from the source or its text`() {
        assertEquals(5L, smartDownloadSizeBytes(5L, listOf("9 GB")))
        assertEquals((2.5 * 1_073_741_824).toLong(), smartDownloadSizeBytes(null, listOf(null, "1080p", "2,5 GB x")))
        assertEquals(700L * 1_048_576, smartDownloadSizeBytes(0L, listOf("700MB")))
        assertNull(smartDownloadSizeBytes(null, listOf("1080p WEB-DL")))
    }
}
