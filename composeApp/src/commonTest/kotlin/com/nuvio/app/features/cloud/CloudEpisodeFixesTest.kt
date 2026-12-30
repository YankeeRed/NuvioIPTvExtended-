package com.nuvio.app.features.cloud

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.numberedAs
import com.nuvio.app.features.downloads.sortedForSeriesDownloads
import kotlin.test.Test
import kotlin.test.assertEquals

class CloudEpisodeFixesTest {
    private fun video(season: Int, episode: Int, day: String?, minutes: Int? = 24, title: String = "S$season E$episode") =
        MetaVideo(id = "tt1:$season:$episode", title = title, released = day, season = season, episode = episode, runtime = minutes)

    private val seasons = (1..10).map { video(1, it, "2016-01-${10 + it}T00:00:00.000Z") } + (1..10).map { video(2, it, "2017-01-${10 + it}") }
    private val specials = listOf(
        video(0, 1, "2016-02-01", 2, "Short"), video(0, 2, "2016-06-24"), video(0, 3, "2017-07-24"), video(0, 4, "2019-08-30", 90, "The film"),
        video(0, 5, "2016-08-01", 24, "Making of"),
    )

    private fun found(vararg numbers: Pair<Int, Int>, videos: List<MetaVideo> = seasons + specials) =
        ovasAfterSeasons(numbers.map { EpisodeNumber(it.first, it.second) }, videos).map { (from, to) -> (from.season to from.episode) to to.episode }

    @Test
    fun anEpisodeTooManyIsTheOvaThatCameAfterTheSeason() {
        assertEquals(listOf((1 to 11) to 2, (2 to 11) to 3), found(1 to 1, 1 to 10, 1 to 11, 2 to 11))
        assertEquals(emptyList(), found(1 to 10, 2 to 3))
    }

    @Test
    fun nothingIsGuessed() {
        // Two files for one OVA, a gap, and two OVAs for one file.
        assertEquals(emptyList(), found(1 to 11, 1 to 12))
        assertEquals(emptyList(), found(1 to 12))
        assertEquals(emptyList(), found(1 to 11, videos = seasons + specials + video(0, 6, "2016-09-01")))
        // The season is still going on, or not listed at all.
        assertEquals(emptyList(), found(2 to 11, videos = seasons + specials + video(2, 10, null)))
        assertEquals(emptyList(), found(3 to 1))
    }

    @Test
    fun twoOvasFollowInOrder() {
        assertEquals(listOf((1 to 11) to 2, (1 to 12) to 6), found(1 to 12, 1 to 11, videos = seasons + specials + video(0, 6, "2016-09-01")))
    }

    @Test
    fun aDownloadBecomesTheSpecialAndComesLast() {
        fun saved(episode: Int) = DownloadItem(
            id = "$episode", contentType = "series", parentMetaId = "tt1", parentMetaType = "series", videoId = "tt1:1:$episode", title = "Show",
            seasonNumber = 1, episodeNumber = episode, streamTitle = "", providerName = "", sourceUrl = "", fileName = "$episode.mkv",
            status = DownloadStatus.Completed, createdAtEpochMs = 0, updatedAtEpochMs = 0,
        )
        val special = saved(11).numberedAs(specials[1])!!
        assertEquals(listOf("tt1:0:2", "S0 E2", "11.mkv"), listOf(special.videoId, special.episodeTitle, special.fileName))
        assertEquals(listOf(1, 0), listOf(special, saved(3)).sortedForSeriesDownloads().map { it.seasonNumber })
    }
}
