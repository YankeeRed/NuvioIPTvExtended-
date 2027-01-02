/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.music

import com.nuvio.mobilemedia.keepsRemote
import com.nuvio.mobilemedia.behind
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.AntonFont
import com.nuvio.mobilemedia.HiFiBlue
import com.nuvio.mobilemedia.LcdSongLine
import com.nuvio.mobilemedia.LcdText
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.ampPanel
import com.nuvio.mobilemedia.bleed
import com.nuvio.mobilemedia.hifi
import com.nuvio.mobilemedia.lcdLine
import kotlin.math.abs

internal enum class NowPlayingPanel(val labelRes: Int) {
    LYRICS(R.string.touch_music_ui_lyrics),
    QUEUE(R.string.touch_settings_playback_page_up_next),
    INFO(R.string.mplay_details),
}

/** The download of the song on screen. [progress] while it runs. */
internal data class SongDownloadState(val progress: Float? = null, val done: Boolean = false, val failed: Boolean = false)

/** What the buttons of Now Playing do, apart from the player itself, so the page can be drawn without one. */
internal class NowPlayingActions(
    val close: () -> Unit = {}, val toggle: () -> Unit = {}, val next: () -> Unit = {}, val previous: () -> Unit = {},
    val seek: (Long) -> Unit = {}, val shuffle: () -> Unit = {}, val repeat: () -> Unit = {}, val like: () -> Unit = {}, val dislike: () -> Unit = {},
    val jump: (Int) -> Unit = {}, val manageQueue: () -> Unit = {}, val radio: () -> Unit = {}, val save: () -> Unit = {},
    val download: () -> Unit = {}, val video: () -> Unit = {}, val artist: () -> Unit = {}, val album: () -> Unit = {},
    val share: () -> Unit = {}, val sound: () -> Unit = {}, val versions: () -> Unit = {}, val settings: () -> Unit = {},
    val shiftLyrics: (Long) -> Unit = {}, val retryLyrics: () -> Unit = {}, val speed: (Float) -> Unit = {},
)

