/*
 * The word-by-word wipe is adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24). See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import com.nuvio.mobilemedia.hifi
import com.nuvio.mobilemedia.HiFiBlue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.mobilemedia.R
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.delay

/** The place in the song on every frame: the player itself only tells it a few times a second. */
@Composable
private fun rememberLivePosition(positionMs: Long, playing: Boolean, speed: Float): State<Long> {
    val live = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, playing, speed) {
        live.longValue = positionMs
        if (!playing) return@LaunchedEffect
        val from = withFrameNanos { it }
        // A stall in the player must not let the words run away.
        while (true) live.longValue = positionMs + (withFrameNanos { (it - from) / 1_000_000f } * speed).toLong().coerceAtMost(1_000L)
    }
    return live
}

/**
 * The words, moving along with the song. Tap a line to hear it. [shiftMs]: how much later they show, set with the
 * − and + below for a recording that starts later than the one the words were written for.
 */
@Composable
internal fun LyricsPanel(
    state: MusicLyricsViewModel.State, positionMs: Long, playing: Boolean, shiftMs: Long,
    onShift: (Long) -> Unit, onSeek: (Long) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier, speed: Float = 1f,
) {
    when (state) {
        MusicLyricsViewModel.State.Idle -> Box(modifier) {
            Text(stringResource(R.string.touch_music_ui_play_a_track_to_see_its_lyrics), color = PlayerDim, fontSize = 15.sp)
        }
        MusicLyricsViewModel.State.Loading -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(30.dp), color = Color.White, strokeWidth = 3.dp)
        }
        MusicLyricsViewModel.State.Unavailable -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            Text(stringResource(R.string.mplay_no_lyrics), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(stringResource(R.string.mplay_no_lyrics_sub), color = PlayerDim, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
            Button(onRetry, Modifier.padding(top = 6.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PlayerInk)) {
                Text(stringResource(R.string.mhome_gemini_retry))
            }
        }
        is MusicLyricsViewModel.State.Ready -> {
            val lyrics = state.lyrics
            Column(modifier) {
                if (!lyrics.hasTiming) {
                    Text(stringResource(R.string.touch_music_ui_lyrics_aren_t_time_synced_for_this_track), Modifier.padding(bottom = 10.dp), color = PlayerDim, fontSize = 13.sp)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(lyrics.lines.size) { Text(lyrics.lines[it].text, color = Color.White, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold) }
                    }
                } else {
                    TimedLyrics(lyrics.lines, positionMs, playing, speed, shiftMs, onSeek, Modifier.weight(1f).fillMaxWidth())
                    if (lyrics.mayBeOff && shiftMs == 0L) Text(stringResource(R.string.mplay_lyrics_off), Modifier.padding(top = 6.dp), color = PlayerDim, fontSize = 13.sp, lineHeight = 17.sp)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).then(if (shiftMs != 0L) Modifier.clip(RoundedCornerShape(8.dp)).clickable { onShift(0L) } else Modifier).padding(vertical = 4.dp)) {
                            Text(stringResource(R.string.mplay_lyrics_timing), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(when {
                                shiftMs > 0L -> stringResource(R.string.mplay_lyrics_later, shiftMs / 1000f)
                                shiftMs < 0L -> stringResource(R.string.mplay_lyrics_earlier, -shiftMs / 1000f)
                                else -> stringResource(R.string.mplay_lyrics_as_is)
                            }, color = PlayerDim, fontSize = 13.sp)
                        }
                        PlayerRoundButton(Icons.Default.Remove, stringResource(R.string.mplay_lyrics_sooner_label), filled = true) { onShift(shiftMs - 500L) }
                        Spacer(Modifier.width(10.dp))
                        PlayerRoundButton(Icons.Default.Add, stringResource(R.string.mplay_lyrics_later_label), filled = true) { onShift(shiftMs + 500L) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimedLyrics(
    lines: List<LyricLine>, positionMs: Long, playing: Boolean, speed: Float, shiftMs: Long, onSeek: (Long) -> Unit, modifier: Modifier,
) {
    val live = rememberLivePosition(positionMs, playing, speed)
    val shift by rememberUpdatedState(shiftMs)
    val current by remember(lines) { derivedStateOf { lines.indexOfLast { it.timeMs <= live.value - shift } } }
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var reading by remember { mutableStateOf(false) }
    // Scrolling by hand to read ahead isn't undone at once.
    LaunchedEffect(dragged) { if (dragged) reading = true else if (reading) { delay(4_000L); reading = false } }
    var placed by remember(lines) { mutableStateOf(false) }
    LaunchedEffect(lines, current, reading) {
        if (reading || current < 0) return@LaunchedEffect
        val view = list.layoutInfo.viewportSize.height
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
        when {
            !placed || item == null -> list.scrollToItem(current, -(view / 3))
            else -> list.animateScrollBy((item.offset - view / 3).toFloat())
        }
        placed = true
    }
    LazyColumn(modifier, list, contentPadding = PaddingValues(top = 8.dp, bottom = 160.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
            if (line.isGap) Spacer(Modifier.height(10.dp))
            else SungLine(line, lines.getOrNull(index + 1)?.timeMs, index == current, index < current, { live.value - shift }) { onSeek((line.timeMs + shift).coerceAtLeast(0L)) }
        }
    }
}

@Composable
private fun SungLine(line: LyricLine, nextMs: Long?, current: Boolean, sung: Boolean, position: () -> Long, onClick: () -> Unit) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    // One size for every line: a line that grew while it was sung pushed the others around.
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Text(line.text, Modifier.fillMaxWidth(), color = Color.White.copy(alpha = if (current) 0.42f else if (sung) 0.32f else 0.5f),
            fontFamily = MusicSans, fontSize = 26.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, onTextLayout = { layout = it })
        val text = layout
        val ink = if (hifi) HiFiBlue else Color.White
        if (current && text != null) Canvas(Modifier.matchParentSize()) {
            val at = position()
            val total = line.text.length.coerceAtLeast(1)
            val shown = if (line.isWordSynced) line.revealedChars(at) else {
                val end = line.sungUntilMs ?: nextMs ?: (line.timeMs + 4_000L)
                ((at - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f) * total
            }
            for (row in 0 until text.lineCount) {
                val start = text.getLineStart(row)
                val end = text.getLineEnd(row, visibleEnd = true)
                if (end <= start) continue
                val part = ((shown - start) / (end - start)).coerceIn(0f, 1f)
                if (part <= 0f) continue
                val left = text.getLineLeft(row)
                clipRect(left, text.getLineTop(row), left + (text.getLineRight(row) - left) * part, text.getLineBottom(row)) {
                    drawText(text, color = ink)
                }
            }
        }
    }
}
