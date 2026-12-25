package com.nuvio.app.features.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MiniPlayerTest {
    private fun allowed(url: String, torrent: Boolean = false, singleUse: Boolean = false, party: Boolean = false) =
        canPlayInMiniPlayer(url, torrent, singleUse, party)

    @Test
    fun `plain links and downloaded files can move to the small window`() {
        assertTrue(allowed("https://cdn.example.com/show/s01e01.mkv"))
        assertTrue(allowed("http://192.168.1.20:8096/video"))
        assertTrue(allowed("file:///storage/emulated/0/Movies/a.mkv"))
        assertTrue(allowed("content://downloads/1"))
    }

    @Test
    fun `sources that stop with the full player cannot`() {
        assertFalse(allowed("http://127.0.0.1:8090/stream"))
        assertFalse(allowed("http://localhost:8090/stream"))
        assertFalse(allowed("http://[::1]:8090/stream"))
        assertFalse(allowed(""))
        assertFalse(allowed("https://cdn.example.com/a.mkv", torrent = true))
        assertFalse(allowed("https://cdn.example.com/a.mkv", singleUse = true))
        assertFalse(allowed("https://cdn.example.com/a.mkv", party = true))
    }

    @Test
    fun `the card stays inside the window`() {
        val bounds = IntSize(1000, 2000)
        val card = IntSize(400, 300)
        assertEquals(IntOffset(0, 0), clampMiniPlayerOffset(Offset(50f, -20f), bounds, card, margin = 10))
        assertEquals(IntOffset(-580, 1640), clampMiniPlayerOffset(Offset(-5000f, 5000f), bounds, card, margin = 10))
        assertEquals(IntOffset(0, 0), clampMiniPlayerOffset(Offset(-10f, 10f), IntSize(300, 200), card, margin = 10))
    }
}