@Composable
internal fun MusicNowPlayingScreen(
    onManageQueue: () -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMusicVideo: (Song, Long) -> Unit,
    onOpenAlbum: (browseId: String?, title: String, artist: String, thumbnailUrl: String?) -> Unit,
    onOpenArtist: (browseId: String?, name: String, thumbnailUrl: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by MusicPlayer.state.collectAsState()
    val liked by MusicLibrary.liked.collectAsState()
    val disliked by MusicLibrary.disliked.collectAsState()
    val accountLikes by MusicAccountRepository.likedSongs.collectAsState()
    val playlists by MusicLibrary.playlists.collectAsState()
    val downloads by MusicDownloads.state.collectAsState()
    val shifts by MusicSettings.lyricsShift.collectAsState()
    val musicSpeed by MusicSettings.playbackSpeed.collectAsState()
    val episodeSpeed by MusicSettings.episodeSpeed.collectAsState()
    val lyricsViewModel: MusicLyricsViewModel = viewModel { MusicLyricsViewModel() }
    val lyrics by lyricsViewModel.state.collectAsState()
    val song = state.song
    val speed = if (song?.isEpisode == true) episodeSpeed else musicSpeed
    val entry = song?.let { downloads.entry(it.videoId) }
    val download = when {
        song == null || !song.localUri.isNullOrBlank() -> null
        downloads.starting.containsKey(song.videoId) -> SongDownloadState(progress = 0f)
        else -> when (entry?.status) {
            MusicDownloadStatus.COMPLETE -> SongDownloadState(done = true)
            MusicDownloadStatus.DOWNLOADING, MusicDownloadStatus.QUEUED, MusicDownloadStatus.PAUSED -> SongDownloadState(progress = entry.progress)
            MusicDownloadStatus.FAILED -> SongDownloadState(failed = true)
            else -> SongDownloadState()
        }
    }
    var picking by remember { mutableStateOf(false) }
    var showSound by remember { mutableStateOf(false) }
    var showVersions by remember { mutableStateOf(false) }
    val shareLabel = stringResource(R.string.touch_music_ui_share)

    DisposableEffect(Unit) {
        MusicPlayer.setFastProgress(true)
        onDispose { MusicPlayer.setFastProgress(false) }
    }
    // The bar opens this page without the Music page: the account's likes are read, and set, from here too.
    LaunchedEffect(context) { MusicAccountRepository.init(context.applicationContext) }
    LaunchedEffect(song?.videoId) {
        lyricsViewModel.load(song?.takeUnless { it.isEpisode })
        MusicPlayer.prepareVideoForCurrentTrack()
    }
    BackHandler(onBack = onClose)

    val isLiked = remember(liked, accountLikes, playlists, song?.videoId, song?.title) { song != null && song in Likes(liked, accountLikes, spotifyLikes(playlists)) }
    val isDisliked = remember(disliked, song?.videoId, song?.title) { song != null && song in Dislikes(disliked) }
    NowPlayingContent(
        state = state, liked = isLiked && !isDisliked, disliked = isDisliked, download = download, lyrics = lyrics, lyricsShiftMs = song?.let { shifts[it.videoId] } ?: 0L, speed = speed,
        modifier = modifier,
        actions = NowPlayingActions(
            close = onClose, toggle = MusicPlayer::toggle, next = { MusicPlayer.next() }, previous = MusicPlayer::previous, seek = MusicPlayer::seekTo,
            shuffle = { MusicPlayer.setShuffle(!state.shuffle) }, repeat = MusicPlayer::cycleRepeat,
            like = { song?.let { toggleLike(it, scope) } }, dislike = MusicPlayer::dislike,
            jump = { MusicPlayer.jumpTo(it) }, manageQueue = onManageQueue,
            radio = { song?.let { MusicPlayer.startRadio(it) } },
            save = { picking = true },
            download = {
                song?.let {
                    when {
                        download?.done == true -> Unit
                        download?.progress != null -> MusicDownloads.cancel(it.videoId)
                        download?.failed == true && entry != null -> MusicDownloads.retry(entry)
                        else -> MusicDownloads.download(it)
                    }
                }
            },
            video = { state.videoSong?.let { MusicPlayer.pause(); onOpenMusicVideo(it, MusicPlayer.videoStartPositionMs()) } },
            artist = {
                song?.let {
                    val id = it.artistId?.ifBlank { null } ?: it.artists.firstOrNull { artist -> !artist.browseId.isNullOrBlank() }?.browseId
                    onOpenArtist(id, tidyArtist(it.artist), it.thumbnailUrl)
                }
            },
            album = { song?.let { onOpenAlbum(it.albumId?.ifBlank { null }, it.albumName?.ifBlank { null } ?: it.title, tidyArtist(it.artist), it.thumbnailUrl) } },
            share = {
                song?.let {
                    val link = it.videoId.takeIf { id -> id.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { id -> "\nhttps://music.youtube.com/watch?v=$id" }
                        ?: if (it.fromArchive()) "\nhttps://archive.org/details/${ArchiveRead.showOf(it.videoId)}" else if (it.fromJamendo()) "\nhttps://www.jamendo.com/track/${it.videoId.removePrefix(JAMENDO_ID)}" else null
                    com.nuvio.mobilemedia.sharePlainText(context, shareLabel, listOf(it.title, tidyArtist(it.artist)).filter(String::isNotBlank).joinToString(" — ") + link.orEmpty())
                }
            },
            sound = { showSound = true }, versions = { if (song != null && !song.isEpisode) showVersions = true else showSound = true }, settings = onOpenSettings,
            speed = MusicPlayer::setEpisodeSpeed,
            shiftLyrics = { ms -> song?.let { MusicSettings.setLyricsShift(it.videoId, ms) } },
            retryLyrics = { lyricsViewModel.load(song) },
        ),
    )
    if (picking) PlaylistPicker(
        playlists = playlists,
        onDismiss = { picking = false },
        onPick = { playlist -> song?.let { MusicLibrary.addToPlaylist(playlist.id, it) }; picking = false },
        onCreate = {
            val created = MusicLibrary.createPlaylist()
            song?.let { MusicLibrary.addToPlaylist(created.id, it) }
            picking = false
        },
    )
    if (showVersions) SongVersionsSheet(state, onSound = { showVersions = false; showSound = true }, onDismiss = { showVersions = false })
    if (showSound) SignalPathDialog(state = state, onCheckPath = MusicPlayer::refreshSignalPath, onDismiss = { showSound = false })
}

/** The whole page: upright with the cover on top, sideways with the cover beside the controls. */
@Composable
internal fun NowPlayingContent(
    state: MusicPlayerStore.State, liked: Boolean, download: SongDownloadState?, lyrics: MusicLyricsViewModel.State, actions: NowPlayingActions,
    modifier: Modifier = Modifier, lyricsShiftMs: Long = 0L, speed: Float = 1f, startPanel: NowPlayingPanel? = null,
    disliked: Boolean = false,
) {
    val song = state.song
    var panel by remember { mutableStateOf(startPanel) }
    BackHandler(panel != null) { panel = null }
    val color = rememberCoverColor(song?.thumbnailUrl)
    BoxWithConstraints(modifier.fillMaxSize().playerBackdrop(color)) {
        val sideways = maxWidth > maxHeight
        val tall = maxHeight >= 740.dp
        val phoneWide = maxWidth < 600.dp
        // Sideways, what opens over the player covers all of it.
        val page = Modifier.fillMaxSize().behind(sideways && panel != null).windowInsetsPadding(WindowInsets.safeDrawing)
        if (sideways) Row(page.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PlayerRoundButton(Icons.Default.KeyboardArrowDown, stringResource(R.string.touch_action_close), iconSize = 30.dp, onClick = actions.close)
            if (hifi) Turntable(state, actions, Modifier.weight(0.42f).fillMaxHeight(), cut = false)
            else Cover(state, actions, Modifier.weight(0.42f).fillMaxHeight().padding(vertical = 8.dp))
            BoxWithConstraints(Modifier.weight(0.58f).fillMaxHeight()) {
                val roomy = maxHeight >= 330.dp
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                    verticalArrangement = Arrangement.spacedBy(if (roomy) 10.dp else 2.dp, Alignment.CenterVertically)) {
                    if (state.videoSong != null) SongVideoSwitch(false, {}, actions.video, Modifier.align(Alignment.CenterHorizontally), episode = song?.isEpisode == true)
                    TitleRow(state, liked, disliked, actions, big = false, menu = { MoreMenu(state, actions) { panel = NowPlayingPanel.INFO } })
                    Seek(state, actions, 34.dp)
                    Transport(state, actions, 60.dp)
                    ActionRow(state, download, actions, speed) { panel = it }
                    Problem(state.error)
                }
            }
        } else Column(page.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayerRoundButton(Icons.Default.KeyboardArrowDown, stringResource(R.string.touch_action_close), Modifier.offset(x = (-8).dp), iconSize = 30.dp, onClick = actions.close)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (state.videoSong != null) SongVideoSwitch(false, {}, actions.video, episode = song?.isEpisode == true)
                    else state.playbackSource?.let {
                        Text(stringResource(R.string.mplay_from, it), Modifier.clip(CircleShape).clickable(onClick = actions.versions).padding(horizontal = 12.dp, vertical = 6.dp), color = PlayerDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(Modifier.offset(x = 8.dp)) { MoreMenu(state, actions) { panel = NowPlayingPanel.INFO } }
            }
            // The record runs off the left edge of a phone; a wide page shows all of it.
            if (hifi) Turntable(state, actions, Modifier.weight(1f).bleed(24.dp).fillMaxWidth().padding(vertical = 4.dp), cut = phoneWide)
            else Cover(state, actions, Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
            TitleRow(state, liked, disliked, actions, big = true)
            Problem(state.error)
            Spacer(Modifier.height(10.dp))
            Seek(state, actions, 40.dp)
            Spacer(Modifier.height(if (tall) 12.dp else 4.dp))
            Transport(state, actions, if (tall) 76.dp else 66.dp)
            Spacer(Modifier.height(if (tall) 16.dp else 6.dp))
            ActionRow(state, download, actions, speed) { panel = it }
            val next = state.upNext.firstOrNull()
            if (tall && next != null) Row(Modifier.padding(top = 10.dp).fillMaxWidth()
                .then(if (hifi) Modifier.ampPanel() else Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.09f)))
                .clickable { panel = NowPlayingPanel.QUEUE }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MusicArtwork(next.thumbnailUrl, Modifier.size(38.dp), cornerRadius = 7.dp, iconSize = 16.dp, artworkPx = 200)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.mplay_next_up), color = PlayerDim, fontSize = 12.sp)
                    Text(next.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        panel?.let { open ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null) { panel = null },
                contentAlignment = Alignment.BottomCenter) {
                Column(Modifier.fillMaxWidth().fillMaxHeight(if (sideways) 1f else 0.86f).clip(RoundedCornerShape(topStart = if (sideways) 0.dp else 26.dp, topEnd = if (sideways) 0.dp else 26.dp))
                    .playerBackdrop(color).clickable(remember { MutableInteractionSource() }, null) {}.keepsRemote()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(if (sideways) WindowInsetsSides.Horizontal + WindowInsetsSides.Vertical else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(start = 22.dp, end = 22.dp, top = if (sideways) 6.dp else 16.dp, bottom = 10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(open.labelRes), color = Color.White, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(listOfNotNull(song?.title, song?.artist?.let(::tidyArtist)).filter { it.isNotBlank() }.joinToString(" · "), color = PlayerDim, fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        PlayPauseButton(state.isPlaying, state.isBuffering, 44.dp, actions.toggle)
                        Spacer(Modifier.width(10.dp))
                        PlayerRoundButton(Icons.Default.Close, stringResource(R.string.touch_action_close), size = 44.dp, filled = true) { panel = null }
                    }
                    when (open) {
                        NowPlayingPanel.LYRICS -> LyricsPanel(lyrics, state.positionMs, state.isPlaying, lyricsShiftMs, actions.shiftLyrics, actions.seek, actions.retryLyrics,
                            Modifier.weight(1f).fillMaxWidth(), speed)
                        NowPlayingPanel.QUEUE -> QueuePanel(state, actions, Modifier.weight(1f).fillMaxWidth())
                        NowPlayingPanel.INFO -> Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { NowInfoPanel(song = song, state = state, isLiked = liked) }
                    }
                }
            }
        }
    }
}

/** The cover, as large as fits. Swipe it sideways for the next or the previous song, down to close. */
@Composable
private fun Cover(state: MusicPlayerStore.State, actions: NowPlayingActions, modifier: Modifier) {
    val url = state.song?.thumbnailUrl
    // A video's picture is wide; cut to a square only half of it would show.
    val wide = url.orEmpty().contains("ytimg.com/vi")
    var drag by remember(state.song?.videoId) { mutableStateOf(Offset.Zero) }
    val act by rememberUpdatedState(actions)
    BoxWithConstraints(modifier.pointerInput(Unit) {
        val far = 64.dp.toPx()
        detectDragGestures(
            onDragCancel = { drag = Offset.Zero },
            onDragEnd = {
                val moved = drag
                drag = Offset.Zero
                when {
                    abs(moved.x) > abs(moved.y) && moved.x < -far -> act.next()
                    abs(moved.x) > abs(moved.y) && moved.x > far -> act.previous()
                    moved.y > far * 1.4f && moved.y > abs(moved.x) -> act.close()
                }
            },
        ) { change, by -> change.consume(); drag += by }
    }, contentAlignment = Alignment.Center) {
        val ratio = if (wide) 16f / 9f else 1f
        val width: Dp = minOf(maxWidth, maxHeight * ratio, 560.dp * ratio)
        MusicArtwork(url, Modifier.width(width).height(width / ratio)
            .graphicsLayer { translationX = if (abs(drag.x) > abs(drag.y)) drag.x * 0.6f else 0f; translationY = if (drag.y > abs(drag.x)) drag.y * 0.5f else 0f }
            .shadow(18.dp, RoundedCornerShape(18.dp)),
            cornerRadius = 18.dp, iconSize = 72.dp, artworkPx = 1080, preferHighResolutionVideoThumbnail = true)
    }
}

@Composable
private fun TitleRow(state: MusicPlayerStore.State, liked: Boolean, disliked: Boolean, actions: NowPlayingActions, big: Boolean, menu: @Composable () -> Unit = {}) {
    val song = state.song
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // With the record flipping away, the names change over instead of jumping.
            if (hifi) AnimatedContent(song, contentKey = { it?.videoId }, label = "song name", transitionSpec = { fadeIn(tween(420, 380)) togetherWith fadeOut(tween(320)) }) { shown ->
                Column(Modifier.fillMaxWidth()) {
                    Text(shown?.title ?: stringResource(R.string.touch_music_ui_nothing_playing), color = Color.White, fontFamily = AntonFont, letterSpacing = 0.3.sp,
                        fontSize = if (big) 30.sp else 22.sp, lineHeight = if (big) 38.sp else 28.sp, maxLines = if (big && (shown?.title?.length ?: 0) > 28) 2 else 1, overflow = TextOverflow.Ellipsis)
                    val by = tidyArtist(shown?.artist.orEmpty())
                    if (by.isNotBlank()) Text(by, Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = shown?.isEpisode != true, onClick = actions.artist).padding(vertical = 3.dp),
                        color = PlayerDim, fontSize = if (big) 16.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
            Text(song?.title ?: stringResource(R.string.touch_music_ui_nothing_playing), color = Color.White, fontFamily = MusicDisplay,
                fontSize = if (big) 24.sp else 20.sp, lineHeight = if (big) 29.sp else 24.sp, fontWeight = FontWeight.Bold,
                maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis)
            val artist = tidyArtist(song?.artist.orEmpty())
            if (artist.isNotBlank()) Text(artist, Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = song?.isEpisode != true, onClick = actions.artist).padding(vertical = 4.dp), color = PlayerDim,
                fontSize = if (big) 17.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (song != null && !song.isEpisode) DislikeButton(disliked, actions.dislike)
        if (song != null && !song.isEpisode) PlayerRoundButton(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            stringResource(if (liked) R.string.touch_youtube_ui_liked else R.string.touch_music_ui_like), iconSize = 28.dp,
            tint = if (liked) (if (hifi) HiFiBlue else LikedRed) else Color.White, onClick = actions.like)
        menu()
    }
}

@Composable
private fun MoreMenu(state: MusicPlayerStore.State, actions: NowPlayingActions, onInfo: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PlayerRoundButton(Icons.Default.MoreVert, stringResource(R.string.mplay_more)) { open = true }
        DropdownMenu(open, { open = false }, containerColor = Color(0xFF23242C)) {
            val online = state.song != null && state.song.localUri.isNullOrBlank()
            listOfNotNull(
                if (state.song != null && !state.song.isEpisode) R.string.march_versions to actions.versions else null,
                if (online && state.song?.isEpisode != true) R.string.look_go_artist to actions.artist else null,
                if (online && state.song?.isEpisode != true) R.string.look_go_album to actions.album else null,
                if (state.song != null) R.string.touch_music_ui_share to actions.share else null,
                if (state.song != null) R.string.mplay_details to onInfo else null,
                R.string.mplay_sound to actions.sound,
                R.string.look_queue_timer to actions.manageQueue,
                R.string.touch_music_settings_title to actions.settings,
            ).forEach { (label, action) ->
                DropdownMenuItem({ Text(stringResource(label), color = Color.White, fontSize = 16.sp) }, { open = false; action() })
            }
        }
    }
}

@Composable
private fun Seek(state: MusicPlayerStore.State, actions: NowPlayingActions, barHeight: Dp) {
    val quality = listOfNotNull(state.audioCodec?.uppercase(), state.audioSampleRateHz?.let(::formatSignalSampleRate)).joinToString(" · ")
    PlayerSeekBar(state.positionMs, state.durationMs, actions.seek, barHeight = barHeight) {
        if (quality.isNotEmpty() && hifi) LcdText(quality, Modifier.clickable(onClick = actions.versions).padding(horizontal = 8.dp, vertical = 2.dp), size = 20.sp, color = HiFiBlue.copy(alpha = .62f))
        else if (quality.isNotEmpty()) Text(quality, Modifier.clip(CircleShape).clickable(onClick = actions.versions).background(Color.White.copy(alpha = 0.1f))
            .padding(horizontal = 12.dp, vertical = 4.dp), color = PlayerDim, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun Transport(state: MusicPlayerStore.State, actions: NowPlayingActions, playSize: Dp) {
    if (state.song?.isEpisode == true) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PlayerRoundButton(Icons.Default.SkipPrevious, stringResource(R.string.touch_action_previous), size = 52.dp, iconSize = 32.dp, onClick = actions.previous)
            PlayerRoundButton(Icons.Default.Replay10, stringResource(R.string.touch_music_ui_back_10_seconds), size = 56.dp, iconSize = 38.dp) {
                actions.seek((state.positionMs - 10_000L).coerceAtLeast(0L))
            }
            PlayPauseButton(state.isPlaying, state.isBuffering, playSize, actions.toggle)
            PlayerRoundButton(Icons.Default.Forward30, stringResource(R.string.mpod_forward_30), size = 56.dp, iconSize = 38.dp) {
                actions.seek((state.positionMs + 30_000L).let { if (state.durationMs > 0L) it.coerceAtMost(state.durationMs) else it })
            }
            PlayerRoundButton(Icons.Default.SkipNext, stringResource(R.string.touch_action_next), size = 52.dp, iconSize = 32.dp, onClick = actions.next)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        PlayerRoundButton(Icons.Default.Shuffle, stringResource(if (state.shuffle) R.string.touch_music_ui_shuffle_on else R.string.touch_music_ui_shuffle), on = state.shuffle,
            tint = if (state.shuffle) (if (hifi) HiFiBlue else Color.White) else PlayerDim, onClick = actions.shuffle)
        PlayerRoundButton(Icons.Default.SkipPrevious, stringResource(R.string.touch_action_previous), size = 56.dp, iconSize = 38.dp, onClick = actions.previous)
        PlayPauseButton(state.isPlaying, state.isBuffering, playSize, actions.toggle)
        PlayerRoundButton(Icons.Default.SkipNext, stringResource(R.string.touch_action_next), size = 56.dp, iconSize = 38.dp, onClick = actions.next)
        val repeats = state.repeatMode != RepeatMode.OFF
        PlayerRoundButton(if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, stringResource(when (state.repeatMode) {
            RepeatMode.OFF -> R.string.touch_music_ui_repeat
            RepeatMode.ALL -> R.string.touch_music_ui_repeat_all
            RepeatMode.ONE -> R.string.touch_music_ui_repeat_one
        }), on = repeats, tint = if (repeats) (if (hifi) HiFiBlue else Color.White) else PlayerDim, onClick = actions.repeat)
    }
}

@Composable
private fun ActionRow(state: MusicPlayerStore.State, download: SongDownloadState?, actions: NowPlayingActions, speed: Float, open: (NowPlayingPanel) -> Unit) {
    val episode = state.song?.isEpisode == true
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val each = Modifier.weight(1f)
        if (episode) SpeedAction(speed, actions.speed, each)
        else PlayerAction(Icons.Default.Lyrics, stringResource(R.string.touch_music_ui_lyrics), each) { open(NowPlayingPanel.LYRICS) }
        PlayerAction(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.mplay_next_up), each) { open(NowPlayingPanel.QUEUE) }
        if (state.song?.localUri == null && !episode) PlayerAction(Icons.Default.Radio, stringResource(R.string.touch_music_ui_radio), each, onClick = actions.radio)
        PlayerAction(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.mplay_save), each) { if (state.song != null) actions.save() }
        if (download != null) PlayerAction(
            when {
                download.done -> Icons.Default.DownloadDone
                download.progress != null -> Icons.Default.Close
                download.failed -> Icons.Default.Refresh
                else -> Icons.Default.Download
            },
            stringResource(when {
                download.done -> R.string.mplay_downloaded
                download.progress != null -> R.string.touch_action_cancel
                download.failed -> R.string.mplay_retry
                else -> R.string.mplay_download
            }), each, progress = download.progress, onClick = actions.download)
    }
}

/** The speed of podcasts, picked from a list. */
@Composable
private fun SpeedAction(speed: Float, pick: (Float) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        PlayerAction(Icons.Default.Speed, speedLabel(speed), Modifier.fillMaxWidth()) { open = true }
        DropdownMenu(open, { open = false }, containerColor = Color(0xFF23242C)) {
            listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f).forEach { value ->
                DropdownMenuItem({ Text(speedLabel(value), color = Color.White, fontSize = 16.sp, fontWeight = if (value == speed) FontWeight.Bold else FontWeight.Normal) },
                    { open = false; pick(value) })
            }
        }
    }
}

