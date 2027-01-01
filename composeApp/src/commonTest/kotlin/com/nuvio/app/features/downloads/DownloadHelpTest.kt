package com.nuvio.app.features.downloads

import com.nuvio.app.features.health.HealthItem
import com.nuvio.app.features.health.HealthKind
import com.nuvio.app.features.health.HealthLight
import com.nuvio.app.features.health.HealthResult
import com.nuvio.app.features.health.HealthState
import com.nuvio.app.features.health.guidesHealth
import com.nuvio.app.features.health.lightOf
import com.nuvio.app.features.health.playlistsHealth
import com.nuvio.app.features.livetv.model.EpgSource
import com.nuvio.app.features.livetv.model.PlaylistSource
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.quality.MobileDataLimit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stuck downloads, the storage limit, the starfish's run, mobile data and the health page. */
class DownloadHelpTest {
    private fun item(id: String, status: DownloadStatus = DownloadStatus.Downloading, bytes: Long = 0L, total: Long? = null, created: Long = 0L, episode: Int = 1) = DownloadItem(
        id = id, contentType = "series", parentMetaId = "show", parentMetaType = "series", videoId = id, title = "Show", seasonNumber = 1, episodeNumber = episode,
        streamTitle = "Source $id", providerName = "", sourceUrl = "https://example.com/$id", fileName = "$id.mkv", status = status,
        downloadedBytes = bytes, totalBytes = total, createdAtEpochMs = created, updatedAtEpochMs = 0L,
    )

    private val start = 1_000_000L

    @Test
    fun `a download without an answer is named once and after a minute`() {
        val watch = DownloadWatch()
        val items = listOf(item("a"), item("waits"), item("runs", bytes = 5))
        val asking = setOf("a", "runs")
        assertEquals(emptyList(), watch.stuck(items, asking, online = true, nowMs = start))
        assertEquals(emptyList(), watch.stuck(items, asking, online = true, nowMs = start + 59_000))
        assertEquals(listOf("a"), watch.stuck(items, asking, online = true, nowMs = start + 60_000).map { it.id })
        assertEquals(emptyList(), watch.stuck(items, asking, online = true, nowMs = start + 120_000))
    }

    @Test
    fun `without internet the minute starts over`() {
        val watch = DownloadWatch()
        watch.stuck(listOf(item("a")), setOf("a"), true, start)
        assertEquals(emptyList(), watch.stuck(listOf(item("a")), setOf("a"), false, start + 60_000))
        assertEquals(emptyList(), watch.stuck(listOf(item("a")), setOf("a"), true, start + 61_000))
        assertEquals(1, watch.stuck(listOf(item("a")), setOf("a"), true, start + 121_000).size)
    }

    @Test
    fun `one that fails at its start gets another source but an old failure does not`() {
        val watch = DownloadWatch()
        watch.stuck(listOf(item("a"), item("late", bytes = 50, total = 100), item("old", DownloadStatus.Failed)), emptySet(), true, start)
        val now = listOf(item("a", DownloadStatus.Failed), item("late", DownloadStatus.Failed, 50, 100), item("old", DownloadStatus.Failed))
        assertEquals(listOf("a"), watch.stuck(now, emptySet(), true, start + 5_000).map { it.id })
    }

    @Test
    fun `after three sources it is left alone`() {
        val tried = item("a").copy(triedSources = listOf("1", "2", "3"))
        val watch = DownloadWatch()
        watch.stuck(listOf(tried), setOf("a"), true, start)
        assertEquals(emptyList(), watch.stuck(listOf(tried), setOf("a"), true, start + 90_000))
    }

    private val gb = 1_073_741_824L

