/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.nuvio.mobilemedia.hifi
import com.nuvio.mobilemedia.ampPanel
import com.nuvio.mobilemedia.HiFiHeading
import com.nuvio.mobilemedia.HiFiBlue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.WatchTarget
import com.nuvio.mobilemedia.R

/** What an artist's page says next to its songs and shelves. */
data class ArtistDetails(
    /** "6.5M monthly audience", in YouTube Music's own words. */
    val listeners: String = "",
    val subscribers: String = "",
    /** The playlist with all of the artist's songs; the page itself lists only the most played ones. */
    val allSongsId: String? = null,
    /** All songs are in the page's list, not only the most played ones. */
    val allSongsLoaded: Boolean = false,
    val radio: WatchTarget? = null,
    /** Titles of the shelves shown in full. */
    val openShelves: Set<String> = emptySet(),
    val loadingShelf: String? = null,
)

/** What can be done on an artist's page, besides opening things. */
internal class ArtistActions(
    val onAllSongs: () -> Unit = {},
    val onShelf: (HomeShelf) -> Unit = {},
    val onPlayYours: () -> Unit = {},
    val onOpenYours: () -> Unit = {},
    /** From an album to the page of who made it. */
    val onArtist: ((Song) -> Unit)? = null,
)

private val yearText = Regex("""\b(19|20)\d{2}\b""")

private fun ShelfItem.isRelease() = browseId?.startsWith("MPRE") == true
private fun HomeShelf.isReleases() = items.isNotEmpty() && items.all { it.isRelease() }
private fun HomeShelf.isArtists() = items.isNotEmpty() && items.all { it.browseId?.startsWith("UC") == true }

/** The newest album or single. Albums come first, so an album wins from a single of the same year. */
internal fun latestRelease(sections: List<HomeShelf>): ShelfItem? = sections.filter { it.isReleases() }.flatMap { it.items }
    .mapNotNull { item -> yearText.findAll(item.subtitle).lastOrNull()?.value?.toInt()?.let { item to it } }
    .maxByOrNull { it.second }?.first

/** Wide picture with the name on it. */
@Composable
internal fun ArtistHero(state: MusicDetailState, compact: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(if (compact) 340.dp else 400.dp)) {
        MusicArtwork(state.thumbnailUrl, Modifier.fillMaxSize(), cornerRadius = 0.dp, iconSize = 72.dp, artworkPx = 1080)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to MusicPalette.background.copy(alpha = 0.55f), 0.25f to Color.Transparent,
            0.5f to MusicPalette.background.copy(alpha = 0.15f), 0.8f to MusicPalette.background.copy(alpha = 0.8f), 1f to MusicPalette.background,
        )))
        RoundBack(onBack, Modifier.padding(16.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = if (compact) 16.dp else 26.dp).padding(bottom = 8.dp)) {
            Text(
                state.title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = if (compact) 38.sp else 52.sp,
                lineHeight = if (compact) 42.sp else 56.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val facts = listOfNotNull(state.artist?.listeners, state.artist?.subscribers).filter { it.isNotBlank() }
            if (facts.isNotEmpty()) Text(
                facts.joinToString("  ·  "), Modifier.padding(top = 4.dp), color = MusicPalette.text.copy(alpha = 0.8f),
                fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun RoundBack(onBack: () -> Unit, modifier: Modifier = Modifier) {
    if (hifi) return IconButton(onBack, modifier.size(44.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.touch_action_back), Modifier.size(24.dp), MusicPalette.text) }
    Box(
        modifier.size(44.dp).clip(CircleShape).background(MusicPalette.background.copy(alpha = 0.6f)).clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.touch_action_back), Modifier.size(22.dp), MusicPalette.text)
    }
}