internal fun speedLabel(speed: Float): String = java.math.BigDecimal(speed.toString()).stripTrailingZeros().toPlainString() + "×"

@Composable
private fun Problem(error: String?) {
    if (!error.isNullOrBlank()) Text(error, Modifier.fillMaxWidth().padding(top = 6.dp), color = Color(0xFFFFB4AB), fontSize = 14.sp, lineHeight = 18.sp,
        textAlign = TextAlign.Start, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun QueuePanel(state: MusicPlayerStore.State, actions: NowPlayingActions, modifier: Modifier) {
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(if (hifi) 0.dp else 2.dp)) {
        item { com.nuvio.mobilemedia.Choice(stringResource(R.string.look_queue_timer)) { actions.manageQueue() } }
        if (state.repeatMode == RepeatMode.ALL && state.upNext.isNotEmpty()) item {
            com.nuvio.mobilemedia.Choice(stringResource(R.string.mplay_repeat_off)) { MusicPlayer.setRepeatMode(RepeatMode.OFF) }
        }
        if (state.upNext.isEmpty()) item {
            Text(stringResource(if (state.repeatMode == RepeatMode.ALL) R.string.touch_music_ui_the_queue_starts_over_when_this_ends
                else R.string.touch_music_ui_this_is_the_last_track_in_the_queue), Modifier.padding(top = 12.dp), color = PlayerDim, fontSize = 14.sp)
        }
        itemsIndexed(state.upNext, key = { index, item -> "${item.videoId}#$index" }) { index, item ->
            if (hifi) LcdSongLine(index + 1, item.title, tidyArtist(item.artist), item.thumbnailUrl, item.durationText, Modifier.lcdLine(index == 0, index == state.upNext.lastIndex),
                onClick = { actions.jump(state.index + 1 + index) }) { Spacer(Modifier.width(3.dp)) }
            else PlayerQueueRow(item) { actions.jump(state.index + 1 + index) }
        }
    }
}

@Composable
private fun NowInfoPanel(song: Song?, state: MusicPlayerStore.State, isLiked: Boolean) {
    val duration = if (state.durationMs > 0L) {
        formatMusicTime(state.durationMs)
    } else {
        song?.durationText.orEmpty()
    }
    val fields = listOf(
        stringResource(R.string.touch_music_ui_album) to (song?.albumName ?: stringResource(R.string.touch_music_ui_single)),
        stringResource(R.string.touch_music_ui_artist) to (song?.artist ?: stringResource(R.string.touch_music_ui_unknown_artist)),
        stringResource(R.string.touch_music_ui_duration) to duration.ifBlank { "—" },
        stringResource(R.string.touch_stream_info_source) to if (song?.fromArchive() == true) "Internet Archive" else if (song?.fromJamendo() == true) "Jamendo" else if (song?.localUri != null) stringResource(R.string.touch_live_tv_ui_this_device) else stringResource(R.string.touch_music_ui_streaming),
        stringResource(R.string.touch_music_ui_format) to if (song?.isVideo == true) stringResource(R.string.touch_music_ui_video_upload) else stringResource(R.string.touch_music_ui_catalogue_track),
        stringResource(R.string.touch_profile_insights_stat_library) to if (isLiked) stringResource(R.string.touch_youtube_ui_liked) else stringResource(R.string.touch_music_ui_not_liked)
    )
    Column(
        Modifier.fillMaxSize().padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        fields.chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = label.uppercase(),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = value,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalPathDialog(
    state: MusicPlayerStore.State,
    onCheckPath: () -> Unit,
    onDismiss: () -> Unit,
) {
    val equalizerPreset by MusicSettings.equalizerPreset.collectAsState()
    val equalizerAvailable by MusicEqualizer.available.collectAsState()
    val channelCount = state.audioChannelCount?.let { channels ->
        when (channels) {
            1 -> stringResource(R.string.touch_music_signal_path_channels_mono)
            2 -> stringResource(R.string.touch_music_signal_path_channels_stereo)
            else -> stringResource(R.string.touch_music_signal_path_channels, channels)
        }
    }
    val streamFormat = listOfNotNull(
        state.audioCodec?.uppercase(),
        state.audioSampleRateHz?.let(::formatSignalSampleRate),
        channelCount,
        state.audioBitrate?.let { "${it / 1000} kbps" },
    ).joinToString(" · ")
    val equalizerText = when {
        equalizerPreset == MusicEqualizerPreset.OFF -> stringResource(R.string.touch_music_signal_path_equalizer_off)
        equalizerAvailable -> stringResource(R.string.touch_music_signal_path_equalizer_on, equalizerPreset.label)
        else -> stringResource(R.string.touch_music_signal_path_equalizer_unavailable, equalizerPreset.label)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 760.dp)
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .background(MusicPalette.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 17.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.touch_music_signal_path_title),
                            color = Color.White,
                            fontFamily = MusicDisplay,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.touch_music_signal_path_subtitle),
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 13.sp,
                        )
                    }
                    TextButton(onClick = onCheckPath) {
                        Text(stringResource(R.string.touch_music_signal_path_refresh), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    PlayerRoundButton(Icons.Default.Close, stringResource(R.string.touch_music_signal_path_close), filled = true, onClick = onDismiss)
                }
                Spacer(Modifier.height(18.dp))
                SignalPathSection(
                    title = stringResource(R.string.touch_music_signal_path_source),
                    value = state.playbackSource?.uppercase() ?: stringResource(R.string.touch_music_ui_playing_from_nuvio),
                    detail = streamFormat.ifBlank { stringResource(R.string.touch_music_signal_path_waiting) },
                )
                SignalPathSection(
                    title = stringResource(R.string.touch_music_signal_path_dsp),
                    value = equalizerText,
                    detail = stringResource(R.string.touch_music_signal_path_dsp_detail),
                )
                SignalPathSection(
                    title = stringResource(R.string.touch_music_signal_path_output),
                    value = stringResource(R.string.touch_music_signal_path_system_output),
                    detail = stringResource(R.string.touch_music_signal_path_system_output_detail),
                )
            }
        }
    }
}

