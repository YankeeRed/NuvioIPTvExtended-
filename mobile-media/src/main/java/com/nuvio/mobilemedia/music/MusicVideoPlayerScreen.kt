/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.music

import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.nuvio.mobilemedia.TvPicture
import com.nuvio.mobilemedia.keepsRemote
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.SystemClock
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.youtube.HttpStreamRecovery
import com.nuvio.mobilemedia.youtube.mediaHttpStatus
import com.nuvio.mobilemedia.youtube.recoverVideo
import kotlinx.coroutines.delay

/**
 * The full-screen YouTube music video for the current song. Music playback is paused before this
 * opens; the video brings its own audio. Leaving the screen releases the video player and returns
 * to Now Playing at the matching moment in the song.
 *
 * The song picked in the queue is shown as its music video; lyrics follow the video, not the album version.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun MusicVideoPlayerScreen(
    video: Song,
    startPositionMs: Long,
    minimized: Boolean = false,
    onMinimize: (videoPositionMs: Long) -> Unit = {},
    onExpand: (videoPositionMs: Long) -> Unit = {},
    onClose: (videoPositionMs: Long) -> Unit,
    onSkip: (direction: Int) -> Unit = {},
    onSelectQueue: (index: Int) -> Unit = {},
    onEnded: () -> Unit = {},
    pipGestureModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val resolver = viewModel<com.nuvio.mobilemedia.youtube.YouTubeViewModel> {
        com.nuvio.mobilemedia.youtube.YouTubeViewModel(context.applicationContext, loadHome = false)
    }
    val musicState by MusicPlayer.state.collectAsState()
    val lyricsViewModel: MusicLyricsViewModel = viewModel { MusicLyricsViewModel() }
    val lyricsState by lyricsViewModel.state.collectAsState()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val playbackScope = androidx.compose.runtime.rememberCoroutineScope()
    val recovery = remember(video.videoId) { HttpStreamRecovery("Music video") }
    DisposableEffect(recovery) { onDispose { recovery.cancel() } }
    val videoErrorLabel = stringResource(R.string.touch_music_ui_this_music_video_couldn_t_be_played)
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(startPositionMs.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var ended by remember(video.videoId) { mutableStateOf(false) }
    var advanceHandled by remember(video.videoId) { mutableStateOf(false) }
    var listenedMs by remember(video.videoId) { mutableLongStateOf(0L) }
    var lastListenTickMs by remember(video.videoId) { mutableLongStateOf(0L) }
    var listenRecorded by remember(video.videoId) { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val shifts by MusicSettings.lyricsShift.collectAsState()
    val liked by MusicLibrary.liked.collectAsState()
    val accountLikes by MusicAccountRepository.likedSongs.collectAsState()
    val ownLists by MusicLibrary.playlists.collectAsState()
    /** The queue holds songs; the one shown is the video of it. */
    var shown by remember(video.videoId) { mutableStateOf(video) }
    /** The place in the song the queue holds, for going back to it. */
    fun songPosition(): Long = com.music.bitchord.data.YtMusicRepository.versionTimeMap(shown.videoId, video.videoId)?.map(positionMs) ?: positionMs

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { player?.pause() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(Unit) {
        val keepOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = keepOn
            player?.release()
            player = null
        }
    }

    LaunchedEffect(video.videoId) {
        // A new queue item replaces the video player; release the old one before starting.
        player?.release()
        player = null
        ended = false
        durationMs = 0L
        positionMs = startPositionMs
        isPlaying = false
        loading = true
        error = null
        val picked = if (video.isMusicVideo() || video.isEpisode) video else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.music.bitchord.data.YtMusicRepository.resolveVideo(video) }.getOrNull()
        } ?: video
        shown = picked
        val stream = resolver.previewVideo(com.nuvio.mobilemedia.videoCard(
            picked.videoId, picked.title, picked.artist, picked.thumbnailUrl
        ))
        if (stream == null) {
            error = context.getString(R.string.touch_music_ui_this_music_video_couldn_t_be_loaded)
            loading = false
            return@LaunchedEffect
        }
        val selector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(1920, 1080)
                    .setMaxVideoBitrate(8_000_000)
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            )
        }
        val httpFactory = com.nuvio.mobilemedia.youtube.videoDataSource(stream.headers, com.nuvio.mobilemedia.MediaData.MUSIC)
        val exo = ExoPlayer.Builder(context)
            .setTrackSelector(selector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
                if (video.isEpisode) setPlaybackSpeed(MusicSettings.episodeSpeed.value)
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        ended = state == Player.STATE_ENDED
                        if (state == Player.STATE_READY) {
                            durationMs = duration.coerceAtLeast(0L)
                            loading = false
                        }
                    }

                    override fun onPlayerError(e: PlaybackException) {
                        val target = this@apply
                        val failed = {
                            error = e.mediaHttpStatus()?.let { "$videoErrorLabel (HTTP $it)" } ?: videoErrorLabel
                            loading = false
                        }
                        loading = recovery.recoverVideo(
                            playbackScope, e, target, stream, resolver,
                            current = { player === target }, onPrepared = {}, failed = failed
                        )
                        if (!loading) failed()
                    }
                })
            }
        player = exo
        exo.setMediaItem(MediaItem.fromUri(stream.url))
        exo.prepare()
        if (startPositionMs > 0L) exo.seekTo(startPositionMs)
        exo.playWhenReady = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    }

    LaunchedEffect(player) {
        var notedAt = 0L
        while (true) {
            val now = SystemClock.elapsedRealtime()
            player?.let {
                positionMs = it.currentPosition.coerceAtLeast(0L)
                durationMs = it.duration.coerceAtLeast(0L)
                isPlaying = it.isPlaying
                if (it.isPlaying) {
                    if (lastListenTickMs > 0L) {
                        listenedMs += (now - lastListenTickMs).coerceIn(0L, 2_000L)
                    }
                    lastListenTickMs = now
                    val duration = it.duration.takeIf { value -> value > 0L } ?: video.durationMillis()
                    val threshold = if (duration > 0L) minOf(30_000L, duration / 2) else 30_000L
                    if (video.isEpisode && shown.videoId == video.videoId && now - notedAt >= 5_000L) {
                        notedAt = now
                        MusicEpisodes.note(video, positionMs, duration)
                    }
                    if (listenRecorded) MusicPlays.heard(listenedMs)
                    if (!video.isEpisode && !listenRecorded && listenedMs >= threshold) {
                        listenRecorded = true
                        MusicListeningStore.record(video)
                        MusicPlays.start(video, listenedMs)
                        MusicPlayer.markListened(video.videoId)
                    }
                } else {
                    lastListenTickMs = 0L
                }
            }
            delay(250L)
        }
    }

    // A music video that reaches its end follows the queue, like audio playback does.
    // Repeat one replays the same video; everything else asks MusicScreen for the next item.
    LaunchedEffect(ended) {
        if (!ended) {
            advanceHandled = false
            return@LaunchedEffect
        }
        if (advanceHandled) return@LaunchedEffect
        advanceHandled = true
        MusicEpisodes.finished(video, durationMs)
        val musicState = MusicPlayer.state.value
        val singleRepeatAll = musicState.repeatMode == RepeatMode.ALL && musicState.queue.size <= 1
        if (musicState.repeatMode == RepeatMode.ONE || singleRepeatAll) {
            player?.seekTo(0L)
            player?.play()
        } else {
            onEnded()
        }
    }

    fun toggle() {
        player?.let {
            when {
                it.playbackState == Player.STATE_ENDED -> { it.seekTo(0L); it.play() }
                it.isPlaying -> it.pause()
                else -> it.play()
            }
        }
    }
    fun seek(ms: Long) {
        val end = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        positionMs = ms.coerceIn(0L, end)
        player?.seekTo(positionMs)
    }

    if (minimized) {
        if (com.nuvio.mobilemedia.MobileMedia.onTv) BackHandler { onClose(songPosition()) }
        MiniVideoPlayerSurface(
            modifier = modifier,
            player = player,
            title = video.title,
            artist = video.artist,
            loading = loading,
            error = error,
            isPlaying = isPlaying,
            onTogglePlay = ::toggle,
            onExpand = { onExpand(positionMs) },
            onClose = { onClose(songPosition()) },
            pipGestureModifier = pipGestureModifier,
        )
        return
    }

    // Its own window, like Now Playing: the app's menu bar and headings stay behind it.
    Dialog(onDismissRequest = { onClose(songPosition()) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val asSong = musicState.song?.takeIf { !it.isMusicVideo() && (it.videoId == video.videoId || musicState.videoSong?.videoId == shown.videoId) }
        val disliked by MusicLibrary.disliked.collectAsState()
        val isDisliked = remember(disliked, shown, asSong) { (asSong ?: shown) in Dislikes(disliked) }
        MusicVideoContent(
            song = shown, playing = isPlaying, waiting = loading, positionMs = positionMs, durationMs = durationMs, error = error,
            state = musicState, liked = !isDisliked && remember(liked, accountLikes, ownLists, shown, asSong) { (asSong ?: shown) in Likes(liked, accountLikes, spotifyLikes(ownLists)) },
            disliked = isDisliked,
            lyrics = lyricsState, lyricsShiftMs = shifts[shown.videoId] ?: 0L,
            actions = MusicVideoActions(
                close = { onClose(songPosition()) }, minimize = { onMinimize(positionMs) }, toggle = ::toggle, seek = ::seek, skip = onSkip,
                shuffle = { MusicPlayer.setShuffle(!musicState.shuffle) }, repeat = MusicPlayer::cycleRepeat,
                like = { toggleLike(asSong ?: shown, scope) },
                dislike = { if (toggleDislike(asSong ?: shown, scope) && musicState.index < musicState.queue.lastIndex) onSkip(1) }, jump = onSelectQueue,
                loadLyrics = { lyricsViewModel.load(shown, asSong) },
                shiftLyrics = { MusicSettings.setLyricsShift(shown.videoId, it) },
            ),
            picture = { place ->
                player?.let { exo ->
                    AndroidView(factory = { ctx -> musicVideoPlayerView(ctx, exo).apply { keepScreenOn = true } }, update = { it.player = exo }, modifier = place)
                }
            },
        )
    }
}

