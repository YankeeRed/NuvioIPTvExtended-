package com.nuvio.mobilemedia.music

import android.app.Application
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the lock screen's buttons do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicSessionPlayerTest {
    @Test
    fun nextAndPreviousAreOfferedAndGoToTheQueue() {
        val exo = ExoPlayer.Builder(ApplicationProvider.getApplicationContext<Application>()).build()
        val asked = mutableListOf<String>()
        val player = MusicSessionPlayer(exo, { asked += "next" }, { asked += "previous" }, { asked += "pause" }, { asked += "play"; true })
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
        player.seekToNext()
        player.seekToPrevious()
        player.play()
        assertEquals(listOf("next", "previous", "play"), asked)
        exo.release()
    }
}
