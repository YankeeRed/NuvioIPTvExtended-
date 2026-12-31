/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.youtube

import com.nuvio.mobilemedia.filmEdges
import com.nuvio.mobilemedia.film
import com.nuvio.mobilemedia.KeepWatchingStrip
import com.nuvio.mobilemedia.HiFiHeading
import com.nuvio.mobilemedia.FilmStrip
import com.nuvio.mobilemedia.FilmRow
import com.nuvio.mobilemedia.FilmKey
import com.nuvio.mobilemedia.FilmBrown
import androidx.lifecycle.compose.currentStateAsState
import com.nuvio.mobilemedia.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage

/** The YouTube page: feeds, search and sign-in, laid out for touch. Playing hands off to Nuvio's own player. */
@Composable
internal fun FeedRows(
    state: YtUiState,
    previewsOn: Boolean,
    resolvePreview: suspend (YtItem) -> YtPlayable?,
    onItem: (YtItem, List<YtItem>) -> Unit,
    onMoreRow: (Int) -> Unit,
    /** The film look's Home: videos you didn't finish, and where "See all" goes. */
    keepWatching: List<YouTubeHistoryItem> = emptyList(),
    onKeep: (YouTubeHistoryItem) -> Unit = {},
    openFeed: ((YtTab) -> Unit)? = null,
) {
    val film = film
    // Search results after the first video, and your own lists, are small rows on film.
    val firstVideo = remember(state.rows) { state.rows.flatMap { it.items }.firstOrNull { it.kind == YtKind.VIDEO } }
    // The videos of all rows are one film: how many come before each row.
    val before = remember(state.rows) { state.rows.runningFold(0) { sum, row -> sum + if (row.items.size > 1 && row.items.all { it.isShorts }) 0 else row.items.size } }
    val keepIn = remember(state.rows) { state.rows.indexOfFirst { row -> row.items.any { !it.isShorts } } }
    var soundOn by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val screenActive = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val previewPlayer = rememberFeedPreviewPlayer(previewsOn && screenActive)
    val activeKey by rememberActivePreviewKey(
        enabled = previewsOn && screenActive,
        isScrolling = { gridState.isScrollInProgress },
        candidates = { gridState.previewCandidates() },
    )
    // One column on a phone, more on a tablet; each row's title spans the full width.
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 340.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.rows.forEachIndexed { rowIndex, row ->
            if (row.title.isNotBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h:$rowIndex") {
                    if (film) {
                        val shorts = openFeed != null && row.items.size > 1 && row.items.all { it.isShorts }
                        HiFiHeading(row.title, Modifier.padding(top = 14.dp, bottom = 8.dp), if (shorts) stringResource(R.string.film_see_all) else null) { openFeed?.invoke(YtTab.SHORTS) }
                    } else Text(
                        row.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                    )
                }
            }
            // A row of Shorts is a sideways shelf of tall cards, like the YouTube app (full-width 9:16 cards filled the screen).
            if (row.items.size > 1 && row.items.all { it.isShorts }) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "s:$rowIndex") {
                    ShortsShelf(row.items, row.canLoadMore, { onMoreRow(rowIndex) }) { onItem(it, row.items) }
                }
                return@forEachIndexed
            }
            itemsIndexed(row.items, key = { index, item -> "$VIDEO_KEY_PREFIX$rowIndex:$index:${item.videoId ?: item.title}" }) { index, item ->
                // Ask for the row's next page when you get near its end.
                if (row.canLoadMore && index >= row.items.size - 4) {
                    LaunchedEffect(row.items.size) { onMoreRow(rowIndex) }
                }
                if (film && state.search != null && item.kind != YtKind.CHANNEL && item !== firstVideo) {
                    val menu = LocalVideoMenu.current
                    FilmRow(item, onHold = { menu(item) }) { onItem(item, row.items) }
                    return@itemsIndexed
                }
                Column {
                    BigVideoCard(
                        item = item,
                        active = activeKey == "$VIDEO_KEY_PREFIX$rowIndex:$index:${item.videoId ?: item.title}",
                        resolvePreview = resolvePreview,
                        previewPlayer = previewPlayer,
                        soundOn = soundOn,
                        onSoundChange = { soundOn = it },
                        modifier = if (film && state.search != null) Modifier.padding(bottom = 8.dp) else Modifier,
                        frame = before[rowIndex] + index + 1,
                    ) { onItem(item, row.items) }
                    // After the first few videos: what you were watching.
                    if (film && keepWatching.isNotEmpty() && rowIndex == keepIn && index == minOf(1, row.items.lastIndex)) {
                        KeepWatchingStrip(keepWatching, openFeed?.let { open -> { open(YtTab.HISTORY) } }, onKeep)
                    }
                }
            }
        }
    }
}

/** The tablet look: each row scrolls sideways, with small cards. */
@Composable
internal fun FeedRowsClassic(state: YtUiState, onItem: (YtItem, List<YtItem>) -> Unit, onMoreRow: (Int) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(state.rows) { rowIndex, row ->
            Column {
                Text(row.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                val listState = rememberLazyListState()
                // Ask for the row's next page when you get near its end.
                LaunchedEffect(listState, row.canLoadMore, row.items.size) {
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                        .collect { last -> if (row.canLoadMore && last >= row.items.size - 4) onMoreRow(rowIndex) }
                }
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(row.items) { item ->
                        VideoCard(item, Modifier.width(260.dp)) { onItem(item, row.items) }
                    }
                }
            }
        }
    }
}

