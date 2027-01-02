/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.nuvio.mobilemedia.AntonFont
import com.nuvio.mobilemedia.BarlowFont
import com.nuvio.mobilemedia.HiFiBlue
import com.nuvio.mobilemedia.LcdText
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.dialNeedle
import com.nuvio.mobilemedia.dialScale
import com.nuvio.mobilemedia.hifi
import com.nuvio.mobilemedia.lcdPanel
import com.nuvio.mobilemedia.tvSeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The pieces Now Playing and the music video player share. Both are dark whatever the theme, so text on them is white.

internal val PlayerInk = Color(0xFF0B0B10)
internal val PlayerDim = Color.White.copy(alpha = 0.72f)
private val PlayerNeutral = Color(0xFF34363F)
internal val LikedRed = Color(0xFFFF5D73)

/** The colour a cover is mostly made of, dark enough for white text. Null for a grey one. [pixels]: ARGB. */
internal fun coverColor(pixels: IntArray): Color? {
    val weight = FloatArray(12)
    val red = FloatArray(12); val green = FloatArray(12); val blue = FloatArray(12)
    pixels.forEach { pixel ->
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val high = maxOf(r, g, b)
        val spread = high - minOf(r, g, b)
        if (high < 0.12f || spread / high < 0.18f) return@forEach
        val hue = when (high) {
            r -> ((g - b) / spread + 6f) % 6f
            g -> (b - r) / spread + 2f
            else -> (r - g) / spread + 4f
        }
        val slot = (hue * 2f).toInt().coerceIn(0, 11)
        weight[slot] += spread
        red[slot] += r * spread; green[slot] += g * spread; blue[slot] += b * spread
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return null
    if (weight[best] < pixels.size * 0.02f) return null
    val color = floatArrayOf(red[best] / weight[best], green[best] / weight[best], blue[best] / weight[best])
    val scale = 0.52f / maxOf(color[0], color[1], color[2])
    return Color((color[0] * scale).coerceIn(0f, 1f), (color[1] * scale).coerceIn(0f, 1f), (color[2] * scale).coerceIn(0f, 1f))
}

@Composable
internal fun rememberCoverColor(url: String?): Color {
    val context = LocalContext.current
    var color by remember { mutableStateOf(PlayerNeutral) }
    LaunchedEffect(url) {
        color = (if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap(32, 32)?.let { bitmap ->
                    IntArray(32 * 32).also { bitmap.getPixels(it, 0, 32, 0, 0, 32, 32) }
                }?.let(::coverColor)
            }.getOrNull()
        }) ?: PlayerNeutral
    }
    return animateColorAsState(color, tween(600), label = "cover color").value
}

/** The page behind the player: the cover's colour fading into the dark. */
internal fun Modifier.playerBackdrop(color: Color): Modifier = background(
    Brush.verticalGradient(0f to color, 0.45f to lerp(color, PlayerInk, 0.55f), 1f to PlayerInk))

/**
 * Where the song is. Drag or tap anywhere on the line; the song jumps when the finger lifts. [middle] sits between
 * the two times.
 */
@Composable
internal fun PlayerSeekBar(
    positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, barHeight: Dp = 40.dp,
    middle: @Composable () -> Unit = {},
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val length = durationMs.coerceAtLeast(1L)
    val seek by rememberUpdatedState(onSeek)
    val progress = dragged ?: (positionMs.toFloat() / length).coerceIn(0f, 1f)
    val label = stringResource(R.string.mplay_seek)
    val dial = hifi
    Column(modifier.fillMaxWidth().then(if (dial) Modifier.lcdPanel().padding(horizontal = 13.dp, vertical = 5.dp) else Modifier)) {
        Canvas(
            Modifier.fillMaxWidth().height(if (dial) barHeight * .85f else barHeight)
                .tvSeek(positionMs, durationMs, { dragged = it }, seek)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                    setProgress { seek((it.coerceIn(0f, 1f) * length).toLong()); true }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    awaitEachGesture {
                        fun at(x: Float) = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val down = awaitFirstDown()
                        down.consume()
                        dragged = at(down.position.x)
                        var lifted = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                dragged = at(change.position.x)
                                change.consume()
                                if (!change.pressed) { lifted = true; break }
                            }
                        } finally {
                            if (lifted) dragged?.let { seek((it * durationMs).toLong()) }
                            dragged = null
                        }
                    }
                },
        ) {
            if (dial) {
                dialScale(size.height * .2f, size.height * .55f, HiFiBlue)
                dialNeedle(size.width * progress, size.height * .08f, size.height, wide = dragged != null)
                return@Canvas
            }
            val y = size.height / 2f
            val stroke = (if (dragged != null) 7.dp else 4.dp).toPx()
            val knob = (if (dragged != null) 9.dp else 6.dp).toPx()
            val x = (size.width * progress).coerceIn(knob, (size.width - knob).coerceAtLeast(knob))
            drawLine(Color.White.copy(alpha = 0.24f), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            drawLine(Color.White, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
            drawCircle(Color.White, knob, Offset(x, y))
        }
        if (dial) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LcdText(formatMusicTime(dragged?.let { (it * durationMs).toLong() } ?: positionMs), Modifier.weight(1f), size = 23.sp)
            middle()
            LcdText(formatMusicTime(durationMs), Modifier.weight(1f), size = 23.sp, align = androidx.compose.ui.text.style.TextAlign.End)
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatMusicTime(dragged?.let { (it * durationMs).toLong() } ?: positionMs), Modifier.weight(1f), color = PlayerDim, fontSize = 13.sp)
            middle()
            Text(formatMusicTime(durationMs), Modifier.weight(1f), color = PlayerDim, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
internal fun PlayPauseButton(playing: Boolean, waiting: Boolean, size: Dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(if (hifi) HiFiBlue else Color.White).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (waiting) CircularProgressIndicator(Modifier.fillMaxSize().padding(3.dp), color = PlayerInk.copy(alpha = 0.55f), strokeWidth = 3.dp)
        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            stringResource(if (playing) R.string.touch_compose_action_pause else R.string.touch_action_play),
            Modifier.size(size * 0.5f), tint = PlayerInk)
    }
}

