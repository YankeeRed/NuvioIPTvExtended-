package com.nuvio.app.features.cloud

import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.streams.isSelectableForPlayback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CloudStreamsTest {
    private fun file(name: String, size: Long = 1_000) = CloudLibraryFile(id = name, name = name, sizeBytes = size)
    private fun item(id: String, name: String, vararg files: CloudLibraryFile) =
        CloudLibraryItem("torbox", "Torbox", id, CloudLibraryItemType.Torrent, name, files = files.toList())

    private val show = CloudTitle("tt1", "series", "Show")
    private val pack = item("1", "Show.S01.720p", file("Show.S01E01.mkv"), file("Show.S01E02.mkv"))
    private val single = item("2", "Show.S01E02.1080p", file("Show.S01E02.1080p.mkv"))
    private val second = item("3", "Show.S02.1080p", file("Show.S02E02.mkv"), file("extras.mkv"))

    private fun episode(season: Int, episode: Int, name: String = "Show", ids: Set<String> = setOf("tt1")) =
        CloudWanted(ids, name, 2020, isMovie = false, season = season, episode = episode)

    private fun names(items: List<CloudLibraryItem>, wanted: CloudWanted, titles: Map<String, CloudTitle> = emptyMap()) =
        cloudFilesFor(items, titles, wanted).map { it.second.name }

    @Test
    fun copiesOfAnEpisodeComeTogetherBestFirst() {
        val group = CloudTitleGroup(show, listOf(pack, second, single))
        val episodes = group.episodes()
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 2, null to null), episodes.map { it.season to it.episode })
        assertEquals(listOf("Show.S01E02.1080p.mkv", "Show.S01E02.mkv"), episodes[1].copies.map { it.second.name })
        assertEquals("extras.mkv", episodes.last().copies.single().second.name)
    }

    @Test
    fun aFileWithoutASeasonIsOnlyTheFirstOneWhenThatIsClear() {
        val anime = item("4", "[Group] Show", file("[Group] Show - 05 [1080p].mkv"))
        val several = item("5", "Show S01-S03", file("Show - 05.mkv"))
        assertEquals(1 to 5, CloudTitleGroup(show, listOf(anime)).episodes().single().let { it.season to it.episode })
        assertEquals(null to 5, CloudTitleGroup(show, listOf(several)).episodes().single().let { it.season to it.episode })
        val titles = mapOf(anime.stableKey to show, several.stableKey to show)
        assertEquals(listOf("[Group] Show - 05 [1080p].mkv"), names(listOf(anime, several), episode(1, 5), titles))
    }

    @Test
    fun anEpisodeIsFoundByWhatTheItemIsOrByItsName() {
        val items = listOf(pack, single, second)
        assertEquals(listOf("Show.S01E02.1080p.mkv", "Show.S01E02.mkv"), names(items, episode(1, 2)))
        assertEquals(listOf("Show.S02E02.mkv"), names(items, episode(2, 2)))
        assertEquals(emptyList(), names(items, episode(1, 2, name = "Other")))
        // Under another name, once it was looked up.
        assertEquals(listOf("Show.S01E01.mkv"), names(items, episode(1, 1, name = "La serie"), mapOf(pack.stableKey to show)))
        // The same name, but known to be another show.
        assertEquals(emptyList(), names(listOf(pack), episode(1, 1, ids = setOf("tt2")), mapOf(pack.stableKey to show)))
    }

    @Test
    fun aFilmNeedsItsYearAndLeavesOutExtras() {
        fun film(year: Int) = CloudWanted(setOf("tt9"), "The Film", year, isMovie = true)
        val dated = item("6", "The.Film.2019.1080p", file("The.Film.2019.mkv", 9_000), file("Sample.mkv", 8_000), file("Making of.mkv", 500))
        val undated = item("7", "The Film", file("The Film.mkv"))
        assertEquals(listOf("The.Film.2019.mkv"), names(listOf(dated, undated), film(2019)))
        assertEquals(emptyList(), names(listOf(dated, undated), film(1984)))
    }

    @Test
    fun aCloudSourceGetsItsLinkWhenPicked() {
        val stream = cloudStream(pack, pack.files[1], "Your cloud")
        assertTrue(stream.isSelectableForPlayback(debridEnabled = false))
        assertFalse(stream.isTorrentStream)
        assertTrue(DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream))
        assertFalse(DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream.copy(url = "https://host/file")))
        assertEquals("Torbox\n720p", stream.name)
        // The next episode carries on from the same torrent.
        assertEquals(stream.behaviorHints.bingeGroup, cloudStream(pack, pack.files[0], "").behaviorHints.bingeGroup)
        assertNotEquals(stream.behaviorHints.bingeGroup, cloudStream(single, single.files[0], "").behaviorHints.bingeGroup)
    }
}
