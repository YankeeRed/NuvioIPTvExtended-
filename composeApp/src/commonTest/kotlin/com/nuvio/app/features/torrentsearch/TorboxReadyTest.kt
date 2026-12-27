package com.nuvio.app.features.torrentsearch

import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.debrid.TorboxCloudItemDto
import com.nuvio.app.features.search.EverythingSearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TorboxReadyTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val files = """"files":[{"id":0,"name":"Dune/Dune.epub","size":5}]"""
    private fun item(text: String) = json.decodeFromString<TorboxCloudItemDto>("{$text}")
    private val pending = TorboxPending(id = "7", title = "Dune", addedAtMs = 0L)
    private val hour = 60 * 60_000L

    private fun progress(text: String?, hours: Long = 1) = torboxProgress(pending, text?.let(::item), hours * hour)

    @Test
    fun `ready is when TorBox has the files`() {
        assertEquals(TorboxProgress.Ready, progress(""""download_present":true,"download_finished":true,$files"""))
        assertEquals(TorboxProgress.Fetching, progress(""""download_present":false,"download_finished":true,"progress":1,$files"""))
        assertEquals(TorboxProgress.Fetching, progress(""""progress":0.4,$files"""))
        assertEquals(TorboxProgress.Ready, progress(""""progress":1,$files"""))
        assertEquals(TorboxProgress.Fetching, progress(""""download_present":true,"files":null"""))
    }

    @Test
    fun `what never comes is given up on`() {
        assertEquals(TorboxProgress.Fetching, progress(null, hours = 23))
        assertEquals(TorboxProgress.Gone, progress(null, hours = 25))
        assertEquals(TorboxProgress.Fetching, progress(""""progress":0.4""", hours = 25))
        assertEquals(TorboxProgress.Gone, progress(""""progress":0.4""", hours = 24 * 8))
    }

    @Test
    fun `what was waited for before seasons came along is still read`() {
        assertEquals(null, json.decodeFromString<TorboxPending>("""{"id":"7","title":"Dune","addedAtMs":1}""").season)
        val waiting = pending.copy(season = TorboxSeason(CloudTitle("tt1", "series", "Show"), 3))
        assertEquals(waiting, json.decodeFromString<TorboxPending>(json.encodeToString(waiting)))
    }

    @Test
    fun `the files of a torrent leave out what comes along with it`() {
        fun file(id: String?, name: String, size: Long) = CloudLibraryFile(id = id, name = name, sizeBytes = size)
        fun torrent(vararg files: CloudLibraryFile) =
            CloudLibraryItem(providerId = "torbox", providerName = "TorBox", id = "7", type = CloudLibraryItemType.Torrent, name = "Dune", files = files.toList())
        val names = EverythingSearch.filesOf(torrent(file("1", "info.nfo", 9), file("2", "a.epub", 1), file("3", "b.epub", 2), file(null, "c.epub", 3)))
            .map { it.file.name }
        assertEquals(listOf("b.epub", "a.epub"), names)
        assertEquals(1, EverythingSearch.filesOf(torrent(file("1", "readme.txt", 9))).size)
    }
}