/** A round button without a name under it. [on] adds a dot, so it shows with any theme colour. */
@Composable
internal fun PlayerRoundButton(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, iconSize: Dp = 26.dp, on: Boolean = false,
    filled: Boolean = false, tint: Color = Color.White, onClick: () -> Unit,
) {
    Box(modifier.size(size).clip(CircleShape).background(if (filled) Color.White.copy(alpha = 0.14f) else Color.Transparent)
        .clickable(onClick = onClick).semantics { selected = on }, contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(iconSize), tint = tint)
        if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp).clip(CircleShape).background(if (hifi) HiFiBlue else Color.White))
    }
}

/** The thumb down beside the heart. */
@Composable
internal fun DislikeButton(disliked: Boolean, onClick: () -> Unit) = PlayerRoundButton(if (disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
    stringResource(if (disliked) R.string.music_disliked else R.string.touch_youtube_ui_dislike), iconSize = 25.dp,
    tint = if (!disliked) Color.White else if (hifi) HiFiBlue else LikedRed, onClick = onClick)

/** An icon with its name under it. [progress] draws how far a download is. */
@Composable
internal fun PlayerAction(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, tint: Color = Color.White, progress: Float? = null,
    onClick: () -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Color.White.copy(alpha = 0.16f) else Color.Transparent)
        .clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (progress != null) CircularProgressIndicator({ progress.coerceIn(0.03f, 1f) }, Modifier.fillMaxSize(), color = Color.White,
                strokeWidth = 2.dp, trackColor = Color.White.copy(alpha = 0.25f))
            Icon(icon, null, Modifier.size(if (progress != null) 14.dp else 24.dp), tint = tint)
        }
        if (hifi) Text(label, color = if (on) HiFiBlue else Color.White.copy(alpha = 0.88f), fontFamily = BarlowFont, fontSize = 15.5.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Song | Video, for a song that has both. */
@Composable
internal fun SongVideoSwitch(video: Boolean, onSong: () -> Unit, onVideo: () -> Unit, modifier: Modifier = Modifier, episode: Boolean = false) {
    if (hifi) return Row(modifier) {
        listOf(Triple(if (episode) R.string.mpod_sound else R.string.mplay_song, !video, onSong), Triple(R.string.mplay_video, video, onVideo)).forEach { (label, picked, action) ->
            Text(stringResource(label), Modifier.clip(RoundedCornerShape(5.dp)).clickable(enabled = !picked, onClick = action).semantics { selected = picked }.padding(horizontal = 12.dp, vertical = 5.dp),
                color = if (picked) HiFiBlue else Color.White.copy(alpha = .5f), fontFamily = AntonFont, fontSize = 21.sp, lineHeight = 28.sp)
        }
    }
    Row(modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)).padding(3.dp)) {
        listOf(Triple(if (episode) R.string.mpod_sound else R.string.mplay_song, !video, onSong), Triple(R.string.mplay_video, video, onVideo)).forEach { (label, picked, action) ->
            Text(stringResource(label), Modifier.clip(CircleShape).background(if (picked) Color.White else Color.Transparent)
                .clickable(enabled = !picked, onClick = action).semantics { selected = picked }.padding(horizontal = 18.dp, vertical = 8.dp),
                color = if (picked) PlayerInk else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The coming songs. Tap one to play it. */
@Composable
internal fun PlayerQueueRow(song: com.music.bitchord.data.model.Song, playing: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (playing) Color.White.copy(alpha = 0.12f) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MusicArtwork(song.thumbnailUrl, Modifier.size(46.dp), cornerRadius = 8.dp, iconSize = 18.dp, artworkPx = 200)
        Column(Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tidyArtist(song.artist), color = PlayerDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        song.durationText?.let { Text(it, color = PlayerDim, fontSize = 13.sp) }
    }
}
