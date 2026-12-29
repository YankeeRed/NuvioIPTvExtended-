package com.nuvio.app.features.downloads

import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadLookupTest {
    private fun item(show: String, name: String, episode: Int?, episodeName: String?, status: DownloadStatus = DownloadStatus.Completed) = DownloadItem(
        id = "$show:$episode", contentType = "series", parentMetaId = show, parentMetaType = "series",
        videoId = "$show:1:$episode", title = name, seasonNumber = episode?.let { 1 }, episodeNumber = episode, episodeTitle = episodeName,
        streamTitle = "", providerName = "", sourceUrl = "", fileName = "$show-$episode.mkv", status = status,
        createdAtEpochMs = 0L, updatedAtEpochMs = 0L,
    )

    private val saved = listOf(
        item("tt9529546", "BOFURI", 1, "Defense and First Battle"),
        item("tt9529546", "BOFURI", 2, "Episode 2"),
        item("tt9529546", "BOFURI", 3, "Defense and Friends", DownloadStatus.Downloading),
    )

    private fun found(id: String, episode: Int?, show: String? = "Bofuri", name: String? = null) =
        saved.savedCopies(EpisodeLookup(id, 1, episode, show, name)).map { it.id }

    @Test
    fun aShowOpenedUnderAnotherIdFindsItsEpisodes() {
        assertEquals(listOf("tt9529546:1"), found("tmdb:88046", 1, name = "Defense and first battle."))
        assertEquals(listOf("tt9529546:1"), found("tmdb:88046", 1))
        assertEquals(listOf("tt9529546:2"), found("tmdb:88046", 2, name = "Defense and Friends"))
        assertEquals(listOf("tt9529546:1"), found("tt9529546", 1, show = null))
    }

    @Test
    fun anotherShowOrAnUnfinishedEpisodeIsLeftAlone() {
        // The same name with other episodes is a remake, and so is another id of the same service.
        assertEquals(emptyList(), found("tmdb:1", 1, name = "A New Beginning"))
        assertEquals(emptyList(), found("tt1", 1, name = "Defense and First Battle"))
        assertEquals(emptyList(), found("tmdb:88046", 1, show = "Overlord"))
        assertEquals(emptyList(), found("tmdb:88046", 1, show = null))
        assertEquals(emptyList(), found("tmdb:88046", 3))
        assertEquals(emptyList(), found("tmdb:88046", null))
    }

    @Test
    fun theCopyUnderTheShowsOwnIdComesFirst() {
        val both = saved + item("tmdb:88046", "BOFURI", 1, "Defense and First Battle")
        assertEquals("tmdb:88046", both.savedCopies(EpisodeLookup("tmdb:88046", 1, 1, "Bofuri")).first().parentMetaId)
    }
}
