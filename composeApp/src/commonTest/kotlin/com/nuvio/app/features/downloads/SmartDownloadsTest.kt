package com.nuvio.app.features.downloads

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.streams.STREAM_FILTER_DUAL_AUDIO
import com.nuvio.app.features.streams.STREAM_FILTER_ENGLISH_DUB
import com.nuvio.app.features.streams.StreamFilterGroup
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.serialization.json.Json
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

    private fun stream(name: String) = StreamItem(name = name, addonName = "Addon", addonId = "addon")
    private val sub = stream("[Group] Show - 05 (1080p HEVC) English Subs")
    private val dub = stream("Show S01E05 1080p WEB x264 English Dub")
    private val dualAv1 = stream("[Group] Show S01E05 [1080p AV1 Dual Audio]")
    private val av1 = stream("[Group] Show - 05 (1080p AV1)")

    private fun preferring(vararg picks: Pair<StreamFilterGroup, String>) =
        picks.fold(SmartDownloadSettings()) { settings, (group, option) -> settings.togglePreferred(group, option) }

    private val anime = preferring(
        StreamFilterGroup.CODEC to "AV1",
        StreamFilterGroup.DUB to STREAM_FILTER_ENGLISH_DUB,
        StreamFilterGroup.DUB to STREAM_FILTER_DUAL_AUDIO,
    )

    @Test
    fun `nothing preferred leaves the sources as they are`() =
        assertEquals(listOf(listOf(sub, dub)), smartDownloadTiers(listOf(sub, dub), emptyMap(), onlyPreferred = true))

    @Test
    fun `preferred sources come first and a dub counts more than the codec`() {
        assertEquals(
            listOf(listOf(dualAv1), listOf(dub), listOf(av1), listOf(sub)),
            smartDownloadTiers(listOf(sub, av1, dub, dualAv1), anime.preferredTags, onlyPreferred = false),
        )
        assertEquals(
            listOf(listOf(dualAv1)),
            smartDownloadTiers(listOf(sub, av1, dub, dualAv1), anime.preferredTags, onlyPreferred = true),
        )
    }

    @Test
    fun `picking twice takes it back and the choices survive saving`() {
        assertEquals(SmartDownloadSettings(), preferring(StreamFilterGroup.CODEC to "AV1", StreamFilterGroup.CODEC to "AV1"))
        val text = Json.encodeToString(SmartDownloadSettings.serializer(), anime)
        assertEquals(anime, Json.decodeFromString(SmartDownloadSettings.serializer(), text))
        // A group this version doesn't know is left alone.
        assertEquals(emptyMap(), SmartDownloadSettings(prefer = mapOf("LATER" to setOf("x"))).preferredTags)
    }

    private fun item(show: String, episode: Int?, smart: Boolean = true, status: DownloadStatus = DownloadStatus.Completed) = DownloadItem(
        id = "$show:$episode", contentType = if (episode == null) "movie" else "series", parentMetaId = show,
        parentMetaType = if (episode == null) "movie" else "series", videoId = "$show:1:$episode", title = show,
        seasonNumber = episode?.let { 1 }, episodeNumber = episode, streamTitle = "", providerName = "", sourceUrl = "",
        fileName = "$show-$episode.mkv", status = status, createdAtEpochMs = 0L, updatedAtEpochMs = 0L, smart = smart,
    )

    @Test
    fun `only a finished episode of this show counts as downloaded`() {
        val items = listOf(item("a", 1), item("a", 2, status = DownloadStatus.Downloading), item("b", 3), item("a", null))
        assertEquals(listOf(1), (1..3).filter { items.isEpisodeDownloaded("a", 1, it) })
        assertEquals(false, items.isEpisodeDownloaded("a", 2, 1))
        assertEquals(false, items.isEpisodeDownloaded("a", null, null))
    }

    @Test
    fun `locked shows and episodes stay after watching`() {
        val items = listOf(item("a", 1), item("a", 2), item("b", 1), item("b", 2, smart = false), item("b", 3, status = DownloadStatus.Downloading))
        fun removed(settings: SmartDownloadSettings) = settings.removable(items) { 0L }.map { it.id }
        val settings = SmartDownloadSettings(removeWatched = true)
        assertEquals(listOf("a:1", "a:2", "b:1"), removed(settings))
        assertEquals(listOf("a:2", "b:1"), removed(settings.lock(items[0], true)))
        assertEquals(listOf("b:1"), removed(settings.lockShow("a", true)))
        assertEquals(settings, settings.lockShow("a", true).lockShow("a", false).lock(items[0], true).lock(items[0], false))
        assertEquals(emptyList(), settings.removable(items) { null })
        assertEquals(emptyList(), removed(SmartDownloadSettings()))
        // A film with the id of a locked show isn't that show.
        assertEquals(false, settings.lockShow("a", true).isLocked(item("a", null)))
        assertEquals(true, settings.lock(item("a", null), true).isLocked(item("a", null)))
    }

    @Test
    fun `all downloads go after watching once that is picked`() {
        val own = item("b", 2, smart = false).copy(createdAtEpochMs = 100)
        val film = item("c", null, smart = false).copy(createdAtEpochMs = 100)
        val inFolder = film.copy(id = "folder", folder = DownloadFolder("content://x", "X"))
        val items = listOf(item("a", 1), own, film, inFolder)
        val all = SmartDownloadSettings(removeWatched = true, removeAllWatched = true)
        assertEquals(listOf("a:1"), all.copy(removeAllWatched = false).removable(items) { 200 }.map { it.id })
        assertEquals(listOf("a:1", "b:2", "c:null"), all.removable(items) { 200 }.map { it.id })
        assertEquals(listOf("a:1", "b:2"), all.lock(film, true).removable(items) { 200 }.map { it.id })
        // Watched before it was downloaded: kept to watch again.
        assertEquals(listOf("a:1"), all.removable(items) { 50 }.map { it.id })
        assertEquals(emptyList(), all.copy(removeWatched = false).removable(items) { 200 })
    }

    private fun watched(percent: Long, type: String = "series", episode: Int? = 1) = WatchProgressEntry(
        contentType = type, parentMetaId = "a", parentMetaType = type, videoId = "a:1:1", title = "A",
        seasonNumber = episode?.let { 1 }, episodeNumber = episode, lastPositionMs = percent * 1_000, durationMs = 100_000, lastUpdatedEpochMs = 0,
    )

    @Test
    fun `the next episode waits for the percentage picked`() {
        val half = SmartDownloadSettings(nextAtPercent = 50)
        assertEquals(listOf(false, true, true), listOf(49L, 50L, 90L).map { half.wantsNextAfter(watched(it)) })
        assertEquals(false, half.wantsNextAfter(watched(90, "movie", null)))
        assertEquals(false, SmartDownloadSettings().wantsNextAfter(watched(90)))
        assertEquals(true, half.isOn)
        assertEquals(false, half.worksInBackground)
        assertEquals(true, SmartDownloadSettings(episodes = 1).worksInBackground)
    }
}
