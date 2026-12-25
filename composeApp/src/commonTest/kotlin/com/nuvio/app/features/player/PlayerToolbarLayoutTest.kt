package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerToolbarLayoutTest {
    @Test
    fun `a layout is the same after saving it`() {
        val layout = PlayerToolbarLayout.Default
            .withPlacement(PlayerToolbarButton.RATE, PlayerToolbarPlacement.BAR)
            .withPlacement(PlayerToolbarButton.SPEED, PlayerToolbarPlacement.HIDDEN)
            .moved(3, 0)
        assertEquals(layout, PlayerToolbarLayout.decode(layout.encode()))
        assertEquals(PlayerToolbarButton.SUBTITLES, layout.entries.first().button)
        assertEquals(listOf(PlayerToolbarButton.SPEED), layout.buttons(PlayerToolbarPlacement.HIDDEN))
    }

    @Test
    fun `buttons an old layout does not know are added and unknown ones left out`() {
        val layout = PlayerToolbarLayout.decode("audio:o,something_else:v,speed:h,audio:v")
        assertEquals(PlayerToolbarButton.entries.toSet(), layout.entries.map { it.button }.toSet())
        assertEquals(PlayerToolbarButton.entries.size, layout.entries.size)
        assertEquals(PlayerToolbarEntry(PlayerToolbarButton.AUDIO, PlayerToolbarPlacement.OVERFLOW), layout.entries.first())
        assertEquals(PlayerToolbarLayout.Default, PlayerToolbarLayout.decode(null))
        assertEquals(PlayerToolbarLayout.Default, PlayerToolbarLayout.decode("nonsense"))
    }

    @Test
    fun `picture sizes and bitrates are named`() {
        assertEquals("1080p", videoSizeLabel(1920, 800))
        assertEquals("4K", videoSizeLabel(3840, 2160))
        assertEquals("720p", videoSizeLabel(720, 1280))
        assertNull(videoSizeLabel(0, 0))
        assertEquals("5.2 Mbps", bitrateLabel(5_200_000))
        assertEquals("640 kbps", bitrateLabel(640_000))
        assertNull(bitrateLabel(0))
    }

    @Test
    fun `back keeps a playing video and closes a paused one`() {
        val playing = PlayerPlaybackSnapshot(isLoading = false, isPlaying = true)
        assertTrue(isPlayingForBack(playing, shouldPlay = true))
        assertTrue(isPlayingForBack(playing.copy(isPlaying = false, isLoading = true), shouldPlay = true))
        assertFalse(isPlayingForBack(playing.copy(isPlaying = false), shouldPlay = true))
        assertFalse(isPlayingForBack(playing.copy(isPlaying = false, isLoading = true), shouldPlay = false))
        assertFalse(isPlayingForBack(playing.copy(isEnded = true), shouldPlay = true))
    }
}