/** The tablet look for the long feeds: a grid of small cards. */
@Composable
internal fun FeedGridClassic(state: YtUiState, onItem: (YtItem) -> Unit, onMore: () -> Unit) {
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(com.nuvio.mobilemedia.videoColumns(
            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp,
            YouTubeSettings.posterColumns(androidx.compose.ui.platform.LocalContext.current))),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.grid) { item -> VideoCard(item, Modifier.fillMaxWidth()) { onItem(item) } }
        if (state.canLoadMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LaunchedEffect(state.grid.size) { onMore() }
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

@Composable
internal fun FeedGrid(
    state: YtUiState,
    previewsOn: Boolean,
    resolvePreview: suspend (YtItem) -> YtPlayable?,
    onItem: (YtItem) -> Unit,
    onMore: () -> Unit,
) {
    val film = film
    val firstVideo = remember(state.grid) { state.grid.firstOrNull { it.kind == YtKind.VIDEO } }
    // Search results after the first video, and your own lists, are small rows on film.
    val small = film && (state.search != null || (state.subTitle == null && (state.tab == YtTab.HISTORY || state.tab == YtTab.PLAYLISTS)))
    var soundOn by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val screenActive = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val previewPlayer = rememberFeedPreviewPlayer(previewsOn && screenActive)
    val activeKey by rememberActivePreviewKey(
        enabled = previewsOn && screenActive,
        isScrolling = { gridState.isScrollInProgress },
        candidates = { gridState.previewCandidates() },
    )
    // A page of Shorts (the Shorts search chip) gets tall cards two or more across, like the YouTube app.
    val allShorts = state.grid.isNotEmpty() && state.grid.all { it.isShorts }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (allShorts) 150.dp else 340.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (allShorts) 12.dp else 0.dp),
    ) {
        itemsIndexed(state.grid, key = { index, item -> "$VIDEO_KEY_PREFIX$index:${item.videoId ?: item.title}" }) { index, item ->
            if (allShorts) {
                VideoCard(item, Modifier.fillMaxWidth()) { onItem(item) }
                return@itemsIndexed
            }
            if (small && item.kind != YtKind.CHANNEL && (state.search == null || item !== firstVideo)) {
                val menu = LocalVideoMenu.current
                FilmRow(item, onHold = { menu(item) }) { onItem(item) }
                return@itemsIndexed
            }
            BigVideoCard(
                item = item,
                active = activeKey == "$VIDEO_KEY_PREFIX$index:${item.videoId ?: item.title}",
                resolvePreview = resolvePreview,
                previewPlayer = previewPlayer,
                soundOn = soundOn,
                onSoundChange = { soundOn = it },
                modifier = if (small) Modifier.padding(bottom = 8.dp) else Modifier,
                frame = index + 1,
            ) { onItem(item) }
        }
        if (state.canLoadMore) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "more") {
                LaunchedEffect(state.grid.size) { onMore() }
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

/** A sideways row of tall Shorts cards; asks for more as you near its end. */
@Composable
internal fun ShortsShelf(items: List<YtItem>, canLoadMore: Boolean, onMore: () -> Unit, onItem: (YtItem) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, canLoadMore, items.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (canLoadMore && last >= items.size - 4) onMore() }
    }
    if (film) {
        val menu = LocalVideoMenu.current
        FilmStrip(items, 116.dp, 196.dp, { it.videoId ?: it.title }, Modifier.padding(bottom = 10.dp), listState) { item ->
            Box(Modifier.width(116.dp).height(196.dp).clip(RoundedCornerShape(4.dp)).background(FilmKey)
                .combinedClickable(onClickLabel = item.title, onClick = { onItem(item) }, onLongClick = { menu(item) })) {
                AsyncImage(item.thumbnail, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        return
    }
    LazyRow(
        state = listState,
        modifier = Modifier.padding(bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.videoId ?: it.title }) { item ->
            VideoCard(item, Modifier.width(150.dp)) { onItem(item) }
        }
    }
}

@Composable
internal fun VideoCard(item: YtItem, modifier: Modifier, onClick: () -> Unit) {
    val menu = LocalVideoMenu.current
    val film = film
    val corner = RoundedCornerShape(if (film) 4.dp else 12.dp)
    Column(modifier.clip(corner).then(if (film) Modifier.background(FilmBrown).padding(6.dp) else Modifier).combinedClickable(onClick = onClick, onLongClick = { menu(item) })) {
        Box(Modifier.fillMaxWidth().then(if (film) Modifier.filmEdges(small = true).padding(vertical = 19.dp) else Modifier)
            .aspectRatio(if (item.isShorts) 9f / 16f else 16f / 9f).clip(corner).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(
                model = item.thumbnail,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            item.badge?.let {
                Text(
                    it,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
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
        Spacer(Modifier.height(6.dp))
        Row {
            Column(Modifier.weight(1f)) {
                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                item.author?.let {
                    Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            VideoMenuButton(item)
        }
    }
}
