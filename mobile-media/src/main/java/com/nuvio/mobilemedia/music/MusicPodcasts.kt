/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.nuvio.mobilemedia.R

/** "1 hr 5 min", "43 min". */
@Composable
internal fun episodeLength(ms: Long): String {
    val minutes = ((ms + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    return if (minutes >= 60) stringResource(R.string.mpod_hours, minutes / 60, minutes % 60) else stringResource(R.string.mpod_minutes, minutes)
}

/** A podcast episode: its picture, name, and how much of it is left. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeRow(
    song: Song, place: EpisodePlace?, current: Boolean, playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, showName: Boolean = false,
) {
    val menu = LocalTrackMenu.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (current) MusicPalette.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = { menu(song) }).padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            MusicArtwork(song.thumbnailUrl, Modifier.fillMaxSize(), cornerRadius = 10.dp, iconSize = 22.dp, artworkPx = 240)
            Box(Modifier.size(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Default.GraphicEq else Icons.Default.PlayArrow, null, Modifier.size(18.dp), tint = androidx.compose.ui.graphics.Color.White)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(song.title, color = if (current) MusicPalette.accent else MusicPalette.text, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val length = song.durationMillis()
            val state = when {
                place?.done == true -> stringResource(R.string.mpod_heard)
                place != null && place.durationMs > 0L -> stringResource(R.string.mpod_left, episodeLength(place.leftMs))
                length > 0L -> episodeLength(length)
                else -> ""
            }
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (place?.done == true) Icon(Icons.Default.Check, null, Modifier.padding(end = 4.dp).size(14.dp), tint = MusicPalette.accent)
                Text(listOf(if (showName) song.artist else "", state).filter { it.isNotBlank() }.joinToString(" · "), color = MusicPalette.textSecondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (place != null && !place.done && place.durationMs > 0L) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(MusicPalette.surfaceRaised)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(place.fraction.coerceAtLeast(0.02f)).background(MusicPalette.accent))
            }
        }
        IconButton(onClick = { menu(song) }, modifier = Modifier.size(40.dp)) {
            Icon(com.nuvio.mobilemedia.MediaIcons.More, stringResource(R.string.music_lib_song_options), Modifier.size(20.dp), tint = MusicPalette.textSecondary)
        }
    }
}
