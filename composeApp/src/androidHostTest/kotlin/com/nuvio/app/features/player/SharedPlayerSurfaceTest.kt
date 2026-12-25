package com.nuvio.app.features.player

import android.app.Application
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The full player (inside BoxWithConstraints, in a route that animates out) and the floating one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SharedPlayerSurfaceTest {
    @get:Rule
    val compose = createComposeRule()

    private var opened = 0
    private var released = 0
    private var video: View? = null
    private val full = Any()
    private val mini = Any()
    private var fullOnScreen by mutableStateOf(true)
    private var miniOnScreen by mutableStateOf(false)
    private var handBack = false

    private val surface = SharedPlayerSurface(owner = full) { view ->
        remember { opened++ }
        DisposableEffect(view.lifecycleOwner) { onDispose { released++ } }
        AndroidView(factory = { View(it).also { created -> video = created } }, modifier = view.modifier)
    }

    private fun setApp() = compose.setContent {
        val lifecycleOwner = appLifecycleOwner()
        fun view(modifier: Modifier) = PlayerSurfaceView(source, lifecycleOwner, modifier, true, PlayerResizeMode.Fit, { _, _ -> }, {}, {}, {})
        Box(Modifier.fillMaxSize()) {
            AnimatedContent(fullOnScreen) { shown ->
                if (shown) BoxWithConstraints(Modifier.fillMaxSize()) {
                    LaunchedEffect(Unit) {
                        if (handBack) {
                            surface.owner = full
                            miniOnScreen = false
                        }
                    }
                    surface.Content(full, view(Modifier.fillMaxSize()))
                }
            }
            if (miniOnScreen) Box(Modifier.size(160.dp, 90.dp)) { surface.Content(mini, view(Modifier.fillMaxSize())) }
        }
    }

    @Test
    fun `the engine moves to the floating player and back without closing`() {
        setApp()
        compose.waitForIdle()
        val first = video
        assertEquals(1, opened)

        compose.runOnIdle {
            miniOnScreen = true
            surface.owner = mini
            fullOnScreen = false
        }
        compose.waitForIdle()
        assertEquals(1 to 0, opened to released)
        assertSame(first, video)
        assertTrue(first!!.isAttachedToWindow)

        compose.runOnIdle {
            handBack = true
            fullOnScreen = true
        }
        compose.waitForIdle()
        assertEquals(1 to 0, opened to released)
        assertSame(first, video)
        assertTrue(first.isAttachedToWindow)
        assertTrue(!miniOnScreen)
    }

    @Test
    fun `closing the floating player releases the engine`() {
        setApp()
        compose.runOnIdle {
            miniOnScreen = true
            surface.owner = mini
            fullOnScreen = false
        }
        compose.waitForIdle()
        compose.runOnIdle { miniOnScreen = false }
        compose.waitForIdle()
        assertEquals(1, released)
    }

    private val source = PlayerSurfaceSource(
        sourceUrl = "https://cdn.example.com/a.mkv", sourceAudioUrl = null, useYoutubeChunkedPlayback = false,
        sourceHeaders = emptyMap(), sourceResponseHeaders = emptyMap(), stalkerMediaPolicy = null, clearKeys = null,
        externalSubtitles = emptyList(), streamType = null, continuousLive = false, movieOrEpisode = true,
        correctIptvPixelAspect = false, initialPositionMs = null, initialProgressFraction = null,
        initialPositionRequestKey = null, playbackEngine = null, animeEnhancement = AnimeEnhancement(),
    )
}