/** What the video page's buttons do, so it can be drawn without a player. */
internal class MusicVideoActions(
    val close: () -> Unit = {}, val minimize: () -> Unit = {}, val toggle: () -> Unit = {}, val seek: (Long) -> Unit = {}, val skip: (Int) -> Unit = {},
    val shuffle: () -> Unit = {}, val repeat: () -> Unit = {}, val like: () -> Unit = {}, val dislike: () -> Unit = {}, val jump: (Int) -> Unit = {},
    val loadLyrics: () -> Unit = {}, val shiftLyrics: (Long) -> Unit = {},
)

private enum class VideoPanel(val labelRes: Int) { QUEUE(R.string.mplay_next_up), LYRICS(R.string.touch_music_ui_lyrics) }

/** Upright: the video on top, its buttons and the queue or the words below. Sideways: the video fills the screen. */
@Composable
internal fun MusicVideoContent(
    song: Song, playing: Boolean, waiting: Boolean, positionMs: Long, durationMs: Long, error: String?, state: MusicPlayerStore.State, liked: Boolean,
    lyrics: MusicLyricsViewModel.State, lyricsShiftMs: Long, actions: MusicVideoActions, modifier: Modifier = Modifier, disliked: Boolean = false,
    picture: @Composable (Modifier) -> Unit,
) {
    var panel by remember { mutableStateOf(VideoPanel.QUEUE) }
    var overlay by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val place by androidx.compose.runtime.rememberUpdatedState(positionMs)
    val act by androidx.compose.runtime.rememberUpdatedState(actions)
    val turn = remember(context) { ScreenTurn(context) }
    DisposableEffect(turn) { onDispose { turn.release() } }
    LaunchedEffect(panel, song.videoId) { if (panel == VideoPanel.LYRICS && !song.isEpisode) actions.loadLyrics() }
    LaunchedEffect(hint) { if (hint != 0) { delay(600L); hint = 0 } }
    fun open(which: VideoPanel) { panel = which; overlay = true }

    BoxWithConstraints(modifier.fillMaxSize().playerBackdrop(rememberCoverColor(song.thumbnailUrl))) {
        val sideways = maxWidth > maxHeight
        HideSystemBars(sideways)
        BackHandler(sideways && !overlay && turn.asked) { turn.upright() }
        BackHandler(sideways && overlay) { overlay = false }
        LaunchedEffect(sideways) { if (!sideways) overlay = false; controls = true }
        LaunchedEffect(controls, touched, playing, waiting, overlay, sideways) {
            if (sideways && controls && playing && !waiting && !overlay) { delay(3_500L); controls = false }
        }
        val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 60.dp
        val pictureHeight = minOf(maxWidth * 9f / 16f, maxHeight * 0.45f)

        // One place for the picture whichever way the phone is held, so turning it doesn't restart the surface.
        Box((if (sideways) Modifier.fillMaxSize() else Modifier.padding(top = top).fillMaxWidth().height(pictureHeight)).background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controls = !controls; touched++ },
                    onDoubleTap = {
                        val step = if (it.x < size.width / 2) -10_000L else 10_000L
                        hint = if (step < 0L) -1 else 1
                        touched++
                        act.seek(place + step)
                    },
                )
            }, contentAlignment = Alignment.Center) {
            picture(Modifier.fillMaxSize())
            if (hint != 0) Icon(if (hint < 0) Icons.Default.Replay10 else Icons.Default.Forward10, null,
                Modifier.align(if (hint < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 40.dp).size(54.dp), tint = Color.White)
            if (!sideways) {
                if (waiting) CircularProgressIndicator(Modifier.size(42.dp), color = Color.White, strokeWidth = 3.dp)
                if (error != null) VideoProblem(error, actions)
                PlayerRoundButton(Icons.Default.Fullscreen, stringResource(R.string.mplay_full_screen), Modifier.align(Alignment.BottomEnd).padding(6.dp), size = 44.dp,
                    filled = true) { turn.sideways() }
            }
        }

        if (sideways) {
            if (!controls && !overlay && error == null) TvPicture(takes = true, onSkip = { hint = if (it) 1 else -1; act.seek(place + if (it) 10_000L else -10_000L) }) { controls = true; touched++ }
            AnimatedVisibility(controls && !overlay || error != null, modifier = Modifier.onPreviewKeyEvent { touched++; false }, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.35f to Color.Black.copy(alpha = 0.28f),
                    0.6f to Color.Black.copy(alpha = 0.34f), 1f to Color.Black.copy(alpha = 0.82f))).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayerRoundButton(Icons.Default.KeyboardArrowDown, stringResource(R.string.touch_music_ui_back_to_song), iconSize = 30.dp, onClick = actions.close)
                        Column(Modifier.weight(1f)) {
                            Text(song.title, color = Color.White, fontFamily = MusicDisplay, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tidyArtist(song.artist), color = PlayerDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SongVideoSwitch(true, actions.close, {}, episode = song.isEpisode)
                        PlayerRoundButton(Icons.Default.PictureInPictureAlt, stringResource(R.string.mplay_floating), onClick = { turn.release(); actions.minimize() })
                    }
                    if (error != null) Box(Modifier.align(Alignment.Center)) { VideoProblem(error, actions) }
                    else Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                        VideoTransport(playing, waiting, positionMs, actions, 68.dp) { touched++ }
                    }
                    Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                        PlayerSeekBar(positionMs, durationMs, { touched++; actions.seek(it) }, barHeight = 32.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!song.isEpisode) ModeButtons(state, liked, disliked, actions)
                            Spacer(Modifier.weight(1f))
                            if (!song.isEpisode) PlayerRoundButton(Icons.Default.Lyrics, stringResource(R.string.touch_music_ui_lyrics)) { open(VideoPanel.LYRICS) }
                            PlayerRoundButton(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.mplay_next_up)) { open(VideoPanel.QUEUE) }
                            PlayerRoundButton(Icons.Default.FullscreenExit, stringResource(R.string.mplay_leave_full_screen)) { turn.upright() }
                        }
                    }
                }
            }
            if (overlay) Column(Modifier.fillMaxSize().background(PlayerInk.copy(alpha = 0.9f)).clickable(remember { MutableInteractionSource() }, null) {}.keepsRemote()
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(panel.labelRes), Modifier.weight(1f), color = Color.White, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    PlayerRoundButton(Icons.Default.Close, stringResource(R.string.touch_action_close), filled = true) { overlay = false }
                }
                VideoPanelBody(panel, state, lyrics, positionMs, playing, lyricsShiftMs, actions, Modifier.weight(1f).fillMaxWidth()) { overlay = false }
            }
        } else {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                PlayerRoundButton(Icons.Default.KeyboardArrowDown, stringResource(R.string.touch_music_ui_back_to_song), iconSize = 30.dp, onClick = actions.close)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SongVideoSwitch(true, actions.close, {}, episode = song.isEpisode) }
                PlayerRoundButton(Icons.Default.PictureInPictureAlt, stringResource(R.string.mplay_floating), onClick = actions.minimize)
            }
            Column(Modifier.fillMaxSize().padding(top = top + pictureHeight).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, color = Color.White, fontFamily = MusicDisplay, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Text(tidyArtist(song.artist), Modifier.padding(top = 2.dp), color = PlayerDim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!song.isEpisode) { DislikeButton(disliked, actions.dislike); LikeButton(liked, actions.like) }
                }
                PlayerSeekBar(positionMs, durationMs, actions.seek, Modifier.padding(top = 4.dp), barHeight = 36.dp)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    VideoTransport(playing, waiting, positionMs, actions, 64.dp) {}
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoPanel.entries.filter { it == VideoPanel.QUEUE || !song.isEpisode }.forEach { which ->
                        Text(stringResource(which.labelRes), Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (panel == which) 0.92f else 0.12f))
                            .clickable { panel = which }.padding(horizontal = 16.dp, vertical = 9.dp), color = if (panel == which) PlayerInk else Color.White,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    if (!song.isEpisode) ModeButtons(state, null, false, actions)
                }
                VideoPanelBody(panel, state, lyrics, positionMs, playing, lyricsShiftMs, actions, Modifier.weight(1f).fillMaxWidth()) {}
            }
        }
    }
}

