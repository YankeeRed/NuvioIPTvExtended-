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

    @Test
    fun everyWayANameIsWrittenIsFound() {
        fun check(raw: String, vararg names: String) = assertEquals(names.toList(), namesIn(raw), raw)

        check(
            "[Judas] Kinsou no Vermeil Gakeppuchi Majutsushi (Vermeil in Gold) (Season 01) [1080p][HEVC x265 10bit]",
            "Vermeil in Gold", "Kinsou no Vermeil Gakeppuchi Majutsushi",
        )
        check("[TakaNishi] Itai no wa Iya nano de Omoimasu (Bofuri) S2 - 12 [2160p][46E4B1F4].mkv", "Bofuri", "Itai no wa Iya nano de Omoimasu")
        check("[Judas] 29-sai Dokushin no Nichijou  (An Adventurer`s Daily Grind at Age 29) (Season 01) [1080p]", "An Adventurer's Daily Grind at Age 29", "29-sai Dokushin no Nichijou")
        check(
            "[Judas] Netoge no Yome (Season 1) [BD 1080p][Dual-Audio][Eng-Subs] (And You Thought There Is Never a Girl Online)",
            "And You Thought There Is Never a Girl Online", "Netoge no Yome",
        )
        check(
            "[NC-Raws] 因为太怕痛就全点防御力了。第二季 Itai Bougyoryoku ni Omoimasu. 2 - 02 (B-Global 3840x2160 HEVC AAC MKV)",
            "Itai Bougyoryoku ni Omoimasu 2", "Itai Bougyoryoku ni Omoimasu", "因为太怕痛就全点防御力了",
        )
        check("Клаус.2019.WEB-DL.2160p", "Klaus", "Клаус")
        check("[Erai-raws] Tensei Shitara Ken Deshita II - 11 [720p HIDIVE WEB-DL AVC AAC][3DFC7D63]", "Tensei Shitara Ken Deshita II", "Tensei Shitara Ken Deshita")
        check("[sandoe41] SAO Abridged 01 - 19", "SAO Abridged 01", "SAO Abridged")
        check("Blade.Runner.1982.(Final.Cut).1080p", "Blade Runner")
        check("[Group] Kaiju No. 8 - 03 (1080p)", "Kaiju No 8")
    }

    @Test
    fun theSeasonAtTheEndOfATitleIsKnown() {
        fun season(raw: String) = ReleaseName.parse(raw)?.seasonInTitle
        assertEquals(2, season("[Erai-raws] Tensei Shitara Ken Deshita II - 11 [720p]"))
        assertEquals(2, season("[NC-Raws] 因为太怕痛就全点防御力了。第二季 Itai Omoimasu. 2 - 02 (HEVC)"))
        assertNull(season("[Group] Kaiju No. 8 - 03 (1080p)"))
        assertNull(season("[Group] Mob Psycho 100 - 05"))
        assertNull(season("Toy Story 2 1999 1080p"))
        assertEquals(true, isSeasonOf(2, "Reincarnated as a Sword"))
        assertEquals(false, isSeasonOf(2, "Tiger & Bunny II"))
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