    @Test
    fun `room is made with what was watched longest ago and no more than needed`() {
        val settings = SmartDownloadSettings(storageLimitGb = 10)
        val items = listOf("new", "old", "older", "unseen").mapIndexed { i, id -> item(id, DownloadStatus.Completed, 4 * gb, 4 * gb, created = 10, episode = i + 1) }
        val watched = mapOf("new" to 300L, "old" to 200L, "older" to 100L)
        assertEquals(6 * gb, settings.bytesOverLimit(items))
        assertEquals(listOf("older", "old"), settings.toMakeRoom(items) { watched[it.id] }.map { it.id })
        assertEquals(listOf("old", "new"), settings.lock(items[2], true).toMakeRoom(items) { watched[it.id] }.map { it.id })
        // Watched before it was downloaded: kept to be seen again.
        assertEquals(emptyList(), settings.toMakeRoom(items) { 5L })
        assertEquals(emptyList(), SmartDownloadSettings().toMakeRoom(items) { watched[it.id] })
    }

    @Test
    fun `the starfish runs for what is downloading and falls when all of it is there`() {
        val runners = DownloadRunners()
        assertNull(runners.run(listOf(item("before", DownloadStatus.Completed))))
        assertEquals(DownloadRun(0.25f, false), runners.run(listOf(item("a", bytes = 50, total = 100), item("b", bytes = 0, total = 100))))
        assertEquals(DownloadRun(1f, true), runners.run(listOf(item("a", DownloadStatus.Completed), item("b", DownloadStatus.Completed))))
        runners.clear()
        assertNull(runners.run(listOf(item("a", DownloadStatus.Completed))))
    }

    @Test
    fun `on mobile data bigger sources are left out unless nothing else is there`() {
        fun stream(name: String) = StreamItem(name = name, addonName = "Addon", addonId = "addon")
        val big = stream("Movie 2160p WEB-DL 18 GB")
        val fine = stream("Movie 1080p WEB-DL 3 GB")
        val unknown = stream("Movie")
        val limit = MobileDataLimit(height = 1080, sizeGb = 4)
        assertEquals(listOf(fine, unknown), limit.keep(listOf(big, fine, unknown)))
        assertEquals(listOf(big), limit.keep(listOf(big)))
        assertEquals(listOf(big, fine), MobileDataLimit().keep(listOf(big, fine)))
    }

    @Test
    fun `the health of guides and playlists`() {
        val hour = 3_600_000L
        fun guide(name: String, updated: Long, error: String? = null, on: Boolean = true) =
            EpgSource(id = name, name = name, url = "https://example.com/$name", enabled = on, lastUpdatedMs = updated, lastError = error)
        val now = 1_000 * hour
        val good = guide("good", now - hour)
        assertEquals(HealthLight.GOOD, guidesHealth(listOf(good, guide("off", 1, "no", on = false)), 12, now).light)
        val mixed = guidesHealth(listOf(good, guide("old", now - 50 * hour), guide("bad", now, "404")), 12, now)
        assertEquals(HealthLight.LOOK to (listOf("bad") to listOf("old")), mixed.light to (mixed.failed to mixed.old))
        assertEquals(HealthLight.BAD, playlistsHealth(listOf(PlaylistSource("1", "TV", "https://example.com", lastError = "404"))).light)
        assertEquals(HealthLight.OFF, guidesHealth(emptyList(), 12, now).light)
    }

    @Test
    fun `the page shows its worst light`() {
        val items = listOf(HealthItem(HealthKind.INTERNET), HealthItem(HealthKind.ADDON, "One", "1"), HealthItem(HealthKind.ADDON, "Two", "2"))
        assertEquals(3, items.map { it.id }.toSet().size)
        fun state(vararg lights: HealthLight) = HealthState(items.zip(lights.toList()).associate { (item, light) -> item.id to HealthResult(light, "") })
        assertNull(state().worst(items))
        assertEquals(HealthLight.GOOD, state(HealthLight.GOOD, HealthLight.OFF).worst(items))
        assertEquals(HealthLight.BAD, state(HealthLight.GOOD, HealthLight.BAD, HealthLight.LOOK).worst(items))
        assertEquals(listOf(HealthLight.GOOD, HealthLight.LOOK, HealthLight.BAD), listOf(200, 401, 503).map(::lightOf))
        assertTrue(state(HealthLight.BAD).count(items, HealthLight.BAD) == 1)
    }
}