@Composable
private fun SignalPathSection(title: String, value: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 17.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(value, color = Color.White.copy(alpha = 0.91f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(detail, color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp, lineHeight = 15.sp)
    }
}

private fun formatSignalSampleRate(sampleRateHz: Int): String {
    val khz = sampleRateHz / 1000f
    val text = if (sampleRateHz % 1000 == 0) (sampleRateHz / 1000).toString() else "%.1f".format(khz)
    return "$text kHz"
}

/** Which playlist to save the song to. */
@Composable
private fun PlaylistPicker(playlists: List<StoredPlaylist>, onDismiss: () -> Unit, onPick: (StoredPlaylist) -> Unit, onCreate: () -> Unit) {
    LocalSheet(onDismiss = onDismiss) {
        Text(stringResource(R.string.touch_music_ui_add_to_playlist), Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = MusicPalette.text,
            fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            item(key = "new") { PickerRow(Icons.Default.Add, stringResource(R.string.touch_music_ui_new_playlist), onCreate) }
            itemsIndexed(playlists, key = { _, playlist -> playlist.id }) { _, playlist ->
                PickerRow(Icons.AutoMirrored.Filled.PlaylistPlay, playlist.name) { onPick(playlist) }
            }
        }
    }
}

@Composable
private fun PickerRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = MusicPalette.textSecondary)
        Text(label, color = MusicPalette.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