@Composable
private fun VideoTransport(playing: Boolean, waiting: Boolean, positionMs: Long, actions: MusicVideoActions, playSize: Dp, touched: () -> Unit) {
    PlayerRoundButton(Icons.Default.SkipPrevious, stringResource(R.string.touch_music_ui_previous_track), size = 52.dp, iconSize = 34.dp) { actions.skip(-1) }
    PlayerRoundButton(Icons.Default.Replay10, stringResource(R.string.touch_music_ui_back_10_seconds), size = 52.dp, iconSize = 30.dp) { touched(); actions.seek(positionMs - 10_000L) }
    PlayPauseButton(playing, waiting, playSize) { touched(); actions.toggle() }
    PlayerRoundButton(Icons.Default.Forward10, stringResource(R.string.touch_music_ui_forward_10_seconds), size = 52.dp, iconSize = 30.dp) { touched(); actions.seek(positionMs + 10_000L) }
    PlayerRoundButton(Icons.Default.SkipNext, stringResource(R.string.touch_music_ui_next_track), size = 52.dp, iconSize = 34.dp) { actions.skip(1) }
}

@Composable
private fun LikeButton(liked: Boolean, onClick: () -> Unit) = PlayerRoundButton(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
    stringResource(if (liked) R.string.touch_youtube_ui_liked else R.string.touch_music_ui_like), iconSize = 28.dp, tint = if (liked) LikedRed else Color.White, onClick = onClick)

