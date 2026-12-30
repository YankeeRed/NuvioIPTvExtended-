/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.MediaChip
import com.nuvio.mobilemedia.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

@Composable
private fun time(ms: Long): String {
    val minutes = ms / 60_000L
    return when {
        minutes >= 60L -> stringResource(R.string.mstats_hours, (minutes / 60).toInt(), (minutes % 60).toInt())
        else -> stringResource(R.string.mstats_minutes, minutes.toInt())
    }
}

/** Your listening, like Last.fm's page: how much, which artists, songs and albums, when, and every play. */
@Composable
internal fun MusicStatsPage(
    log: List<MusicPlay>,
    onBack: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onOpenArtist: (id: String, name: String, cover: String?) -> Unit,
    onOpenAlbum: (id: String, title: String, artist: String, cover: String?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis(),
) {
    val plays = remember(log) { log.filterNot { it.skipped } }
    var range by rememberSaveable { mutableStateOf(StatsRange.WEEK) }
    var allSongs by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val stats by produceState<ListeningStats?>(null, plays, range) {
        value = withContext(Dispatchers.Default) { listeningStats(plays, range, now) }
    }
    val shown = stats
    val menu = LocalTrackMenu.current
    val recent = remember(plays) { plays.asReversed().filter { it.before == 0 }.take(50) }
    val dateFormat = LocalContext.current.let { context ->
        remember(context) { android.text.format.DateFormat.getMediumDateFormat(context) to android.text.format.DateFormat.getTimeFormat(context) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.mstats_clear_title)) },
        text = { Text(stringResource(R.string.mstats_clear_text)) },
        confirmButton = { TextButton({ asking = false; onClear() }) { Text(stringResource(R.string.mstats_clear)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.touch_action_cancel)) } },
    )

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(MusicPalette.accent.copy(alpha = 0.22f), Color.Transparent)))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.touch_action_back), tint = MusicPalette.text)
                    }
                    Text(stringResource(R.string.mstats_title), Modifier.weight(1f), color = MusicPalette.text, fontFamily = MusicDisplay,
                        fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    if (plays.isNotEmpty()) IconButton(onClick = { asking = true }) {
                        Icon(Icons.Default.DeleteOutline, stringResource(R.string.mstats_clear), tint = MusicPalette.textSecondary)
                    }
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)) {
                    items(StatsRange.entries) { MediaChip(stringResource(it.labelRes), it == range) { range = it; allSongs = false } }
                }
            }
        }
        if (shown == null) return@LazyColumn
        if (shown.plays == 0) item(key = "none") {
            Text(stringResource(if (plays.isEmpty()) R.string.mstats_empty else R.string.mstats_empty_range), Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                color = MusicPalette.textSecondary, fontSize = 15.sp)
        } else {
            item(key = "sum") { Summary(shown, range) }
            item(key = "bars") { Bars(shown.bars) }
            if (shown.artists.isNotEmpty()) {
                item(key = "artists") { Heading(stringResource(R.string.mstats_artists)) }
                item(key = "artist-row") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(shown.artists.take(15)) { i, artist ->
                            Column(Modifier.width(104.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpenArtist(artist.pageId.orEmpty(), artist.name, artist.art) },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                MusicArtwork(artist.art, Modifier.size(104.dp), cornerRadius = 52.dp, artworkPx = 360)
                                Text("${i + 1}. ${artist.name}", Modifier.padding(top = 8.dp), color = MusicPalette.text, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                Text(playCount(artist.plays), color = MusicPalette.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            if (shown.songs.isNotEmpty()) {
                item(key = "songs") { Heading(stringResource(R.string.mstats_songs)) }
                val list = shown.songs.take(if (allSongs) 50 else 5)
                val most = shown.songs.first().plays
                itemsIndexed(list, key = { _, song -> "song:" + song.song.videoId }) { i, song ->
                    RankRow(i + 1, song, most) { onPlay(shown.songs.take(50).map { it.song }, i) }
                }
                if (!allSongs && shown.songs.size > 5) item(key = "more") {
                    TextButton({ allSongs = true }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.mstats_more), color = MusicPalette.accent) }
                }
            }
            if (shown.albums.isNotEmpty()) {
                item(key = "albums") { Heading(stringResource(R.string.mstats_albums)) }
                item(key = "album-row") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(shown.albums.take(15)) { album ->
                            Column(Modifier.width(124.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = album.pageId != null) {
                                onOpenAlbum(album.pageId.orEmpty(), album.name, album.by, album.art)
                            }) {
                                MusicArtwork(album.art, Modifier.size(124.dp), cornerRadius = 12.dp, artworkPx = 360)
                                Text(album.name, Modifier.padding(top = 8.dp), color = MusicPalette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(playCount(album.plays), color = MusicPalette.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item(key = "recent") { Heading(stringResource(R.string.mstats_recent)) }
            itemsIndexed(recent, key = { _, play -> "at:${play.at}:${play.id}" }) { i, play ->
                Line(play.art, play.title, play.artist, dateFormat.let { (day, clock) ->
                    val at = Date(play.at)
                    if (now - play.at < 20 * 3_600_000L) clock.format(at) else day.format(at)
                }, onLong = { menu(play.toSong()) }) { onPlay(recent.map { it.toSong() }, i) }
            }
        }
    }
}

@Composable
private fun playCount(plays: Int) = pluralStringResource(R.plurals.mstats_plays, plays, plays)

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 10.dp), color = MusicPalette.text,
    fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Summary(stats: ListeningStats, range: StatsRange) {
    val card = Modifier.clip(RoundedCornerShape(18.dp)).background(MusicPalette.surfaceRaised.copy(alpha = 0.6f))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(card.fillMaxWidth().padding(18.dp)) {
            Text(time(stats.ms), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.mstats_listened), color = MusicPalette.textSecondary, fontSize = 15.sp)
            val before = stats.msBefore
            if (before != null && before >= 60_000L) {
                val percent = ((stats.ms - before) * 100 / before).toInt()
                Text(when {
                    percent > 0 -> stringResource(R.string.mstats_up, percent, range.days.toInt())
                    percent < 0 -> stringResource(R.string.mstats_down, -percent, range.days.toInt())
                    else -> stringResource(R.string.mstats_same, range.days.toInt())
                }, Modifier.padding(top = 6.dp), color = MusicPalette.text, fontSize = 14.sp)
            }
            if (stats.counted) Text(stringResource(R.string.mstats_counted), Modifier.padding(top = 6.dp), color = MusicPalette.textSecondary, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(stats.plays to R.string.mstats_tile_plays, stats.songCount to R.string.mstats_tile_songs, stats.artistCount to R.string.mstats_tile_artists).forEach { (n, label) ->
                Column(card.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("%,d".format(n), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(stringResource(label), color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        val facts = listOfNotNull(
            stats.streak.takeIf { it >= 2 }?.let { stringResource(R.string.mstats_streak, it) },
            stats.hour?.let { stringResource(R.string.mstats_hour, hourName(it)) },
            stats.newArtists.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.mstats_new_artists, it, it) },
        )
        if (facts.isNotEmpty()) Text(facts.joinToString("  •  "), color = MusicPalette.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun hourName(hour: Int): String {
    val twentyFour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(if (twentyFour) "HH:mm" else "h a", Locale.getDefault()))
}

/** Listening per day or month. Tap a bar for its numbers. */
@Composable
private fun Bars(bars: List<StatsBar>) {
    val most = bars.maxOfOrNull { it.ms } ?: 0L
    if (most <= 0L) return
    var picked by remember(bars) { mutableIntStateOf(bars.indexOfLast { it.ms > 0L }) }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 22.dp)) {
        bars.getOrNull(picked)?.let { bar ->
            Text(barName(bar) + "  •  " + time(bar.ms) + "  •  " + playCount(bar.plays), color = MusicPalette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(132.dp), horizontalArrangement = Arrangement.spacedBy(if (bars.size > 12) 2.dp else 6.dp)) {
            bars.forEachIndexed { i, bar ->
                val label = barName(bar) + ", " + time(bar.ms)
                Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = label }
                    .clickable(remember { MutableInteractionSource() }, null) { picked = i }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight((bar.ms.toFloat() / most).coerceAtLeast(0.015f))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(MusicPalette.accent.copy(alpha = if (i == picked) 1f else if (bar.ms > 0L) 0.45f else 0.18f)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            // Every bar has its name while there's room; a month of days shows its ends.
            if (bars.size <= 12) bars.forEach { bar ->
                Text(if (bar.month) bar.from.month.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())
                    else bar.from.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    Modifier.weight(1f), color = MusicPalette.textSecondary, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
            } else {
                Text(barName(bars.first()), Modifier.weight(1f), color = MusicPalette.textSecondary, fontSize = 12.sp)
                Text(barName(bars.last()), color = MusicPalette.textSecondary, fontSize = 12.sp)
            }
        }
    }
}

private fun barName(bar: StatsBar): String = bar.from.name(if (bar.month) "MMMM yyyy" else "EEE d MMM")
private fun LocalDate.name(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

@Composable
private fun RankRow(place: Int, item: RankedMusic, most: Int, onClick: () -> Unit) {
    val menu = LocalTrackMenu.current
    Row(Modifier.fillMaxWidth().press(onClick) { menu(item.song) }.padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$place", Modifier.width(26.dp), color = MusicPalette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        MusicArtwork(item.art, Modifier.size(50.dp), cornerRadius = 8.dp, artworkPx = 200)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.name, color = MusicPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.by, color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = 5.dp).fillMaxWidth(item.plays.toFloat() / most.coerceAtLeast(1)).height(3.dp).clip(RoundedCornerShape(2.dp))
                .background(MusicPalette.accent.copy(alpha = 0.7f)))
        }
        Text(playCount(item.plays), color = MusicPalette.textSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun Line(art: String?, title: String, sub: String, end: String, onLong: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick, onLong).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        MusicArtwork(art, Modifier.size(44.dp), cornerRadius = 8.dp, artworkPx = 200)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = MusicPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(end, color = MusicPalette.textSecondary, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.press(onClick: () -> Unit, onLong: () -> Unit) = combinedClickable(onClick = onClick, onLongClick = onLong)
