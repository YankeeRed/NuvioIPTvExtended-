package com.nuvio.app.features.cloud

import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CloudTitlesTest {
    @Test
    fun releaseNamesAreTakenApart() {
        fun check(raw: String, title: String, year: Int? = null, season: Int? = null, episode: Int? = null, series: Boolean = false) =
            assertEquals(ReleaseName(title, year, season, episode, series), ReleaseName.parse(raw), raw)

        check("Show.Name.S01E02.1080p.WEB-DL.x264-GRP.mkv", "Show Name", season = 1, episode = 2, series = true)
        check("The.Film.2019.2160p.UHD.BluRay.x265.mkv", "The Film", year = 2019)
        check("Blade Runner 2049 (2017) [1080p]", "Blade Runner 2049", year = 2017)
        check("1917.2019.1080p.BluRay", "1917", year = 2019)
        check("[Group] Some Anime - 05 (1080p) [ABCD1234].mkv", "Some Anime", episode = 5, series = true)
        check("Show Name Season 3 Complete 720p", "Show Name", season = 3, series = true)
        check("Show.Name.2021.S02.1080p.WEBRip", "Show Name", year = 2021, season = 2, series = true)
        check("www.site.org - Charlottes.Web.2006.DVDRip.avi", "Charlottes Web", year = 2006)
        check("folder/Show 3x07 Title.mp4", "Show", season = 3, episode = 7, series = true)
        check("[Group] Show Name 2nd Season - 05 [1080p]", "Show Name", season = 2, episode = 5, series = true)
        check("[Group][Show Name][01][1080p]", "Show Name", episode = 1, series = true)
        assertNull(ReleaseName.parse("..."))
    }

    private fun file(name: String) = CloudLibraryFile(id = name, name = name)
    private fun item(id: String, name: String, vararg files: String) =
        CloudLibraryItem("torbox", "Torbox", id, CloudLibraryItemType.Torrent, name, files = files.map(::file))

    private val show = CloudTitle("tt1", "series", "Show")
    private val second = item("1", "Show.S01E02", "Show.S01E02.mkv")
    private val pack = item("2", "Show.S01", "Show.S01E03.mkv", "Show.S01E01.mkv")

    @Test
    fun filesOfOneShowShareAPosterInEpisodeOrder() {
        val other = item("3", "unknown", "unknown.mkv")
        val groups = groupCloudItems(listOf(second, other, pack)) { if (it == other) null else show }
        assertEquals(listOf(show, null), groups.map { it.title })
        assertEquals(listOf("Show.S01E01.mkv", "Show.S01E02.mkv", "Show.S01E03.mkv"), groups[0].files.map { it.second.name })
    }

    @Test
    fun aFinishedCloudFileCountsForItsEpisode() {
        val entry = WatchProgressEntry(
            contentType = "cloud", parentMetaId = second.stableKey, parentMetaType = "cloud",
            videoId = second.playbackVideoId(second.files.first()), title = "file",
            lastPositionMs = 1, durationMs = 1, lastUpdatedEpochMs = 1, isCompleted = true,
        )
        val linked = assertNotNull(CloudTitles.asWatchedTitle(entry, second, show))
        assertEquals(listOf("tt1", "series", 1, 2), listOf(linked.parentMetaId, linked.parentMetaType, linked.seasonNumber, linked.episodeNumber))
        assertNull(CloudTitles.asWatchedTitle(entry, second, null))
    }
}