@Composable
private fun ModeButtons(state: MusicPlayerStore.State, liked: Boolean?, disliked: Boolean, actions: MusicVideoActions) {
    if (liked != null) { DislikeButton(disliked, actions.dislike); LikeButton(liked, actions.like) }
    PlayerRoundButton(Icons.Default.Shuffle, stringResource(if (state.shuffle) R.string.touch_music_ui_shuffle_on else R.string.touch_music_ui_shuffle), on = state.shuffle,
        tint = if (state.shuffle) Color.White else PlayerDim, onClick = actions.shuffle)
    val repeats = state.repeatMode != RepeatMode.OFF
    PlayerRoundButton(if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, stringResource(when (state.repeatMode) {
        RepeatMode.OFF -> R.string.touch_music_ui_repeat
        RepeatMode.ALL -> R.string.touch_music_ui_repeat_all
        RepeatMode.ONE -> R.string.touch_music_ui_repeat_one
    }), on = repeats, tint = if (repeats) Color.White else PlayerDim, onClick = actions.repeat)
}

@Composable
private fun VideoPanelBody(
    panel: VideoPanel, state: MusicPlayerStore.State, lyrics: MusicLyricsViewModel.State, positionMs: Long, playing: Boolean, shiftMs: Long,
    actions: MusicVideoActions, modifier: Modifier, picked: () -> Unit,
) {
    if (panel == VideoPanel.LYRICS) {
        LyricsPanel(lyrics, positionMs, playing, shiftMs, actions.shiftLyrics, actions.seek, actions.loadLyrics, modifier)
        return
    }
    // From the one playing on, with what was before it above.
    val list = androidx.compose.foundation.lazy.rememberLazyListState(state.index.coerceAtLeast(0))
    LaunchedEffect(state.index) { if (state.index in state.queue.indices) list.animateScrollToItem(state.index) }
    LazyColumn(modifier, list, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(state.queue, key = { index, song -> "${song.videoId}#$index" }) { index, song ->
            PlayerQueueRow(song, index == state.index) { if (index != state.index) { actions.jump(index); picked() } }
        }
    }
}

