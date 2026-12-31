package com.nuvio.mobilemedia

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.nuvio.mobilemedia.youtube.YouTubeSettings

/** What a Free-Tube video does when the app is left. */
enum class WhenLeaving { WINDOW, SOUND, PAUSE }

/** The phone's small window over other apps. The app opens it, since its shows use the same one. */
interface VideoWindow {
    /** The video on now. [allowed]: leaving the app shrinks it to the window, while it plays. */
    fun show(activity: Activity, allowed: Boolean, playing: Boolean, width: Int, height: Int, pause: () -> Unit, toggle: () -> Unit)
    fun clear(activity: Activity)
}

/** What the lock screen, the notification and headphones control. */
@UnstableApi
internal class VideoSessionPlayer(
    private val video: Player,
    private val next: (() -> Unit)?,
    private val previous: (() -> Unit)?,
) : ForwardingSimpleBasePlayer(video) {
    override fun getState(): SimpleBasePlayer.State {
        val state = super.getState()
        val commands = state.availableCommands.buildUpon()
        if (next != null) commands.addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        if (previous != null) commands.addAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        return state.buildUpon().setAvailableCommands(commands.build()).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val go = when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> next
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> previous
            else -> null
        } ?: return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
        go()
        return Futures.immediateVoidFuture()
    }

    /** Play also starts a video that ended or failed. */
    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) Util.handlePlayButtonAction(video) else video.pause()
        return Futures.immediateVoidFuture()
    }
}

/** The video open now, for its notification. */
@UnstableApi
internal class OutsideVideo(context: Context, val player: ExoPlayer, val next: (() -> Unit)?, val previous: (() -> Unit)?) {
    val session: MediaSession = MediaSession.Builder(context, VideoSessionPlayer(player, next, previous))
        .setId("free-tube-" + System.identityHashCode(player))
        .apply { openAppIntent(context)?.let(::setSessionActivity) }
        .build()

    val playing: Boolean get() = player.playWhenReady &&
        (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY)

    companion object {
        var current: OutsideVideo? = null
    }
}

/**
 * Keeps a video going when the app is left, the way picked in Free-Tube's settings: in the phone's small window or as
 * sound only with a notification. [loops]: a Short, which would go round forever unseen, so it stops with the screen
 * off. [left] is called each time the app is left. True while the app is in the small window, where only the picture
 * should show.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun videoOutsideApp(
    player: ExoPlayer,
    profile: Int? = null,
    loops: Boolean = false,
    left: () -> Unit = {},
    next: (() -> Unit)? = null,
    previous: (() -> Unit)? = null,
): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = remember(context) { context.findActivity() }
    val inWindow = rememberInWindow(activity)
    val onLeft by rememberUpdatedState(left)
    DisposableEffect(player, activity) {
        val app = context.applicationContext
        val video = OutsideVideo(app, player, next, previous)
        OutsideVideo.current = video
        fun picked() = YouTubeSettings.whenLeaving(app, profile)
        fun tell() {
            val size = player.videoSize
            if (activity != null) MobileMedia.videoWindow?.show(
                activity, picked() == WhenLeaving.WINDOW, video.playing, size.width, size.height,
                pause = player::pause, toggle = { Util.handlePlayPauseButtonAction(player) },
            )
            VideoPlaybackService.refresh()
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_VIDEO_SIZE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED)) tell()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    onLeft()
                    if (picked() == WhenLeaving.PAUSE) player.pause()
                    // Now, while the app may still start it.
                    else if (video.playing) VideoPlaybackService.start(app)
                }
                Lifecycle.Event.ON_STOP -> {
                    if (loops) player.pause()
                    // Nobody sees the picture, so it isn't fetched either.
                    player.showPicture(false)
                }
                Lifecycle.Event.ON_START -> player.showPicture(true)
                Lifecycle.Event.ON_RESUME -> { VideoPlaybackService.stop(app); tell() }
                else -> Unit
            }
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        tell()
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            video.session.release()
            if (OutsideVideo.current === video) OutsideVideo.current = null
            if (activity != null) MobileMedia.videoWindow?.clear(activity)
            // The next video may take over right away; without one the notification goes.
            Handler(Looper.getMainLooper()).post { if (OutsideVideo.current == null) VideoPlaybackService.stop(app) }
        }
    }
    return inWindow
}

private fun Player.showPicture(on: Boolean) {
    if ((C.TRACK_TYPE_VIDEO in trackSelectionParameters.disabledTrackTypes) != on) return
    trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
}

@Composable
private fun rememberInWindow(activity: Activity?): Boolean {
    val screen = activity as? ComponentActivity ?: return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    var on by remember(screen) { mutableStateOf(screen.isInPictureInPictureMode) }
    DisposableEffect(screen) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { on = it.isInPictureInPictureMode }
        screen.addOnPictureInPictureModeChangedListener(listener)
        onDispose { screen.removeOnPictureInPictureModeChangedListener(listener) }
    }
    return on
}

/** Only the picture, over everything the app shows. For the small window. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoWindowPicture(player: ExoPlayer) {
    // A Short waits for its picture before it loads.
    LaunchedEffect(player) { if (player.playbackState == Player.STATE_IDLE && player.playerError == null) player.prepare() }
    Dialog({}, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        FullScreenWindow()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx).inflate(R.layout.view_music_video_player, null) as PlayerView).apply { this.player = player }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { it.player = null },
            )
        }
    }
}