/** Everything under the buttons: newest release, albums, the most played songs, the other shelves and the story. */
internal fun LazyListScope.artistContent(
    state: MusicDetailState,
    yours: List<Song>,
    compact: Boolean,
    playingId: String?,
    playing: Boolean,
    actions: ArtistActions,
    onPlay: (Int) -> Unit,
    onOpen: (HomeShelf, Int) -> Unit,
) {
    val side = if (compact) 16.dp else 26.dp
    val details = state.artist ?: ArtistDetails()
    latestRelease(state.sections)?.let { item ->
        item(key = "artist-latest") {
            LatestRelease(item, Modifier.padding(horizontal = side).padding(bottom = 8.dp)) { onOpen(HomeShelf(item.title, listOf(item)), 0) }
        }
    }
    yourSongs(state, yours, compact, actions)
    val albums = state.sections.firstOrNull { it.isReleases() }
    if (albums != null) shelf(albums, details, side, compact, actions, onOpen)
    if (state.songs.isNotEmpty()) {
        item(key = "artist-songs-title") {
            SectionTitle(
                stringResource(R.string.music_artist_popular), Modifier.padding(horizontal = side).padding(top = 8.dp),
                stringResource(R.string.music_artist_all_songs).takeIf { details.allSongsId != null }, onAction = actions.onAllSongs,
            )
        }
        itemsIndexed(state.songs.take(POPULAR), key = { index, song -> "${song.videoId}#$index" }) { index, song ->
            MusicTrackRow(
                song = song, index = index, isCurrent = playingId == song.videoId, isPlaying = playing && playingId == song.videoId, last = index == minOf(POPULAR, state.songs.size) - 1,
                onClick = { onPlay(index) }, compact = compact, modifier = Modifier.padding(horizontal = if (compact) 12.dp else 26.dp),
            )
        }
    }
    state.sections.filter { it !== albums }.forEach { shelf(it, details, side, compact, actions, onOpen) }
    if (state.description.isNotBlank()) item(key = "artist-about") {
        AboutArtist(state, details, Modifier.padding(horizontal = side).padding(top = 16.dp))
    }
}

/** The way to the songs you keep by this artist. They work without the artist's page too. */
internal fun LazyListScope.yourSongs(state: MusicDetailState, yours: List<Song>, compact: Boolean, actions: ArtistActions) {
    if (yours.isNotEmpty()) item(key = "artist-yours") {
        YourSongs(yours, state.title, Modifier.padding(horizontal = if (compact) 16.dp else 26.dp).padding(bottom = 8.dp), actions)
    }
}

private const val POPULAR = 5

