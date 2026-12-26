package com.nuvio.app.features.library

import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.SmartDownloadSettings
import com.nuvio.app.features.downloads.isLocked
import com.nuvio.app.features.downloads.lock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadedTitlesTest {
    private fun download(id: String, show: String, episode: Int?, bytes: Long, status: DownloadStatus = DownloadStatus.Completed) = DownloadItem(
        id = id, contentType = if (episode == null) "movie" else "series", parentMetaId = show,
        parentMetaType = if (episode == null) "movie" else "series", videoId = id, title = show, poster = "p",
        seasonNumber = episode?.let { 1 }, episodeNumber = episode, streamTitle = "s", providerName = "p",
        sourceUrl = "https://example.com/$id", fileName = "$id.mkv", status = status, downloadedBytes = bytes,
        totalBytes = bytes, createdAtEpochMs = bytes, updatedAtEpochMs = bytes,
    )

    private val downloads = listOf(
        download("m", "film", null, 10),
        download("a", "show", 1, 20),
        download("b", "show", 2, 30),
        download("c", "show", 3, 40, DownloadStatus.Downloading),
    )

    @Test
    fun `a show is one poster with its finished episodes`() {
        val titles = downloadedTitles(downloads, emptyMap()) { it.id == "a" }.associateBy { it.item.id }
        assertEquals(setOf("film", "show"), titles.keys)
        val show = titles.getValue("show")
        assertEquals(listOf("a", "b"), show.downloads.map { it.id })
        assertEquals(50, show.sizeBytes)
        assertEquals(1, show.watchedCount)
        assertFalse(show.isWatched)
        assertFalse(titles.getValue("film").isShow)
    }

    @Test
    fun `year and genres come from what is known about the title`() {
        val info = mapOf("show" to DownloadedTitleInfo("2016-2020", listOf("Drama")))
        val show = downloadedTitles(downloads, info) { true }.first { it.isShow }
        assertEquals("2016-2020", show.item.releaseInfo)
        assertEquals(listOf("Drama"), show.item.genres)
        assertTrue(show.isWatched)
    }

    @Test
    fun `a title is locked as a whole or by all of its episodes`() {
        val titles = downloadedTitles(downloads, emptyMap()) { false }
        val show = titles.first { it.isShow }
        val film = titles.first { !it.isShow }
        val none = SmartDownloadSettings()
        assertFalse(none.isLocked(show))

        val locked = none.lock(show, true)
        assertTrue(locked.isLocked(show))
        assertFalse(locked.isLocked(film))
        // Also an episode that is downloaded later.
        assertTrue(locked.isLocked(download("d", "show", 4, 50)))
        assertEquals(none, locked.lock(show, false))

        val one = none.lock(show.downloads.first(), true)
        assertFalse(one.isLocked(show))
        val each = one.lock(show.downloads.last(), true)
        assertTrue(each.isLocked(show))
        assertEquals(none, each.lock(show, false))

        assertTrue(none.lock(film, true).isLocked(film))
        assertEquals(none, none.lock(film, true).lock(film, false))
    }
}
