/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.youtube

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import com.nuvio.mobilemedia.filmWords
import com.nuvio.mobilemedia.filmSides
import com.nuvio.mobilemedia.film
import com.nuvio.mobilemedia.bleed
import com.nuvio.mobilemedia.FilmSide
import com.nuvio.mobilemedia.FilmProgress
import com.nuvio.mobilemedia.FilmLength
import com.nuvio.mobilemedia.FilmKey
import com.nuvio.mobilemedia.FilmEdgeLine
import com.nuvio.mobilemedia.FilmChannelCard
import com.nuvio.mobilemedia.R

import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.res.stringResource

/** How long a card must be the one in view, without scrolling, before its preview starts. */
private const val PREVIEW_DWELL_MS = 900L

/** How long a preview plays before the card goes back to its thumbnail. */
private const val PREVIEW_LENGTH_MS = 20_000L

/** A card that is on screen, for deciding which one should play. */
internal class PreviewCandidate(val key: String, val visibleFraction: Float, val fromTop: Float)

internal fun previewKey(candidates: List<PreviewCandidate>): String? =
    candidates.asSequence().filter { it.visibleFraction >= 0.6f }.minByOrNull { it.fromTop }?.key

/**
 * The key of the card that should be playing a preview: the topmost card that is mostly in view, once scrolling has
 * stopped for a moment. Null while scrolling, when previews are off, or when nothing is mostly in view.
 */
@Composable
internal fun rememberActivePreviewKey(
    enabled: Boolean,
    isScrolling: () -> Boolean,
    candidates: () -> List<PreviewCandidate>,
): State<String?> = produceState<String?>(initialValue = null, enabled) {
    if (!enabled) {
        value = null
        return@produceState
    }
    snapshotFlow {
        if (isScrolling()) {
            null
        } else {
            previewKey(candidates())
        }
    }.distinctUntilChanged().collectLatest { key ->
        value = null
        if (key != null) {
            delay(PREVIEW_DWELL_MS)
            value = key
        }
    }
}

internal fun LazyListState.previewCandidates(): List<PreviewCandidate> {
    val info = layoutInfo
    val start = info.viewportStartOffset
    val end = info.viewportEndOffset
    return info.visibleItemsInfo.mapNotNull { item ->
        val key = item.key as? String ?: return@mapNotNull null
        if (!key.startsWith(VIDEO_KEY_PREFIX) || item.size <= 0) return@mapNotNull null
        val visible = (minOf(end, item.offset + item.size) - maxOf(start, item.offset)).coerceAtLeast(0)
        PreviewCandidate(key, visible / item.size.toFloat(), (item.offset - start).toFloat())
    }
}

internal fun LazyGridState.previewCandidates(): List<PreviewCandidate> {
    val info = layoutInfo
    val start = info.viewportStartOffset
    val end = info.viewportEndOffset
    return info.visibleItemsInfo.mapNotNull { item ->
        val key = item.key as? String ?: return@mapNotNull null
        if (!key.startsWith(VIDEO_KEY_PREFIX) || item.size.height <= 0) return@mapNotNull null
        val visible = (minOf(end, item.offset.y + item.size.height) - maxOf(start, item.offset.y)).coerceAtLeast(0)
        PreviewCandidate(key, visible / item.size.height.toFloat(), (item.offset.y - start) + item.offset.x / 100000f)
    }
}

internal val LocalFeedChannels = androidx.compose.runtime.staticCompositionLocalOf<FeedChannels?> { null }
internal val LocalFeedSubscriptions = androidx.compose.runtime.staticCompositionLocalOf<Map<String, FeedChannel>> { emptyMap() }

/** List item keys of video cards start with this, so the one in view can be told apart from headers and spinners. */
internal const val VIDEO_KEY_PREFIX = "v:"

/**
 * A full-width card like the YouTube app's: the whole thumbnail, then the channel's image, the title and the
 * details. When [active] and [resolvePreview] finds a stream, a muted preview plays over the thumbnail.
 */
