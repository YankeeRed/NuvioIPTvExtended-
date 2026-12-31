/*
 * Adapted from Nuvio One M (zoga2o3-ops/Nuvio-One-M, 4039fe24).
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia.music

import com.nuvio.mobilemedia.hifi
import com.nuvio.mobilemedia.HiFiLed
import com.nuvio.mobilemedia.HiFiKey
import com.nuvio.mobilemedia.R

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.MediaIcons
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.roundToInt
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

@Composable
internal fun MusicDetailScreen(
    state: MusicDetailState,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onRetry: () -> Unit,
    onShelfItemClick: (HomeShelf, Int) -> Unit,
    onLoadMore: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    onShuffle: () -> Unit = {},
    onMix: () -> Unit = {},
    /** The songs you keep by the artist this page is about. */
    yours: List<Song> = emptyList(),
    artistActions: ArtistActions = ArtistActions(),
) {
    val playback by MusicPlayer.state.collectAsState()
    val downloads by MusicDownloads.state.collectAsState()
    val episodes by MusicEpisodes.places.collectAsState()
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, state.songs.size) {
        if (nearEnd) onLoadMore()
    }
    val playFocus = remember { FocusRequester() }
    val firstTrackFocus = remember { FocusRequester() }
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val folders by MusicDownloads.songFiles.collections.collectAsState()
    val progress = remember(state, downloads, folders) {
        collectionProgress(state.songs, !state.continuation.isNullOrBlank() || state.artist?.let { it.allSongsId != null && !it.allSongsLoaded } == true, downloads,
            musicFolder(state.browseId, state.title), folders)
    }
    LaunchedEffect(state.browseId, state.loading) {
        if (!compact && !state.loading && state.songs.isNotEmpty()) {
            runCatching { playFocus.requestFocus() }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (hifi) 0.dp else if (compact) 4.dp else 8.dp)
    ) {
        item(key = "detail-header") {
            MusicDetailHeader(
                state = state,
                playFocus = playFocus,
                firstTrackFocus = firstTrackFocus,
                compact = compact,
                progress = progress,
                onBack = onBack,
                onPlay = { onPlay(0) },
                onDownload = onDownload,
                onShuffle = onShuffle,
                onMix = onMix,
                onArtist = artistActions.onArtist,
            )
        }
        when {
            state.loading -> item(key = "detail-loading") {
                MusicLoading(Modifier.fillMaxWidth().height(240.dp))
            }
            state.error != null -> {
                if (state.type == BrowseType.ARTIST) yourSongs(state, yours, compact, artistActions)
                item(key = "detail-error") {
                    MusicErrorState(
                        message = state.error,
                        onRetry = onRetry,
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    )
                }
            }
            state.type == BrowseType.ARTIST && (state.songs.isNotEmpty() || state.sections.isNotEmpty()) -> artistContent(
                state, yours, compact, playback.song?.videoId, playback.isPlaying, artistActions, onPlay, onShelfItemClick,
            )
            state.songs.isEmpty() -> item(key = "detail-empty") {
                MusicEmptyState(
                    title = stringResource(R.string.touch_music_ui_nothing_to_play),
                    message = stringResource(R.string.touch_music_ui_this_page_didn_t_list_any_tracks),
                    modifier = Modifier.fillMaxWidth().height(300.dp)
                )
            }
            else -> {
                itemsIndexed(
                    items = state.songs,
                    key = { index, song -> "${song.videoId}#$index" }
                ) { index, song ->
                    if (state.type == BrowseType.PODCAST) EpisodeRow(
                        song, episodes[song.videoId], playback.song?.videoId == song.videoId, playback.isPlaying && playback.song?.videoId == song.videoId,
                        onClick = { onPlay(index) }, modifier = Modifier.padding(horizontal = if (compact) 10.dp else 26.dp),
                    ) else MusicTrackRow(
                        song = song,
                        index = index,
                        isCurrent = playback.song?.videoId == song.videoId,
                        isPlaying = playback.isPlaying && playback.song?.videoId == song.videoId,
                        onClick = { onPlay(index) },
                        compact = compact,
                        // An album's songs all have the cover at the top of the page.
                        showArtwork = state.type != BrowseType.ALBUM,
                        last = index == state.songs.lastIndex && !state.loadingMore,
                        modifier = Modifier
                            .padding(horizontal = if (compact) 12.dp else 26.dp)
                            .then(
                                if (index == 0) Modifier.focusRequester(firstTrackFocus)
                                else Modifier
                            )
                    )
                }
                if (state.loadingMore) {
                    item(key = "detail-more") {
                        Box(
                            Modifier.fillMaxWidth().padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = MusicPalette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                if (state.sections.isNotEmpty()) {
                    item(key = "detail-sections") {
                        Spacer(Modifier.height(if (compact) 10.dp else 18.dp))
                    }
                    itemsIndexed(
                        items = state.sections,
                        key = { index, shelf -> "s:${shelf.title}#$index" }
                    ) { _, shelf ->
                        MusicShelfRow(
                            shelf = shelf,
                            onItemClick = { _, index -> onShelfItemClick(shelf, index) },
                            compact = compact,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicDetailHeader(
    state: MusicDetailState,
    playFocus: FocusRequester,
    firstTrackFocus: FocusRequester,
    compact: Boolean,
    progress: CollectionProgress,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onShuffle: () -> Unit,
    onMix: () -> Unit,
    onArtist: ((Song) -> Unit)?,
) {
    val side = if (compact) 16.dp else 26.dp
    val actions: @Composable () -> Unit = {
        MusicDetailActions(state, compact, progress, playFocus, firstTrackFocus, onPlay, onDownload, onShuffle, onMix)
    }
    if (state.type == BrowseType.ARTIST) {
        Column(Modifier.fillMaxWidth()) {
            ArtistHero(state, compact, onBack)
            Column(Modifier.padding(horizontal = side).padding(top = 8.dp, bottom = 12.dp)) {
                actions()
                DownloadProblem(state)
            }
        }
        return
    }
    if (hifi) return Box(Modifier.fillMaxWidth().playerBackdrop(rememberCoverColor(state.thumbnailUrl))) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, MusicPalette.background))))
        if (compact) Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 14.dp)) {
            RoundBack(onBack, Modifier.padding(top = 10.dp))
            SleeveAndRecord(state.thumbnailUrl, 216.dp, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp), out = .3f, artworkPx = 1080)
            Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 14.dp)) { DetailWords(state, TextAlign.Start, 30, onArtist) }
            actions()
            DownloadProblem(state)
        } else Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 26.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            RoundBack(onBack)
            SleeveAndRecord(state.thumbnailUrl, 220.dp, out = .3f, artworkPx = 1080)
            Column(Modifier.weight(1f)) { DetailWords(state, TextAlign.Start, 38, onArtist); Spacer(Modifier.height(20.dp)); actions(); DownloadProblem(state) }
        }
    }
    Box(Modifier.fillMaxWidth()) {
        // The cover, large and soft, behind everything.
        MusicArtwork(state.thumbnailUrl, Modifier.matchParentSize().alpha(0.5f).blur(48.dp), cornerRadius = 0.dp, iconSize = 0.dp)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(MusicPalette.background.copy(alpha = 0.25f), MusicPalette.background))))
        RoundBack(onBack, Modifier.padding(16.dp))
        if (compact) {
            Column(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 20.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MusicArtwork(state.thumbnailUrl, Modifier.size(224.dp).shadow(24.dp, RoundedCornerShape(18.dp)), cornerRadius = 18.dp, iconSize = 54.dp, artworkPx = 1080)
                Spacer(Modifier.height(18.dp))
                DetailWords(state, TextAlign.Center, 26, onArtist)
                Spacer(Modifier.height(16.dp))
                actions()
                DownloadProblem(state)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 72.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.dp),
            ) {
                MusicArtwork(state.thumbnailUrl, Modifier.size(236.dp), cornerRadius = 18.dp, iconSize = 54.dp, artworkPx = 1080)
                Column(Modifier.weight(1f)) {
                    DetailWords(state, TextAlign.Start, 40, onArtist)
                    Spacer(Modifier.height(22.dp))
                    actions()
                    DownloadProblem(state)
                }
            }
        }
    }
}

