package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.livetv.stalker.StalkerMediaPolicy
import com.nuvio.app.features.streams.StreamSubtitle

/**
 * The app window's lifecycle. A screen's own lifecycle stops when the screen closes, which would
 * pause a video that carries on in the floating player.
 */
internal val LocalAppLifecycleOwner = staticCompositionLocalOf<LifecycleOwner?> { null }

/** What a player engine was opened with. The engine starts over when this changes. */
internal data class PlayerSurfaceSource(
    val sourceUrl: String,
    val sourceAudioUrl: String?,
    val useYoutubeChunkedPlayback: Boolean,
    val sourceHeaders: Map<String, String>,
    val sourceResponseHeaders: Map<String, String>,
    val stalkerMediaPolicy: StalkerMediaPolicy?,
    val clearKeys: String?,
    val externalSubtitles: List<StreamSubtitle>,
    val streamType: String?,
    val continuousLive: Boolean,
    val movieOrEpisode: Boolean,
    val correctIptvPixelAspect: Boolean,
    val initialPositionMs: Long?,
    val initialProgressFraction: Float?,
    val initialPositionRequestKey: String?,
    val playbackEngine: AndroidPlaybackEngine?,
    val animeEnhancement: AnimeEnhancement,
)

/** How the player showing the video now presents it, and who hears from the engine. */
internal class PlayerSurfaceView(
    val source: PlayerSurfaceSource,
    val lifecycleOwner: LifecycleOwner,
    val modifier: Modifier,
    val playWhenReady: Boolean,
    val resizeMode: PlayerResizeMode,
    val onInitialPositionHandled: (key: String, handled: Boolean) -> Unit,
    val onControllerReady: (PlayerEngineController) -> Unit,
    val onSnapshot: (PlayerPlaybackSnapshot) -> Unit,
    val onError: (String?) -> Unit,
)

/**
 * One running player engine that can change places. The full player and the floating player both
 * call [Content], and only the current [owner] shows it. Changing the owner moves the engine and
 * its video view to the other one, so the stream is neither closed nor buffered again.
 *
 * The new owner has to be on screen when [owner] changes: an engine nobody shows is released.
 */
internal class SharedPlayerSurface(
    owner: Any,
    render: @Composable (PlayerSurfaceView) -> Unit = { DefaultPlayerSurface(it) },
) {
    var owner: Any? by mutableStateOf(owner)

    /** What the engine was last opened with, for the next owner to pass on unchanged. */
    var source: PlayerSurfaceSource? = null
        private set
    var controller: PlayerEngineController? = null

    private val content = movableContentOf<PlayerSurfaceView> { view -> render(view) }

    @Composable
    fun Content(caller: Any, view: PlayerSurfaceView) {
        if (owner !== caller) return
        source = view.source
        content(view)
    }
}

@Composable
internal fun appLifecycleOwner(): LifecycleOwner = LocalAppLifecycleOwner.current ?: LocalLifecycleOwner.current

@Composable
private fun DefaultPlayerSurface(view: PlayerSurfaceView) {
    val source = view.source
    CompositionLocalProvider(
        LocalLifecycleOwner provides view.lifecycleOwner,
        LocalAnimeEnhancement provides source.animeEnhancement,
        LocalPlayerCasting provides true,
    ) {
        PlatformPlayerSurface(
            sourceUrl = source.sourceUrl,
            sourceAudioUrl = source.sourceAudioUrl,
            useYoutubeChunkedPlayback = source.useYoutubeChunkedPlayback,
            sourceHeaders = source.sourceHeaders,
            stalkerMediaPolicy = source.stalkerMediaPolicy,
            sourceResponseHeaders = source.sourceResponseHeaders,
            clearKeys = source.clearKeys,
            externalSubtitles = source.externalSubtitles,
            streamType = source.streamType,
            continuousLive = source.continuousLive,
            movieOrEpisode = source.movieOrEpisode,
            correctIptvPixelAspect = source.correctIptvPixelAspect,
            modifier = view.modifier,
            playWhenReady = view.playWhenReady,
            initialPositionMs = source.initialPositionMs,
            initialProgressFraction = source.initialProgressFraction,
            initialPositionRequestKey = source.initialPositionRequestKey,
            resizeMode = view.resizeMode,
            playbackEngine = source.playbackEngine,
            onInitialPositionHandled = view.onInitialPositionHandled,
            onControllerReady = view.onControllerReady,
            onSnapshot = view.onSnapshot,
            onError = view.onError,
        )
    }
}
