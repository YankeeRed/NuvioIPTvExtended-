package com.nuvio.app.features.insights

import com.nuvio.app.features.torrentsearch.TorrentSearchSource
import com.nuvio.app.features.torrentsearch.TorrentSearchType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HistoryBackupTest {
    private val show = HistoryTitle("show", "series", "Show")
    private fun play(at: Long, episode: Int = 1) = WatchPlay(
        title = show.key, videoId = "show:1:$episode", season = 1, episode = episode, startedAtMs = at, endedAtMs = at,
        positionMs = 1L, durationMs = 2L, finished = true, watchedMs = 1L,
    )
    private fun month(vararg plays: WatchPlay) = HistoryMonth(mapOf(show.key to show), plays.toList())
    private val prowlarr = TorrentSearchSource("own", TorrentSearchType.Prowlarr, "http://127.0.0.1:9696", "secret")

    @Test
    fun `a backup comes back as it was`() {
        val history = WatchHistory(mapOf("2026-12" to month(play(1), play(2))))
        val backup = assertNotNull(parseHistoryBackup(historyBackupText(history, listOf(prowlarr), withKeys = true)))
        assertEquals(history.months, backup.months)
        assertEquals(2, backup.plays)
        assertEquals("secret", backup.torrentSites.single().apiKey)
    }

    @Test
    fun `keys are only in it when asked for`() {
        val text = historyBackupText(WatchHistory(), listOf(prowlarr), withKeys = false)
        assertFalse("secret" in text)
        assertTrue("127.0.0.1" in text)
    }

    @Test
    fun `other files are refused and odd month names dropped`() {
        assertNull(parseHistoryBackup("hello"))
        assertNull(parseHistoryBackup("""{"months":{}}"""))
        val text = historyBackupText(WatchHistory(mapOf("2026-13" to month(play(1)), "../x" to month(play(1)), "2026-01" to month(play(1)))), emptyList(), false)
        assertEquals(setOf("2026-01"), parseHistoryBackup(text)?.months?.keys)
    }

    @Test
    fun `restoring twice adds nothing the second time`() {
        val own = month(play(3))
        val merged = mergedMonth(own, month(play(1), play(3)))
        assertEquals(listOf(1L, 3L), merged.plays.map { it.startedAtMs })
        assertSame(merged, mergedMonth(merged, month(play(1), play(3))))
    }

    @Test
    fun `only missing sites and keys are restored`() {
        var ids = 0
        fun restore(own: List<TorrentSearchSource>, vararg saved: BackupSite) = sitesToRestore(own, saved.toList()) { "new${ids++}" }
        val withKey = BackupSite(prowlarr.type, prowlarr.url, "saved")
        assertEquals(listOf(prowlarr.copy(id = "new0", apiKey = "saved")), restore(emptyList(), withKey, withKey))
        assertEquals(emptyList(), restore(listOf(prowlarr), withKey))
        assertEquals(listOf(prowlarr.copy(apiKey = "saved")), restore(listOf(prowlarr.copy(apiKey = "")), withKey))
        assertEquals(emptyList(), restore(emptyList(), BackupSite(TorrentSearchType.Jackett, "not a web address")))
    }
}