@Composable
private fun DownloadProblem(state: MusicDetailState) {
    state.downloadError?.let { Text(it, color = MusicPalette.textSecondary, modifier = Modifier.padding(top = 8.dp)) }
}

/** Name, maker, number of songs and what YouTube Music tells about it. */
@Composable
private fun DetailWords(state: MusicDetailState, align: TextAlign, size: Int, onArtist: ((Song) -> Unit)?) {
    var open by remember(state.browseId) { mutableStateOf(false) }
    Text(
        state.title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = size.sp, lineHeight = (size + 5).sp,
        fontWeight = FontWeight.Bold, textAlign = align, maxLines = 3, overflow = TextOverflow.Ellipsis,
    )
    val kind = when (state.type) {
        BrowseType.ALBUM -> stringResource(R.string.touch_music_ui_album)
        BrowseType.PLAYLIST -> stringResource(R.string.touch_music_ui_playlist)
        BrowseType.PODCAST -> stringResource(R.string.mpod_podcast)
        else -> ""
    }
    val words = state.subtitle.withoutMusicServiceBrand()
    val line = if (words.contains(kind, ignoreCase = true)) words else listOf(kind, words).filter { it.isNotBlank() }.joinToString(" • ")
    if (line.isNotBlank()) Text(
        line, Modifier.padding(top = 6.dp), color = MusicPalette.text.copy(alpha = 0.8f), fontSize = 15.sp, textAlign = align,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    val maker = remember(state.type, state.songs) { if (state.type == BrowseType.ALBUM) albumArtist(state.songs) else null }
    if (maker != null && onArtist != null) Text(
        stringResource(R.string.music_album_artist, leadArtist(maker)),
        Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).clickable { onArtist(maker) }.padding(vertical = 8.dp),
        color = MusicPalette.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (state.songs.isNotEmpty()) Text(
        pluralStringResource(if (state.type == BrowseType.PODCAST) R.plurals.mpod_episodes else R.plurals.music_share_track_count, state.songs.size, state.songs.size) + if (state.continuation.isNullOrBlank()) "" else "+",
        Modifier.padding(top = 4.dp), color = MusicPalette.textSecondary, fontSize = 13.sp,
    )
    if (state.description.isNotBlank()) Text(
        state.description, Modifier.padding(top = 10.dp).clickable { open = !open }, color = MusicPalette.textSecondary, fontSize = 13.sp,
        lineHeight = 19.sp, textAlign = align, maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MusicDetailActions(
    state: MusicDetailState,
    compact: Boolean,
    progress: CollectionProgress,
    playFocus: FocusRequester,
    firstTrackFocus: FocusRequester,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onShuffle: () -> Unit,
    onMix: () -> Unit,
) {
    val allDownloaded = progress.total > 0 && !progress.canQueue && progress.completed == progress.total
    var playFocused by remember { mutableStateOf(false) }
    var downloadFocused by remember { mutableStateOf(false) }
    val animatedDownloadProgress by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0f, 1f),
        animationSpec = tween(360),
        label = stringResource(R.string.touch_music_ui_musicdetaildownloadprogress)
    )

    if (hifi) return FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HiFiKey(stringResource(R.string.touch_action_play), Modifier.focusRequester(playFocus), on = true, icon = Icons.Default.PlayArrow, height = 44.dp) { if (state.songs.isNotEmpty()) onPlay() }
        if (state.songs.size > 1 && state.type != BrowseType.PODCAST) HiFiKey(null, icon = MediaIcons.Shuffle, description = stringResource(R.string.touch_music_ui_shuffle), height = 44.dp, onClick = onShuffle)
        if (state.artist?.radio != null) HiFiKey(stringResource(R.string.music_artist_mix), height = 44.dp, onClick = onMix)
        if (state.type != BrowseType.PODCAST && (progress.total > 0 || progress.canQueue)) {
            // Only the picture while nothing is on its way; what it's doing in words otherwise.
            val busy = state.preparingDownload || progress.active || progress.paused || allDownloaded
            val words = downloadWords(state, progress, allDownloaded)
            HiFiKey(words.takeIf { busy }, on = progress.active, icon = if (allDownloaded) Icons.Default.DownloadDone else Icons.Default.Download, description = words, height = 44.dp,
                tint = if (allDownloaded) HiFiLed else null) { if (progress.canQueue && !state.preparingDownload) onDownload() }
        }
        LibrarySaveButton(state, firstTrackFocus)
    }
    // Keep both actions visible. Long translations or large system text may need a second line.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (compact && state.type != BrowseType.ARTIST) Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (playFocused) MusicPalette.text else MusicPalette.accent
                )
                .border(
                    2.dp,
                    if (playFocused) MusicPalette.text else Color.Transparent,
                    RoundedCornerShape(50)
                )
                .focusRequester(playFocus)
                .onFocusChanged { playFocused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        event.key == Key.DirectionDown
                    ) {
                        runCatching { firstTrackFocus.requestFocus() }.isSuccess
                    } else false
                }
                .clickable(enabled = state.songs.isNotEmpty(), onClick = onPlay)
                .heightIn(min = 48.dp)
                .padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if (playFocused) MusicPalette.background else MusicPalette.onAccent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.touch_action_play),
                color = if (playFocused) MusicPalette.background else MusicPalette.onAccent,
                fontSize = if (compact) 14.sp else 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (state.songs.size > 1 && state.type != BrowseType.PODCAST) DetailPill(MediaIcons.Shuffle, stringResource(R.string.touch_music_ui_shuffle), compact, onShuffle)
        if (state.artist?.radio != null) DetailPill(Icons.Default.AutoAwesome, stringResource(R.string.music_artist_mix), compact, onMix)
        // All episodes of a podcast can be hundreds of hours: they are downloaded one by one, from their menu.
        if (state.type != BrowseType.PODCAST && (progress.total > 0 || progress.canQueue)) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            allDownloaded -> MusicPalette.accentSoft
                            downloadFocused -> MusicPalette.text
                            else -> MusicPalette.surfaceRaised
                        }
                    )
                    .border(
                        2.dp,
                        when {
                            downloadFocused -> MusicPalette.text
                            allDownloaded -> MusicPalette.accent.copy(alpha = 0.55f)
                            else -> MusicPalette.border
                        },
                        RoundedCornerShape(50)
                    )
                    .onFocusChanged { downloadFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            event.key == Key.DirectionDown
                        ) {
                            runCatching { firstTrackFocus.requestFocus() }.isSuccess
                        } else false
                    }
                    .clickable(enabled = progress.canQueue && !state.preparingDownload, onClick = onDownload)
            ) {
                if (progress.active || allDownloaded) {
                    Box(Modifier.matchParentSize().clip(RoundedCornerShape(50))) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedDownloadProgress)
                                .background(
                                    when {
                                        allDownloaded ->
                                            MusicPalette.accent.copy(alpha = 0.30f)
                                        downloadFocused ->
                                            MusicPalette.accent.copy(alpha = 0.55f)
                                        else ->
                                            MusicPalette.accent.copy(alpha = 0.35f)
                                    }
                                )
                        )
                    }
                }
                Row(
                    Modifier.heightIn(min = 48.dp).padding(horizontal = if (compact) 16.dp else 22.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (allDownloaded) Icons.Default.DownloadDone
                        else Icons.Default.Download,
                        contentDescription = null,
                        tint = when {
                            downloadFocused -> MusicPalette.background
                            allDownloaded -> MusicPalette.accent
                            else -> MusicPalette.text
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = downloadWords(state, progress, allDownloaded),
                        color = when {
                            downloadFocused -> MusicPalette.background
                            allDownloaded -> MusicPalette.accent
                            else -> MusicPalette.text
                        },
                        fontSize = if (compact) 14.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        LibrarySaveButton(state, firstTrackFocus)
    }
}

@Composable
private fun downloadWords(state: MusicDetailState, progress: CollectionProgress, allDownloaded: Boolean): String = when {
    state.preparingDownload -> stringResource(R.string.touch_music_ui_preparing)
    allDownloaded -> stringResource(R.string.music_dl_downloaded)
    progress.canQueue && progress.completed == progress.total && state.continuation.isNullOrBlank() -> stringResource(R.string.music_lib_download_all)
    progress.canQueue && (progress.completed > 0 || progress.active) -> stringResource(R.string.music_dl_rest)
    progress.canQueue -> stringResource(R.string.music_dl_all)
    progress.paused -> stringResource(R.string.music_dl_paused)
    else -> stringResource(R.string.music_dl_downloading_pct, (progress.fraction * 100).roundToInt())
}

@Composable
private fun DetailPill(icon: ImageVector, text: String, compact: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MusicPalette.surfaceRaised).clickable(onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = if (compact) 16.dp else 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), MusicPalette.text)
        Text(text, color = MusicPalette.text, fontSize = if (compact) 14.sp else 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Save (album) or Follow (artist): puts the page in Music › Library. */
@Composable
private fun LibrarySaveButton(state: MusicDetailState, firstTrackFocus: FocusRequester) {
    if (state.browseId.isBlank() || state.browseId.startsWith("account:")) return
    val show = state.type == BrowseType.PODCAST
    if (state.type != BrowseType.ALBUM && state.type != BrowseType.ARTIST && !show) return
    val artist = state.type == BrowseType.ARTIST
    val shows by MusicLibrary.shows.collectAsState()
    val albums by MusicLibrary.albums.collectAsState()
    val artists by MusicLibrary.artists.collectAsState()
    val on = if (show) shows.any { it.browseId == state.browseId } else if (artist) artists.any { it.browseId == state.browseId } else albums.any { it.browseId == state.browseId }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val toggle = {
        val item = SavedLibraryItem(
            browseId = state.browseId,
            title = state.title,
            subtitle = state.subtitle,
            thumbnailUrl = state.thumbnailUrl ?: state.songs.firstOrNull()?.thumbnailUrl
        )
        if (show) MusicLibrary.toggleShow(item) else if (artist) MusicLibrary.toggleArtist(item) else MusicLibrary.toggleAlbum(item)
        Unit
    }
    val words = stringResource(
        when {
            (artist || show) && on -> R.string.music_lib_following
            artist || show -> R.string.music_lib_follow
            on -> R.string.music_lib_saved_on
            else -> R.string.music_lib_save
        }
    )
    if (hifi) return HiFiKey(words, on = on, icon = if (on) Icons.Default.Check else null, height = 44.dp, onClick = toggle)
    Row(
        Modifier
            .clip(shape)
            .background(
                when {
                    focused -> MusicPalette.text
                    on -> MusicPalette.accentSoft
                    else -> MusicPalette.surfaceRaised
                }
            )
            .border(2.dp, if (focused) MusicPalette.text else if (on) MusicPalette.accent.copy(alpha = 0.55f) else MusicPalette.border, shape)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    runCatching { firstTrackFocus.requestFocus() }.isSuccess
                } else false
            }
            .clickable(onClick = toggle)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val tint = when {
            focused -> MusicPalette.background
            on -> MusicPalette.accent
            else -> MusicPalette.text
        }
        Icon(
            if (on) Icons.Default.Check else Icons.Default.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = words,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