@Composable
private fun VideoProblem(message: String, actions: MusicVideoActions) {
    Column(Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = Color.White, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        androidx.compose.material3.TextButton(actions.close) { Text(stringResource(R.string.touch_music_ui_back_to_song), color = Color.White, fontWeight = FontWeight.Bold) }
    }
}

/** Turns the screen for the full-screen button, and gives the app its own way back afterwards. */
private class ScreenTurn(context: Context) {
    private val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
    private var before: Int? = null
    var asked by mutableStateOf(false)
        private set

    private fun ask(orientation: Int) {
        val owner = activity ?: return
        if (before == null) before = owner.requestedOrientation
        owner.requestedOrientation = orientation
    }

    fun sideways() { ask(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE); asked = activity != null }

    /** Upright also when the phone itself is still held sideways; closing the video lets it turn freely again. */
    fun upright() { ask(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT); asked = false }

    fun release() {
        before?.let { activity?.requestedOrientation = it }
        before = null
        asked = false
    }
}

@Composable
private fun HideSystemBars(hide: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, hide) {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val controller = if (hide) window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) } else null
        controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun musicVideoPlayerView(context: Context, player: ExoPlayer): PlayerView =
    (LayoutInflater.from(context).inflate(R.layout.view_music_video_player, null) as PlayerView).apply {
        setShutterBackgroundColor(AndroidColor.TRANSPARENT)
        this.player = player
    }

