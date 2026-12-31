package com.nuvio.mobilemedia.music

import android.app.Application
import android.os.Looper
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Like and dislike: what counts as the same song, and that the phone's media controls get the two buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicRatingsTest {
    private fun song(id: String, title: String, artist: String = "Mira Vale") = Song(id, title, artist, null)

    @Test
    fun aDislikedSongIsMetInEveryVersion() {
        val disliked = Dislikes(listOf(StoredSong("a", "Slow Train Home", "Mira Vale")))
        assertTrue(song("a", "Another title") in disliked)
        assertTrue(song("b", "Slow Train Home") in disliked)
        assertFalse(song("c", "Glass Garden") in disliked)
        assertFalse(song("a", "Slow Train Home") in Dislikes(emptyList()))
    }

    @Test
    fun aDislikedSongIsNotPlayedByItself() {
        val taste = ListenTaste(emptyList(), 1_000L, listOf(StoredSong("a", "Slow Train Home", "Mira Vale")))
        val radio = listOf(song("a", "Slow Train Home"), song("b", "Low Tide", "Fern Atlas"), song("c", "Glass Garden", "Odd Lanterns"))
        assertEquals(listOf("b", "c"), moreSongs(listOf(song("q", "Neon Harbour", "The Paper Boats")), listOf(radio), emptySet(), taste::isUnwanted).map { it.videoId })
    }

    @Test
    fun theMediaControlsGetBothButtons() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val exo = ExoPlayer.Builder(app).build()
        val session = MediaSession.Builder(app, exo).setId("ratings").setCallback(object : MediaSession.Callback {
            override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo) = withRatings(session, controller)
        }).setMediaButtonPreferences(ratingButtons(app, SongRating.NONE, episode = false)).build()
        val controls = notificationController(app, session)
        try {
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(controls.isDone)
            assertEquals(listOf(COMMAND_DISLIKE to "Dislike", COMMAND_LIKE to "Like"), session.shown())
            session.setMediaButtonPreferences(ratingButtons(app, SongRating.LIKED, episode = false))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf(COMMAND_DISLIKE to "Dislike", COMMAND_LIKE to "Liked"), session.shown())
            session.setMediaButtonPreferences(ratingButtons(app, SongRating.NONE, episode = true))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(emptyList<Pair<String, String>>(), session.shown())
        } finally {
            MediaController.releaseFuture(controls)
            session.release()
            exo.release()
        }
    }

    @Test
    fun theButtonsShowTheRating() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(listOf(CommandButton.ICON_THUMB_DOWN_FILLED, CommandButton.ICON_HEART_UNFILLED), ratingButtons(app, SongRating.DISLIKED, false).map { it.icon })
        assertEquals(listOf(CommandButton.ICON_THUMB_DOWN_UNFILLED, CommandButton.ICON_HEART_FILLED), ratingButtons(app, SongRating.LIKED, false).map { it.icon })
    }

    /** The buttons in the state Android hands to the lock screen and the notification: action and name. Media3 keeps it to itself. */
    private fun MediaSession.shown(): List<Pair<String, String>> {
        fun Any.read(field: String): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
            .first { it.name == field }.apply { isAccessible = true }.get(this)!!
        fun Any.ask(method: String): Any = javaClass.methods.first { it.name == method && it.parameterCount == 0 }.apply { isAccessible = true }.invoke(this)!!
        val state = read("impl").read("sessionLegacyStub").read("sessionCompat").ask("getController").ask("getPlaybackState")
        return (state.ask("getCustomActions") as List<*>).map { it!!.ask("getAction") as String to it.ask("getName").toString() }
    }
}
