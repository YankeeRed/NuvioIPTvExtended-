package com.nuvio.app.features.downloads

import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.search.EverythingKind
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.torrentsearch.TorrentHit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SeasonPackSearchTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"

    @Test
    fun onlyPacksOfTheShowAndSeasonAreKept() {
        fun check(name: String, expected: Boolean, show: String = "Some Show: The Subtitle", season: Int = 3) =
            assertEquals(expected, isPackOf(name, show, season), name)
        check("Some.Show.S03.1080p.WEB-DL.x265-GRP", true)
        check("Some Show The Subtitle Season 3 Complete 720p", true)
        check("Some.Show.S01-S04.1080p.BluRay", true)
        check("[Group] Original Name (Some Show) S03 [1080p]", true)
        check("Some.Show.S02.1080p", false)
        check("Some.Show.S04-S05.1080p", false)
        check("Some.Show.S03E04.1080p.mkv", false)
        check("Some.Show.Later.S03.1080p", false)
        check("Other.S03.1080p", false)
        // Without a season it is the only one there is.
        check("[Group] Some Show (01-12) [1080p]", false)
        check("[Group] Some Show (01-12) [1080p]", true, season = 1)
    }

    @Test
    fun showsAreAlsoSearchedByTheirShortName() {
        assertEquals(listOf("Some Show: Part S01", "Some Show: Part Season 1", "Some Show S01", "Some Show Season 1"), packQueries("Some Show: Part", 1))
        assertEquals(listOf("Show S12", "Show Season 12"), packQueries("Show", 12))
    }

    private fun stream(text: String, url: String? = null, infoHash: String? = null) =
        StreamItem(name = "Addon 1080p", title = text, url = url, infoHash = infoHash, addonName = "Addon", addonId = "addon")

    @Test
    fun addOnSourcesTellTheirPack() {
        val text = "Show.S03.1080p.WEB-DL\nShow.S03E01.mkv\n👤 12 💾 1.2 GB"
        val pack = assertNotNull(packOf(stream(text, infoHash = hash.uppercase()), 3))
        assertEquals(listOf("Show.S03.1080p.WEB-DL", hash, 12), listOf(pack.title, pack.infoHash, pack.seeders))
        assertEquals(hash, packOf(stream(text, url = "https://addon.example/resolve/key/$hash/0/file.mkv"), 3)?.infoHash)
        assertNull(packOf(stream(text, url = "https://addon.example/file.mkv"), 3))
        assertNull(packOf(stream(text, infoHash = hash), 2))
        assertNull(packOf(stream("Show.S03E01.1080p.mkv", infoHash = hash), 3))
    }

    @Test
    fun whatTorBoxHasComesFirstAndNothingTwice() {
        fun hit(title: String, hash: String?, size: Long? = null, seeders: Int? = null) =
            TorrentHit(title, "site", size, seeders, hash, emptyList(), EverythingKind.Video)
        val results = SeasonPackResults(
            hits = listOf(hit("A 720p", "aa"), hit("B 1080p", "bb", seeders = 1), hit("C 1080p", "cc", seeders = 9), hit("A 720p", "AA", size = 5L)),
            ready = setOf("aa"),
        )
        assertEquals(listOf("A 720p", "C 1080p", "B 1080p"), results.shown.map { it.title })
        assertEquals(5L, results.shown.first().sizeBytes)
    }

    @Test
    fun filesWithoutASeasonAreOfThePickedOne() {
        val show = CloudTitle("tt1", "series", "Show")
        fun numbers(name: String, vararg files: String): List<Pair<Int?, Int?>> {
            val item = CloudLibraryItem("torbox", "TorBox", "1", CloudLibraryItemType.Torrent, name, files = files.map { CloudLibraryFile(id = it, name = it) })
            return packEpisodes(item, show, 3).map { it.season to it.episode }
        }
        assertEquals(listOf<Pair<Int?, Int?>>(3 to 1, 3 to 2), numbers("[Group] Show [Batch]", "[Group] Show - 01.mkv", "[Group] Show - 02.mkv"))
        assertEquals(listOf<Pair<Int?, Int?>>(2 to 1, 3 to 1), numbers("Show S02-S03", "Show.S02E01.mkv", "Show.S03E01.mkv"))
    }
}
