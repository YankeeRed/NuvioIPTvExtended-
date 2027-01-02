/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.music.*

/** A key for each place in the queue that stays with its song when the order changes (a song can be in it twice). */
internal fun queueKeys(queue: List<Song>): List<String> {
    val seen = HashMap<String, Int>()
    return queue.map { song ->
        val times = seen.merge(song.videoId, 1, Int::plus)
        "${song.videoId}#$times"
    }
}

/** The queue: what plays now, what comes next (drag to reorder), and when the music stops. */
@Composable
internal fun Queue(state: MusicPlayerStore.State, select: (Song) -> Unit) {
    val player = MusicPlayer
    val context = LocalContext.current
    val current = state.song
    if (current == null) {
        MediaNotice(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.look_queue_empty), stringResource(R.string.look_queue_empty_sub))
        return
    }
    val keys = remember(state.queue) { queueKeys(state.queue) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragBy by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), userScrollEnabled = dragged == null) {
        item(key = "now") {
            MediaCard {
                Text(stringResource(R.string.look_now_playing).uppercase(), color = MusicPalette.accent, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hifi) { val turn = rememberSpin(state.isPlaying); VinylRecord(current.thumbnailUrl, Modifier.size(84.dp)) { turn.value } }
                    else MusicArtwork(current.thumbnailUrl, Modifier.size(72.dp), cornerRadius = 12.dp, artworkPx = 240)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(current.title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(current.artist, color = MusicPalette.textSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton({ select(current) }) { Icon(MediaIcons.More, stringResource(R.string.music_lib_song_options), tint = MusicPalette.textSecondary) }
                }
                if (state.durationMs > 0 && hifi) PlayerSeekBar(state.positionMs, state.durationMs, { player.seekTo(it) }, Modifier.padding(top = 10.dp))
                else if (state.durationMs > 0) {
                    Slider(state.positionMs.toFloat().coerceIn(0f, state.durationMs.toFloat()), { player.seekTo(it.toLong()) },
                        Modifier.padding(top = 6.dp), valueRange = 0f..state.durationMs.toFloat())
                    Row {
                        Text(formatMusicTime(state.positionMs), color = MusicPalette.textMuted, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(formatMusicTime(state.durationMs), color = MusicPalette.textMuted, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QueueAction(Icons.Default.Shuffle, stringResource(R.string.look_shuffle), state.shuffle) { player.setShuffle(!state.shuffle) }
                    val one = state.repeatMode == RepeatMode.ONE
                    QueueAction(if (one) Icons.Default.RepeatOne else Icons.Default.Repeat, stringResource(when (state.repeatMode) {
                        RepeatMode.ONE -> R.string.look_repeat_one
                        RepeatMode.ALL -> R.string.look_repeat_all
                        else -> R.string.look_repeat
                    }), state.repeatMode != RepeatMode.OFF) { player.cycleRepeat() }
                    val saved = stringResource(R.string.look_queue_saved)
                    QueueAction(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.look_save_queue)) {
                        MusicLibrary.importPlaylist(current.title, state.queue)
                        android.widget.Toast.makeText(context, saved, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    QueueAction(Icons.Default.ClearAll, stringResource(R.string.look_clear_next)) {
                        player.clearUpcoming(); MusicPartyManager.clearAdditions()
                    }
                }
            }
        }
        item(key = "timer") {
            MediaCard(Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, null, Modifier.size(22.dp), tint = MusicPalette.accent)
                    Text(stringResource(R.string.look_sleep_timer), Modifier.padding(start = 10.dp), color = MusicPalette.text,
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                state.sleepTimerRemainingMs?.takeIf { it > 0 }?.let {
                    Text(stringResource(R.string.look_sleep_left, formatMusicTime(it)), Modifier.padding(top = 4.dp),
                        color = MusicPalette.textSecondary, fontSize = 13.sp)
                }
                if (state.sleepAfterSong) Text(stringResource(R.string.look_sleep_after_song), Modifier.padding(top = 4.dp), color = MusicPalette.textSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Strip { listOf(0, 15, 30, 45, 60, 90).forEach {
                    Choice(if (it == 0) stringResource(R.string.look_sleep_off) else stringResource(R.string.look_minutes, it),
                        (state.sleepTimerMinutes ?: 0) == it && !state.sleepAfterSong) { player.setSleepTimer(it.takeIf { value -> value != 0 }) }
                    if (it == 0) Choice(stringResource(R.string.look_sleep_song_end), state.sleepAfterSong) { player.sleepAfterSong() }
                } }
                val finish by MusicSettings.finishSong.collectAsState()
                Toggle(stringResource(R.string.look_sleep_finish), finish, MusicSettings::setFinishSong)
            }
        }
        val next = state.index + 1..state.queue.lastIndex
        if (!next.isEmpty()) {
            item(key = "next") { QueueTitle(stringResource(R.string.look_up_next), stringResource(R.string.look_up_next_sub)) }
            items(next.count(), key = { keys[state.index + 1 + it] }) { place ->
                val i = state.index + 1 + place
                val song = state.queue[i]
                val key = keys[i]
                val held = dragged == key
                QueueRow(
                    song,
                    Modifier.then(if (held) Modifier.zIndex(1f).graphicsLayer { translationY = dragBy }.clip(RoundedCornerShape(12.dp))
                        .background(MusicPalette.surfaceRaised) else if (dragged == null) Modifier else Modifier.animateItem())
                        .onSizeChanged { rowHeight = it.height.coerceAtLeast(1) },
                    faded = false, { player.jumpTo(i) }, { select(song) },
                ) {
                    IconButton({ if (player.removeUpcoming(song.videoId)) MusicPartyManager.forgetAddition(song.videoId) }, Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, stringResource(R.string.look_remove_queue), Modifier.size(20.dp), tint = MusicPalette.textMuted)
                    }
                    Icon(MediaIcons.DragHandle, stringResource(R.string.look_move), tint = MusicPalette.textSecondary,
                        modifier = Modifier.size(40.dp).tvHandle(own = true).pointerInput(key) {
                            detectDragGestures(onDragStart = { dragged = key; dragBy = 0f }, onDragEnd = { dragged = null; dragBy = 0f },
                                onDragCancel = { dragged = null; dragBy = 0f }) { change, amount ->
                                change.consume()
                                dragBy += amount.y
                                val now = player.state.value
                                val from = queueKeys(now.queue).indexOf(key)
                                if (dragBy > rowHeight / 2f && from in now.index + 1 until now.queue.lastIndex) {
                                    player.moveUpcoming(from, from + 1)
                                    dragBy -= rowHeight
                                } else if (dragBy < -rowHeight / 2f && from > now.index + 1) {
                                    player.moveUpcoming(from, from - 1)
                                    dragBy += rowHeight
                                }
                            }
                        }.padding(9.dp))
                }
            }
        }
        if (state.index > 0) {
            item(key = "played") { QueueTitle(stringResource(R.string.look_already_played), null) }
            items(state.index, key = { keys[it] }) { i ->
                val song = state.queue[i]
                QueueRow(song, Modifier, faded = true, { player.jumpTo(i) }, { select(song) }) {
                    IconButton({ select(song) }, Modifier.size(40.dp)) {
                        Icon(MediaIcons.More, stringResource(R.string.music_lib_song_options), Modifier.size(20.dp), tint = MusicPalette.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTitle(title: String, sub: String?) {
    Column(Modifier.padding(top = 22.dp, bottom = 6.dp)) {
        Text(title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = MusicPalette.textMuted, fontSize = 13.sp)
    }
}

@Composable
private fun RowScope.QueueAction(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).then(if (hifi) Modifier.hifiKey(on) else Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) MusicPalette.accentSoft else MusicPalette.surface.copy(alpha = .6f)))
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (on) MusicPalette.accent else MusicPalette.text)
        Text(label, Modifier.padding(top = 4.dp), color = if (on) MusicPalette.accent else MusicPalette.textSecondary, fontSize = 12.sp,
            lineHeight = 15.sp, fontWeight = FontWeight.Medium, minLines = 2, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueRow(song: Song, modifier: Modifier, faded: Boolean, play: () -> Unit, menu: () -> Unit, end: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().then(if (hifi) Modifier.background(DisplayGround) else Modifier).combinedClickable(onClick = play, onLongClick = menu).padding(horizontal = if (hifi) 10.dp else 0.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        MusicArtwork(song.thumbnailUrl, Modifier.size(48.dp).graphicsLayer { alpha = if (faded) .6f else 1f }, cornerRadius = 8.dp, iconSize = 20.dp, artworkPx = 200)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, color = if (faded) MusicPalette.textSecondary else MusicPalette.text, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val guest = MusicPartyManager.addedBy(song.videoId)
            Text(listOfNotNull(song.artist, guest?.let { stringResource(R.string.look_added_by, it) }).joinToString(" · "),
                color = MusicPalette.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}
