package com.nuvio.mobilemedia

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.nuvio.mobilemedia.youtube.YouTubeSettings
import com.nuvio.mobilemedia.youtube.YtPlayable
import com.nuvio.mobilemedia.youtube.mediaItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A Free-Tube video while the app is away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VideoOutsideTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val told = mutableListOf<Boolean>()
    private var cleared = 0
    private var open by mutableStateOf(true)
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @After fun tidy() { MobileMedia.videoWindow = null }

    private fun pick(value: WhenLeaving) =
        app.getSharedPreferences("youtube_settings_7", Context.MODE_PRIVATE).edit().putString("when_leaving", value.name).commit()

    private fun start(loops: Boolean = false): ExoPlayer {
        MobileMedia.videoWindow = object : VideoWindow {
            override fun show(activity: Activity, allowed: Boolean, playing: Boolean, width: Int, height: Int, pause: () -> Unit, toggle: () -> Unit) {
                told += allowed
            }
            override fun clear(activity: Activity) { cleared++ }
        }
        val player = compose.runOnUiThread {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            ExoPlayer.Builder(app).build().apply { playWhenReady = true }
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (open) videoOutsideApp(player, profile = 7, loops = loops)
            }
        }
        compose.waitForIdle()
        return player
    }

    private fun move(state: Lifecycle.State) = compose.runOnUiThread { owner.lifecycle.currentState = state }
    private fun ExoPlayer.on() = compose.runOnUiThread { playWhenReady }
    private fun ExoPlayer.picture() = compose.runOnUiThread { C.TRACK_TYPE_VIDEO !in trackSelectionParameters.disabledTrackTypes }

    @Test fun aVideoGoesOnWithoutItsPictureUntilTheAppIsBack() {
        assertEquals(WhenLeaving.WINDOW, YouTubeSettings.whenLeaving(app, 7))
        val player = start()
        assertTrue(told.last())
        move(Lifecycle.State.STARTED)
        assertTrue("the small window still shows it", player.on() && player.picture())
        move(Lifecycle.State.CREATED)
        assertTrue(player.on())
        assertFalse(player.picture())
        move(Lifecycle.State.RESUMED)
        assertTrue(player.on() && player.picture())
    }

    @Test fun soundOnlyNeverAsksForTheWindow() {
        pick(WhenLeaving.SOUND)
        val player = start()
        assertFalse(told.any { it })
        move(Lifecycle.State.CREATED)
        assertTrue(player.on())
    }

    @Test fun pausePauses() {
        pick(WhenLeaving.PAUSE)
        val player = start()
        move(Lifecycle.State.STARTED)
        assertFalse(player.on())
    }

    @Test fun aShortStopsOnceNobodySeesIt() {
        val player = start(loops = true)
        move(Lifecycle.State.STARTED)
        assertTrue(player.on())
        move(Lifecycle.State.CREATED)
        assertFalse(player.on())
    }

    @Test fun closingTheVideoGivesTheWindowBack() {
        start()
        compose.runOnUiThread { open = false }
        compose.waitForIdle()
        assertEquals(1, cleared)
        assertNull(OutsideVideo.current)
    }

    @Test fun theNotificationsButtonsGoToTheNextAndPreviousVideo() {
        val exo = ExoPlayer.Builder(app).build()
        val asked = mutableListOf<String>()
        val player = VideoSessionPlayer(exo, { asked += "next" }, { asked += "previous" })
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        player.seekToNext()
        player.seekToPrevious()
        assertEquals(listOf("next", "previous"), asked)
        assertFalse(VideoSessionPlayer(exo, null, null).isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        exo.release()
    }

    @Test fun theNotificationKnowsTheVideo() {
        val item = YtPlayable("https://example.org/v", "A video", "https://example.org/p.jpg", "abc").mediaItem()
        assertEquals("A video", item.mediaMetadata.title)
        assertEquals("https://example.org/p.jpg", item.mediaMetadata.artworkUri.toString())
    }
}