private fun LazyListScope.shelf(
    shelf: HomeShelf,
    details: ArtistDetails,
    side: androidx.compose.ui.unit.Dp,
    compact: Boolean,
    actions: ArtistActions,
    onOpen: (HomeShelf, Int) -> Unit,
) {
    val open = shelf.title in details.openShelves
    val more = shelf.moreBrowseId != null || shelf.items.size > 2
    item(key = "shelf:${shelf.title}") {
        Column(Modifier.padding(top = 12.dp)) {
            SectionTitle(
                shelf.title, Modifier.padding(horizontal = side),
                stringResource(if (open) R.string.music_artist_less else R.string.music_artist_show_all).takeIf { more },
                busy = details.loadingShelf == shelf.title,
            ) { actions.onShelf(shelf) }
            if (!open) LazyRow(
                contentPadding = PaddingValues(horizontal = side - 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(shelf.items, key = { index, item -> "${item.videoId ?: item.browseId ?: item.title}#$index" }) { index, item ->
                    if (shelf.isArtists()) ArtistBubble(item) { onOpen(shelf, index) }
                    else MusicCard(item, if (item.isVideo) Modifier.width(232.dp) else Modifier.width(166.dp)) { onOpen(shelf, index) }
                }
            }
        }
    }
    if (!open) return
    val columns = if (compact) 2 else 4
    val rows = shelf.items.withIndex().chunked(columns)
    itemsIndexed(rows, key = { index, _ -> "shelf:${shelf.title}#$index" }) { _, row ->
        Row(Modifier.padding(horizontal = side - 6.dp)) {
            row.forEach { (index, item) -> MusicCard(item, Modifier.weight(1f)) { onOpen(shelf, index) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, busy: Boolean = false, onAction: () -> Unit) {
    if (hifi && !busy) return HiFiHeading(text, modifier.heightIn(min = 48.dp), action, onAction)
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, Modifier.weight(1f), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 21.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = MusicPalette.accent, strokeWidth = 2.dp)
        else if (action != null) TextButton(onAction) { Text(action, color = MusicPalette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun LatestRelease(item: ShelfItem, modifier: Modifier, onOpen: () -> Unit) {
    if (hifi) return Column(modifier) {
        HiFiHeading(stringResource(R.string.music_artist_latest), Modifier.heightIn(min = 44.dp))
        Row(Modifier.fillMaxWidth().ampPanel().clickable(onClick = onOpen).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SleeveAndRecord(item.thumbnailUrl, 98.dp, out = .38f)
            Column(Modifier.weight(1f)) {
                Text(item.title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.subtitle.withoutMusicServiceBrand(), Modifier.padding(top = 3.dp), color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.PlayArrow, null, Modifier.size(30.dp), HiFiBlue)
        }
    }
    val (first, second) = musicAuroraColors(item.thumbnailUrl)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MusicPalette.surfaceRaised)
            .background(Brush.linearGradient(listOf(first.copy(alpha = 0.34f), second.copy(alpha = 0.10f)))).clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MusicArtwork(item.thumbnailUrl, Modifier.size(104.dp), cornerRadius = 12.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.music_artist_latest), color = MusicPalette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                item.title, Modifier.padding(top = 4.dp), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 20.sp, lineHeight = 24.sp,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(item.subtitle.withoutMusicServiceBrand(), Modifier.padding(top = 2.dp), color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun YourSongs(songs: List<Song>, artist: String, modifier: Modifier, actions: ArtistActions) {
    Row(
        modifier.fillMaxWidth().then(if (hifi) Modifier.ampPanel() else Modifier.clip(RoundedCornerShape(16.dp)).background(MusicPalette.surfaceRaised)).clickable(onClick = actions.onOpenYours)
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Default.LibraryMusic, null, Modifier.size(20.dp), MusicPalette.accent)
        Text(
            pluralStringResource(R.plurals.music_artist_yours, songs.size, songs.size, artist), Modifier.weight(1f),
            color = MusicPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        IconButton(actions.onPlayYours) {
            Icon(Icons.Default.PlayArrow, stringResource(R.string.music_artist_play_yours), Modifier.size(24.dp), MusicPalette.text)
        }
    }
}

@Composable
private fun ArtistBubble(item: ShelfItem, onOpen: () -> Unit) {
    if (hifi) return HiFiArtist(item.title, item.thumbnailUrl, Modifier.width(128.dp), onOpen)
    Column(Modifier.width(128.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MusicArtwork(item.thumbnailUrl, Modifier.size(112.dp), cornerRadius = 56.dp)
        Text(
            item.title, Modifier.padding(top = 8.dp), color = MusicPalette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AboutArtist(state: MusicDetailState, details: ArtistDetails, modifier: Modifier) {
    var open by rememberSaveable(state.browseId) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().then(if (hifi) Modifier.ampPanel() else Modifier.clip(RoundedCornerShape(20.dp)).background(MusicPalette.surfaceRaised)).clickable { open = !open }) {
        MusicArtwork(state.thumbnailUrl, Modifier.fillMaxWidth().height(180.dp), cornerRadius = 0.dp, artworkPx = 1080)
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.music_artist_about, state.title), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            listOf(details.listeners, details.subscribers).filter { it.isNotBlank() }.forEach {
                Text(it, Modifier.padding(top = 4.dp), color = MusicPalette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                state.description, Modifier.padding(top = 10.dp), color = MusicPalette.textSecondary, fontSize = 14.sp, lineHeight = 21.sp,
                maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(if (open) R.string.music_artist_less else R.string.music_artist_more), Modifier.padding(top = 10.dp),
                color = MusicPalette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