@Composable
internal fun BigVideoCard(
    item: YtItem,
    active: Boolean,
    resolvePreview: suspend (YtItem) -> YtPlayable?,
    previewPlayer: FeedPreviewPlayer?,
    soundOn: Boolean,
    onSoundChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Which picture of the film this is, for the film look. */
    frame: Int = 1,
    onClick: () -> Unit,
) {
    if (item.kind == YtKind.CHANNEL) {
        if (film) FilmChannelCard(item, item.channelId != null && item.channelId in LocalFeedSubscriptions.current, modifier, onClick)
        else ChannelRow(item, modifier, onClick)
        return
    }
    val channels = LocalFeedChannels.current
    val known = item.channelId?.let { LocalFeedSubscriptions.current[it] }
    val channel = androidx.compose.runtime.key(item.videoId, item.channelId, known, channels) {
        val result by produceState(known) {
            val video = item.videoId
            if (known == null && channels != null && item.kind == YtKind.VIDEO && video != null) {
                delay(300) // Skip cards scrolled past quickly.
                value = channels.resolve(video, item.channelId)
            }
        }
        result
    }
    val details = channel?.name?.takeIf { it.isNotBlank() } ?: item.author.orEmpty()
    val channelName = details.substringBefore(" • ").trim()
    val menu = LocalVideoMenu.current
    if (film) {
        FilmFrame(item, frame, channelName, channel?.image, modifier, onClick) {
            if (active && previewPlayer != null && item.kind == YtKind.VIDEO && !item.isLive) {
                var playable by remember(item.videoId) { mutableStateOf<YtPlayable?>(null) }
                LaunchedEffect(item.videoId) { playable = resolvePreview(item) }
                playable?.let { PreviewVideo(it, previewPlayer, soundOn, onSoundChange, Modifier.fillMaxSize()) }
            }
        }
        return
    }
    Column(modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menu(item) })) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (item.isShorts) 9f / 16f else 16f / 9f)
                .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = item.thumbnail,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (active && previewPlayer != null && item.kind == YtKind.VIDEO && !item.isLive) {
                var playable by remember(item.videoId) { mutableStateOf<YtPlayable?>(null) }
                LaunchedEffect(item.videoId) { playable = resolvePreview(item) }
                playable?.let { PreviewVideo(it, previewPlayer, soundOn, onSoundChange, Modifier.fillMaxSize()) }
            }
            item.badge?.let {
                Text(
                    it,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
            val appContext = LocalContext.current.applicationContext
            val watched = remember(item.videoId) { maxOf(item.percentWatched, YouTubeProgress.localPercent(appContext, item.videoId)) }
            if (watched > 0) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxWidth(watched.coerceIn(0, 100) / 100f).height(3.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp)) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (channelName.isBlank()) {
                    Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(channelName.take(1).uppercase(), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                channel?.image?.takeIf { it.isNotBlank() }?.let { image ->
                    AsyncImage(model = image, contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                if (details.isNotBlank()) {
                    Text(
                        details,
                        modifier = Modifier.padding(top = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            VideoMenuButton(item)
        }
    }
}

/** A video as a picture on the film: what YouTube says about it on the film's edge, its title and length under it. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FilmFrame(
    item: YtItem, frame: Int, channelName: String, avatar: String?, modifier: Modifier, onClick: () -> Unit, preview: @Composable () -> Unit,
) {
    val menu = LocalVideoMenu.current
    val app = LocalContext.current.applicationContext
    val watched = remember(item.videoId) { maxOf(item.percentWatched, YouTubeProgress.localPercent(app, item.videoId)) }
    val colors = MaterialTheme.colorScheme
    // One column on a phone: the film runs from edge to edge.
    val out = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600) 16.dp else 0.dp
    Column(modifier.bleed(out).fillMaxWidth().filmSides().combinedClickable(onClick = onClick, onLongClick = { menu(item) }).padding(horizontal = FilmSide)) {
        FilmEdgeLine(frame, filmWords(item.author, item.meta, item.isLive))
        Box(Modifier.fillMaxWidth().aspectRatio(if (item.isShorts) 9f / 16f else 16f / 9f).clip(RoundedCornerShape(5.dp)).background(FilmKey)) {
            AsyncImage(item.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            preview()
            if (watched > 0) FilmProgress(watched / 100f, Modifier.align(Alignment.BottomStart))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(FilmKey), contentAlignment = Alignment.Center) {
                Text(channelName.take(1).uppercase(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                if (!avatar.isNullOrBlank()) AsyncImage(avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.title, color = colors.onSurface, fontSize = 15.sp, lineHeight = 18.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (channelName.isNotBlank()) Text(channelName, color = colors.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilmLength(item.badge, watched, item.isLive)
            VideoMenuButton(item)
        }
    }
}

@Composable
private fun ChannelRow(item: YtItem, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AsyncImage(
            model = item.thumbnail,
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(Modifier.weight(1f)) {
            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            item.author?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The one small player that previews use. It is made once for the feed and reused for every card, and a card
 * that stops playing only stops it. Making and releasing a player on each scroll caused dropped frames.
 */
@OptIn(UnstableApi::class)
internal class FeedPreviewPlayer(context: android.content.Context) {
    private var released = false
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(1_500, 4_000, 500, 1_000)
                .build(),
        )
        .build()
        .apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setMaxVideoSize(640, 360)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
        }

    /** True once the current preview has drawn its first picture. */
    var showing by mutableStateOf(false)
        private set

    private val listener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            showing = true
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            android.util.Log.w("FeedPreview", error.errorCodeName)
        }
    }

    init {
        player.addListener(listener)
    }

    fun play(playable: YtPlayable) {
        showing = false
        val factory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(videoDataSource(playable.headers))
        player.setMediaSource(factory.createMediaSource(MediaItem.fromUri(playable.url)))
        player.playWhenReady = true
        player.prepare()
    }

    /** Stops the picture and the download, but keeps the player for the next card. */
    fun stop() {
        showing = false
        if (released) return
        player.stop()
        player.clearMediaItems()
    }

    fun setSound(on: Boolean) {
        player.volume = if (on) 1f else 0f
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !on)
            .build()
    }

    fun release() {
        released = true
        player.removeListener(listener)
        player.release()
    }
}