@Composable
private fun MiniVideoPlayerSurface(
    modifier: Modifier,
    player: ExoPlayer?,
    title: String,
    artist: String,
    loading: Boolean,
    error: String?,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    pipGestureModifier: Modifier = Modifier,
) {
    Box(modifier.background(Color.Black)) {
        player?.let { exo ->
            AndroidView(
                factory = { ctx -> musicVideoPlayerView(ctx, exo) },
                update = { it.player = exo },
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(Modifier.matchParentSize().then(pipGestureModifier))
        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.76f), Color.Transparent)))
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (loading) {
            CircularProgressIndicator(
                color = MusicPalette.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(22.dp)
            )
        }
        error?.let {
            Text(
                text = stringResource(R.string.touch_music_ui_this_music_video_couldn_t_be_played),
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                .padding(bottom = 8.dp, top = 5.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniVideoButton(
                icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                label = if (isPlaying) stringResource(R.string.touch_compose_action_pause)
                else stringResource(R.string.touch_action_play),
                onClick = onTogglePlay
            )
            Spacer(Modifier.width(6.dp))
            MiniVideoButton(
                icon = Icons.Default.Fullscreen,
                label = stringResource(R.string.touch_action_expand),
                onClick = onExpand
            )
            Spacer(Modifier.width(6.dp))
            MiniVideoButton(
                icon = Icons.Default.Close,
                label = stringResource(R.string.touch_music_ui_close),
                onClick = onClose
            )
        }
        Text(
            text = "◢",
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
        )
    }
}

@Composable
private fun MiniVideoButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.4f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
