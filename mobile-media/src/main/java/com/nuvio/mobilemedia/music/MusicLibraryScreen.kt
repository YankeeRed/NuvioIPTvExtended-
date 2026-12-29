/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.music

import com.nuvio.mobilemedia.R

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.music.bitchord.data.model.Song
import androidx.compose.ui.res.stringResource

@Composable
internal fun LibraryActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (focused) Color.White else MusicPalette.surfaceRaised)
            .border(
                2.dp,
                if (focused) Color.White else MusicPalette.border,
                RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (focused) MusicPalette.background else MusicPalette.text,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (focused) MusicPalette.background else MusicPalette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** One of your own playlists: its covers, what you can do with it, then the songs (⋮ on a song has Remove). */
@Composable
internal fun MusicLocalPlaylistScreen(
    playlist: StoredPlaylist,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val playback by MusicPlayer.state.collectAsState()
    val songs = remember(playlist.songs) { playlist.songs.map { it.toSong() } }
    val downloads by MusicDownloads.state.collectAsState()
    val folders by MusicDownloads.songFiles.collections.collectAsState()
    val folder = musicFolder("local:" + playlist.id, playlist.name)
    val progress = remember(songs, downloads, folders, folder) {
        collectionProgress(songs, false, downloads, folder, folders)
    }
    val round = RoundedCornerShape(50)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item(key = "local-playlist-header") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeaderIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.touch_action_back), onClick = onBack)
                    Spacer(Modifier.weight(1f))
                    HeaderIcon(Icons.Default.Edit, stringResource(R.string.look_rename), onClick = onRename)
                    Spacer(Modifier.size(10.dp))
                    HeaderIcon(Icons.Default.Delete, stringResource(R.string.touch_music_ui_delete_playlist), onClick = onDelete)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlaylistCover(songs.mapNotNull { it.thumbnailUrl }.distinct(), 124.dp)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(
                            text = playlist.name,
                            color = MusicPalette.text,
                            fontFamily = MusicDisplay,
                            fontSize = 24.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = androidx.compose.ui.res.pluralStringResource(R.plurals.music_share_track_count, songs.size, songs.size),
                            color = MusicPalette.textMuted,
                            fontSize = 14.sp
                        )
                    }
                }
                if (songs.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.weight(1f).clip(round).background(MusicPalette.accent).clickable { onPlay(0) }.padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val on = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary
                            Icon(Icons.Default.PlayArrow, null, tint = on, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.touch_action_play), Modifier.padding(start = 6.dp), color = on, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        if (progress.total > 0) {
                            val done = !progress.canQueue && progress.completed == progress.total
                            Row(
                                Modifier.weight(1f).clip(round).background(MusicPalette.surfaceRaised)
                                    .clickable(enabled = progress.canQueue) { MusicDownloads.downloadAll(songs, collection = folder) }
                                    .padding(vertical = 13.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val tint = if (done) MusicPalette.accent else MusicPalette.text
                                Icon(if (done) Icons.Default.DownloadDone else Icons.Default.Download, null, tint = tint, modifier = Modifier.size(20.dp))
                                Text(
                                    when {
                                        progress.canQueue -> stringResource(R.string.music_lib_download_all)
                                        done -> stringResource(R.string.music_dl_downloaded)
                                        progress.paused -> stringResource(R.string.music_dl_paused)
                                        else -> stringResource(R.string.music_dl_downloading_pct, (progress.fraction * 100).toInt())
                                    },
                                    Modifier.padding(start = 6.dp), color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
        if (songs.isEmpty()) {
            item(key = "local-playlist-empty") {
                MusicEmptyState(
                    title = stringResource(R.string.touch_music_ui_no_songs_yet),
                    message = stringResource(R.string.touch_music_ui_add_songs_from_now_playing_playlist),
                    modifier = Modifier.fillMaxWidth().height(280.dp)
                )
            }
        } else {
            itemsIndexed(
                items = songs,
                key = { index, song -> "${song.videoId}#$index" }
            ) { index, song ->
                MusicTrackRow(
                    song = song,
                    index = index,
                    isCurrent = playback.song?.videoId == song.videoId,
                    isPlaying = playback.isPlaying && playback.song?.videoId == song.videoId,
                    onClick = { onPlay(index) },
                    compact = true,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun HeaderIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(MusicPalette.surfaceRaised).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = MusicPalette.text, modifier = Modifier.size(20.dp)) }
}

/** The covers of the first four songs in a square, or one cover when there are fewer. */
@Composable
private fun PlaylistCover(covers: List<String>, size: Dp) {
    if (covers.size < 4) {
        MusicArtwork(covers.firstOrNull(), Modifier.size(size), cornerRadius = 16.dp, artworkPx = 480)
        return
    }
    Column(Modifier.size(size).clip(RoundedCornerShape(16.dp))) {
        covers.take(4).chunked(2).forEach { pair ->
            Row { pair.forEach { MusicArtwork(it, Modifier.size(size / 2), cornerRadius = 0.dp, artworkPx = 240) } }
        }
    }
}

internal fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1000 && index < units.lastIndex) {
        value /= 1000.0
        index++
    }
    return if (index <= 1) {
        String.format(java.util.Locale.US, "%.0f %s", value, units[index])
    } else {
        String.format(java.util.Locale.US, "%.1f %s", value, units[index])
    }
}