/** The preview player for a feed, released when the feed leaves the screen. */
@Composable
internal fun rememberFeedPreviewPlayer(enabled: Boolean): FeedPreviewPlayer? {
    if (!enabled) return null
    val context = LocalContext.current
    val holder = remember { FeedPreviewPlayer(context) }
    DisposableEffect(holder) { onDispose { holder.release() } }
    return holder
}

/**
 * A muted, low-resolution preview of [playable], faded in over the thumbnail once its first picture is ready. It
 * stops after [PREVIEW_LENGTH_MS], so a card left in view doesn't keep streaming.
 */
@Composable
private fun PreviewVideo(
    playable: YtPlayable,
    shared: FeedPreviewPlayer,
    soundOn: Boolean,
    onSoundChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var finished by remember(playable.videoId) { mutableStateOf(false) }
    LaunchedEffect(playable.videoId) {
        shared.play(playable)
        delay(PREVIEW_LENGTH_MS)
        finished = true
        shared.stop()
    }
    DisposableEffect(playable.videoId) { onDispose { shared.stop() } }
    // Sound is off, and its data is not fetched, until the speaker is tapped.
    LaunchedEffect(soundOn) { shared.setSound(soundOn) }
    if (finished) return
    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> TextureView(ctx).also { view -> view.alpha = 0f; shared.player.setVideoTextureView(view) } },
            update = { view -> view.alpha = if (shared.showing) 1f else 0f },
            onRelease = { view -> shared.player.clearVideoTextureView(view) },
        )
        if (shared.showing) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable { onSoundChange(!soundOn) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (soundOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = if (soundOn) stringResource(R.string.touch_youtube_ui_mute) else stringResource(R.string.touch_youtube_ui_unmute),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal val LocalVideoMenu = androidx.compose.runtime.staticCompositionLocalOf<(YtItem) -> Unit> {
    error("NuTube feed menu missing")
}

@Composable
internal fun VideoMenuButton(item: YtItem) {
    val menu = LocalVideoMenu.current
    androidx.compose.material3.IconButton(onClick = { menu(item) }, modifier = Modifier.size(40.dp)) {
        Icon(com.nuvio.mobilemedia.MediaIcons.More, stringResource(R.string.media_more_options),
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
