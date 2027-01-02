/*
 * Copyright (C) 2026 ghbarker
 * Mobile browsing and video controls adapted from Nuvio One M 4039fe24.
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import com.music.bitchord.data.model.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Music(owner: PanelOwner, accounts: YouTubeAccountViewModel, ui: MediaUi) {
    com.nuvio.mobilemedia.music.MusicTheme { MusicPage(owner, accounts, ui) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicPage(owner: PanelOwner, accounts: YouTubeAccountViewModel, ui: MediaUi) {
    val app = LocalContext.current.applicationContext
    val vm = viewModel<MusicViewModel>(viewModelStoreOwner = owner) { MusicViewModel(app) }
    val account by accounts.state.collectAsState()
    val state by vm.state.collectAsState()
    val playerState = MusicPlayer.state.collectAsState()
    val nowPlaying by remember(playerState) { derivedStateOf { playerState.value.song } }
    val playing by remember(playerState) { derivedStateOf { playerState.value.isPlaying } }
    val error by remember(playerState) { derivedStateOf { playerState.value.error } }
    val playlists by MusicLibrary.playlists.collectAsState()
    val likedTracks by MusicLibrary.liked.collectAsState()
    val recents by MusicLibrary.recents.collectAsState()
    val accountTaste by MusicAccountTaste.taste.collectAsState()
    // Account, Settings and Party open from the page heading; Queue and Lyrics from the player bar.
    var panel by ui::panel
    var selected by remember { mutableStateOf<Song?>(null) }
    var playlist by remember { mutableStateOf<String?>(null) }
    // The playlist to open once the page has changed to Library (from Imports).
    var openNext by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<List<YtAccount>?>(null) }
    // The artist or album opened from Your listening: Back goes there again.
    var overListening by remember { mutableStateOf<String?>(null) }
    val detail = state.detail
    val explore = state.explore
    val scope = rememberCoroutineScope()
    LaunchedEffect(account.checked, account.accounts) {
        if (account.checked) {
            if (last != null && last != account.accounts) { vm.closeAllDetails(); vm.reloadForAccount() }
            last = account.accounts
        }
    }
    val detailPlaces = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val kept by MusicDownloads.state.collectAsState()
    val downloadedSongs = remember(kept.completed) { kept.completed.map { it.song } }
    val accountListSongs = remember(accountTaste.lists) { accountTaste.listSongs() }
    val yourSongs = remember(accountTaste, accountListSongs, detail.type, detail.title, detail.browseId, likedTracks, state.accountLibrary.liked, downloadedSongs, playlists, accountTaste.links) {
        if (detail.type != BrowseType.ARTIST) emptyList()
        else com.nuvio.mobilemedia.music.senseOf(likedTracks.map { it.toSong() }, state.accountLibrary.liked, accountTaste, emptyList()).let { sense -> songsBy(
            keptSongs(mergeLiked(likedTracks.map { it.toSong() }, state.accountLibrary.liked.filterNot(sense::isVideo), downloadedSongs.mapTo(HashSet()) { it.videoId },
                spotifyLikes(playlists).map { it.toSong() }), downloadedSongs, playlists, accountTaste.links, accountListSongs.filter(sense::isSongOfList)),
            detail.title, detail.browseId,
        ) }
    }
    val yours = remember(yourSongs) { yourSongs.map { it.song } }
    // The list of your own songs by the artist whose page is open. A newly opened page starts at its top.
    var showYours by remember { mutableStateOf(false) }
    LaunchedEffect(detail.loading, detail.open) { if (detail.loading || !detail.open) showYours = false }
    val yoursOpen = showYours && detail.open && yourSongs.isNotEmpty()
    var showNowPlaying by remember { mutableStateOf(false) }
    var musicVideo by remember { mutableStateOf<MusicVideoRequest?>(null) }
    var musicVideoMinimized by remember { mutableStateOf(false) }
    val openPlaylist = playlists.firstOrNull { it.id == playlist }
    val audio = MusicPlayer
    val artistLabel = androidx.compose.ui.res.stringResource(R.string.touch_music_ui_artist)
    val youtubeMusicAccountLabel = account.accountName.orEmpty()
    SideEffect {
        ui.watching = showNowPlaying || (musicVideo != null && !musicVideoMinimized)
        MusicBarLink.covered = ui.watching
    }
    var editRows by remember { mutableStateOf(false) }
    // The app-wide music bar: a tap opens this page's Now Playing; its Now Playing can send us to a page here.
    DisposableEffect(Unit) {
        MusicBarLink.pageOpen = true
        onDispose { MusicBarLink.pageOpen = false; MusicBarLink.covered = false }
    }
    val barTaps = MusicBarLink.openNowPlaying
    val seenTaps = remember { intArrayOf(barTaps) }
    LaunchedEffect(barTaps) {
        if (barTaps != seenTaps[0]) { seenTaps[0] = barTaps; musicVideo = null; showNowPlaying = true }
    }
    fun back() {
        when {
            showNowPlaying -> showNowPlaying = false
            panel == "Archive" && InternetArchive.back() -> Unit
            panel.isNotEmpty() -> panel = if (panel == "Import") "Settings" else ""
            yoursOpen -> showYours = false
            detail.open -> {
                if (overListening == detail.title) { overListening = null; panel = "Listening" }
                vm.closeDetail()
            }
            playlist != null -> playlist = null
            else -> vm.closeMood()
        }
    }
    BackHandler(showNowPlaying || panel.isNotEmpty() || detail.open || playlist != null || explore.selected != null) { back() }
    // The place picked in the bottom row (touching the one that's open goes back to its start).
    LaunchedEffect(ui.musicTab, ui.tabTaps) {
        val open = openNext
        openNext = null
        if (open == null && state.tab == ui.musicTab && !detail.open && playlist == null && explore.selected == null) return@LaunchedEffect
        vm.closeAllDetails()
        vm.closeMood()
        overListening = null
        panel = ""
        playlist = open
        vm.selectTab(ui.musicTab)
    }
    // A touch of the bottom row while a music video fills the page: it goes on in its small bar.
    LaunchedEffect(ui.taps) { if (musicVideo != null) musicVideoMinimized = true }
    error?.takeUnless { showNowPlaying }?.let { Text(it, Modifier.padding(bottom = 8.dp), color = MusicPalette.error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    fun play(items: List<Song>, index: Int, mix: Boolean = false) {
        if (index !in items.indices) return
        musicVideo = null
        if (mix) vm.playMix(items, index) else vm.play(items, index)
        showNowPlaying = true
    }
    fun openShelfItem(shelf: HomeShelf, index: Int) {
        val item = shelf.items.getOrNull(index) ?: return
        if (item.videoId != null) {
            musicVideo = null
            vm.playShelfItem(shelf, index)
            showNowPlaying = true
        } else {
            item.browseId?.let { id ->
                vm.openDetail(
                    browseId = id,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = browseTypeOf(id)
                )
            }
        }
    }

    /** Opens the video for [song], or returns to Now Playing when it has none. */
    fun showVideoFor(song: Song, startPositionMs: Long, keepMini: Boolean = false) {
        if (!song.hasMusicVideo()) {
            musicVideo = null
            showNowPlaying = true
            return
        }
        audio.pause()
        musicVideo = MusicVideoRequest(song, startPositionMs)
        musicVideoMinimized = keepMini
        showNowPlaying = false
    }

    /** Picks a track from the video screen's Up next list and opens its video. */
    fun selectVideoQueue(index: Int) {
        val state = audio.state.value
        if (index !in state.queue.indices) return
        val song = state.queue[index]
        if (song.hasMusicVideo()) {
            audio.selectPaused(index)
            showVideoFor(song, if (song.isEpisode) com.nuvio.mobilemedia.music.MusicEpisodes.resumeAt(song.videoId) else 0L, keepMini = musicVideoMinimized)
        } else {
            audio.jumpTo(index)
            musicVideo = null
            showNowPlaying = true
        }
    }

    /**
     * Moves the video screen through the queue. At the end of the queue the audio player
     * decides what happens next (autoplay/stop) and the screen returns to Now Playing.
     */
    fun skipVideo(direction: Int, auto: Boolean = false) {
        val state = audio.state.value
        val target = videoQueueTarget(state.index, state.queue.size, direction, state.repeatMode)
        if (target != null) {
            selectVideoQueue(target)
        } else if (auto && direction > 0) {
            musicVideo = null
            showNowPlaying = true
            audio.next(auto = true)
        }
    }

    /**
     * Leaves the video screen and returns to the audio player at the same moment, so switching
     * between the video and audio versions does not restart the song.
     */
    fun closeVideo(videoPositionMs: Long) {
        val request = musicVideo ?: return
        val mapped = audio.audioPositionForVideo(request.video.videoId, videoPositionMs)
        musicVideo = null
        showNowPlaying = true
        audio.jumpTo(audio.state.value.index, mapped)
    }

    fun minimizeVideo() {
        if (musicVideo == null) return
        musicVideoMinimized = true
        showNowPlaying = false
    }

    fun expandVideo() {
        if (musicVideo == null) return
        musicVideoMinimized = false
    }

    LaunchedEffect(MusicBarLink.pending) {
        val action = MusicBarLink.pending ?: return@LaunchedEffect
        MusicBarLink.pending = null
        when (action) {
            MusicPageAction.Queue -> { showNowPlaying = false; panel = "Queue" }
            MusicPageAction.Settings -> { showNowPlaying = false; panel = "Settings" }
            is MusicPageAction.Album -> {
                panel = ""
                if (!action.id.isNullOrBlank()) vm.openDetail(action.id, action.title, action.artist, action.cover, BrowseType.ALBUM)
                else nowPlaying?.let { vm.openAlbum(it) }
            }
            is MusicPageAction.Artist -> {
                panel = ""
                if (!action.id.isNullOrBlank()) vm.openDetail(action.id, action.name, artistLabel, action.cover, BrowseType.ARTIST)
                else nowPlaying?.let { vm.openArtist(it) }
            }
            is MusicPageAction.Video -> showVideoFor(action.song, action.startMs)
            MusicPageAction.Local -> { showNowPlaying = false; panel = ""; ui.musicTab = MusicTab.LOCAL }
            MusicPageAction.Drive -> { showNowPlaying = false; panel = "Drive" }
        }
    }
    // A track started elsewhere supersedes the minimized video.
    LaunchedEffect(playing) { if (playing) musicVideo = null }
    val importing = LocalContext.current.applicationContext
    // An import YouTube Music interrupted goes on.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { MusicImport.init(importing) }; MusicImport.resume() }
    CompositionLocalProvider(LocalTrackMenu provides { selected = it }) {
        // Retain the browsing stack and scroll positions, but keep hidden controls out of
        // hit testing and accessibility while the player covers the page.
        val covered = showNowPlaying || (musicVideo != null && !musicVideoMinimized)
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().behind(covered)) {
                // The browsing pages set their own side margins, so their rows and lists reach the screen's edge.
                val browsing = panel == "Listening" || panel == "Archive" || panel == "Jamendo" || panel.isEmpty() && (state.tab != MusicTab.LOCAL || state.detail.open || openPlaylist != null)
                Box(Modifier.weight(1f).then(if (browsing) Modifier.bleed(16.dp) else Modifier)) {
                    when (panel) {
                        "Account" -> Accounts(accounts, "Music")
                        "Settings" -> MusicOptions(onImports = { panel = "Import" })
                        "Party" -> Party()
                        "Listening" -> {
                            val plays by MusicPlays.plays.collectAsState()
                            MusicStatsPage(plays, onPlay = { songs, index -> play(songs, index) }, onOpenArtist = { id, name, cover ->
                                panel = ""; overListening = name
                                if (id.isBlank()) vm.openArtistNamed(name, artistLabel, cover) else vm.openDetail(id, name, artistLabel, cover, BrowseType.ARTIST)
                            }, onOpenAlbum = { id, title, artist, cover ->
                                panel = ""; overListening = title
                                vm.openDetail(id, title, artist, cover, BrowseType.ALBUM)
                            }, onClear = MusicPlays::clear)
                        }
                        "Drive" -> MusicDrivePage()
                        "Jamendo" -> JamendoPage(onPlay = { songs, index -> play(songs, index) })
                        "Archive" -> InternetArchivePage(onPlay = { songs, index -> play(songs, index) })
                        "Import" -> MusicImportPage(onOpen = { openNext = it; ui.musicTab = MusicTab.LIBRARY; ui.tabTaps++ })
                        "Queue" -> Queue(playerState.value, { selected = it })
                        else -> when {
                            yoursOpen -> YourArtistSongs(
                                detail.title, detail.thumbnailUrl, yourSongs, onBack = { showYours = false }, onPlay = { songs, index -> play(songs, index) },
                            )
                            state.detail.open -> detailPlaces.SaveableStateProvider(state.detail.browseId) { MusicDetailScreen(
                                state = state.detail,
                                onBack = ::back,
                                onPlay = { index ->
                                    musicVideo = null
                                    vm.playDetail(index)
                                    showNowPlaying = true
                                },
                                onRetry = {
                                    val detail = state.detail
                                    vm.openDetail(
                                        browseId = detail.browseId,
                                        title = detail.title,
                                        subtitle = detail.subtitle,
                                        thumbnailUrl = detail.thumbnailUrl,
                                        type = detail.type
                                    )
                                },
                                onShelfItemClick = ::openShelfItem,
                                onDownload = vm::downloadDetail,
                                onLoadMore = vm::loadMoreDetail,
                                onShuffle = { musicVideo = null; vm.shuffleDetail(); showNowPlaying = true },
                                onMix = { musicVideo = null; vm.mixDetail(); showNowPlaying = true },
                                yours = yours,
                                artistActions = ArtistActions(
                                    onAllSongs = {
                                        state.detail.artist?.allSongsId?.let {
                                            vm.openDetail(it, state.detail.title, "", state.detail.thumbnailUrl, BrowseType.PLAYLIST)
                                        }
                                    },
                                    onShelf = vm::toggleArtistShelf,
                                    onPlayYours = { play(yours, 0) },
                                    onOpenYours = { showYours = true },
                                    onArtist = { song ->
                                        val id = com.nuvio.mobilemedia.music.pageIdOf(listOf(song))
                                        val name = com.nuvio.mobilemedia.music.leadArtist(song)
                                        if (id.isBlank()) vm.openArtistNamed(name, artistLabel, song.thumbnailUrl)
                                        else vm.openDetail(id, name, artistLabel, song.thumbnailUrl, BrowseType.ARTIST)
                                    },
                                ),
                            ) }
                            openPlaylist != null -> Playlist(openPlaylist, { playlist = null }) { play(openPlaylist.songs.map { it.toSong() }, it) }
                            state.tab == MusicTab.HOME -> MusicHomeScreen(
                                state = state.home,
                                recentSongs = recents.map { it.toSong() },
                                localPlaylists = playlists,
                                curation = state.home.curation,
                                curationLoading = state.home.curationLoading,
                                onShelfItemClick = ::openShelfItem,
                                onPlayCurated = { songs, index -> play(songs, index, mix = true) },
                                onOpenLocalPlaylist = { playlist = it.id },
                                onOpenRelease = { item ->
                                    vm.openDetail(item.browseId, item.title, item.artist, item.thumbnailUrl, BrowseType.ALBUM)
                                },
                                onOpenArtist = { item ->
                                    vm.openDetail(item.browseId, item.name, artistLabel, item.thumbnailUrl, BrowseType.ARTIST)
                                },
                                onEditRows = { editRows = true },
                                onNewGeminiPicks = { vm.loadGeminiPicks(force = true) },
                                onLoadMore = vm::loadMoreHome,
                                onRetry = vm::loadHome
                            )
                            state.tab == MusicTab.EXPLORE -> MusicExploreScreen(
                                state = state.explore,
                                curation = state.home.curation,
                                curationLoading = state.home.curationLoading,
                                onMoodClick = vm::openMood,
                                onMoodBack = vm::closeMood,
                                onShelfItemClick = ::openShelfItem,
                                onPlayShelfItem = ::openShelfItem,
                                onRetry = vm::loadExplore,
                                onPlayCurated = { songs, index -> play(songs, index, mix = true) },
                                onOpenRelease = { release ->
                                    vm.openDetail(
                                        browseId = release.browseId,
                                        title = release.title,
                                        subtitle = release.artist,
                                        thumbnailUrl = release.thumbnailUrl,
                                        type = BrowseType.ALBUM
                                    )
                                },
                                onOpenArtist = { artist ->
                                    vm.openDetail(
                                        browseId = artist.browseId,
                                        title = artist.name,
                                        subtitle = artistLabel,
                                        thumbnailUrl = artist.thumbnailUrl,
                                        type = BrowseType.ARTIST
                                    )
                                },
                                onOpenArchive = { InternetArchive.search(""); panel = "Archive" },
                                onOpenJamendo = { JamendoMusic.search(""); panel = "Jamendo" }
                            )
                            state.tab == MusicTab.LIBRARY -> MusicLibraryScreen(
                                liked = likedTracks.map { it.toSong() },
                                recents = recents.map { it.toSong() },
                                playlists = playlists,
                                accountName = account.accountName,
                                accountLiked = state.accountLibrary.liked,
                                accountPlaylists = state.accountLibrary.playlists,
                                accountTaste = accountTaste,
                                accountLoading = state.accountLibrary.loading,
                                likesWhole = state.accountLibrary.likesWhole,
                                onOpenShow = { vm.openDetail(it.browseId, it.title, it.subtitle, it.thumbnailUrl, BrowseType.PODCAST) },
                                onFindPodcasts = { vm.setSearchFilter(SearchFilter.PODCASTS); ui.musicTab = MusicTab.SEARCH },
                                onRefreshAccount = vm::refreshAccountLibrary,
                                onSignIn = {
                                    panel = "Account"
                                    accounts.startSignIn()
                                },
                                onPlay = { songs, index -> play(songs, index) },
                                onOpenAccountPlaylist = { playlist ->
                                    vm.openDetail(
                                        browseId = "account:playlist:${playlist.id}",
                                        title = playlist.title,
                                        subtitle = youtubeMusicAccountLabel,
                                        thumbnailUrl = playlist.thumbnailUrl,
                                        type = BrowseType.PLAYLIST
                                    )
                                },
                                onOpenPlaylist = { playlist = it.id },
                                onCreatePlaylist = {
                                    val created = MusicLibrary.createPlaylist()
                                    playlist = created.id
                                },
                                onOpenAlbum = { id, title, artist, cover ->
                                    vm.openDetail(id, title, artist, cover, BrowseType.ALBUM)
                                },
                                onOpenArtist = { id, name, cover ->
                                    if (id.isBlank()) vm.openArtistNamed(name, artistLabel, cover)
                                    else vm.openDetail(id, name, artistLabel, cover, BrowseType.ARTIST)
                                },
                                onOpenDownloaded = { ui.musicTab = MusicTab.LOCAL }
                            )
                            state.tab == MusicTab.LOCAL -> MusicLocalScreen(
                                ui = ui,
                                onPlay = { songs, index -> play(songs, index) },
                                onOpenDrive = { panel = "Drive" }
                            )
                            else -> MusicSearchScreen(
                                state = state.search,
                                onQueryChange = vm::onSearchQueryChanged,
                                onSubmit = { query ->
                                    vm.submitSearch(query)
                                },
                                onFilterChange = vm::setSearchFilter,
                                onTrackClick = { song ->
                                    val songs = state.search.songs
                                    val index = songs.indexOfFirst { it.videoId == song.videoId }
                                        .coerceAtLeast(0)
                                    play(songs, index)
                                },
                                onBrowseClick = { item ->
                                    val show = archiveShow(item)
                                    if (show != null) { InternetArchive.search(""); InternetArchive.open(ArchivePlace.Show(show)); panel = "Archive" } else
                                    vm.openDetail(
                                        browseId = item.browseId,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        type = item.type
                                    )
                                },
                                onLoadMore = vm::loadMoreSearch,
                                onOpenArchive = { InternetArchive.search(state.search.query); panel = "Archive" },
                                onOpenJamendo = { JamendoMusic.search(state.search.query); panel = "Jamendo" }
                            )
                        }
                    }
                }
                // Opened over another page, the app-wide music bar is behind this page: show it here too.
                if (!ui.inline && panel != "Queue" && !showNowPlaying && musicVideo == null) {
                    MusicBar(Modifier.padding(vertical = 8.dp)) {}
                }
            }

            if (showNowPlaying) androidx.compose.ui.window.Dialog(
                onDismissRequest = { showNowPlaying = false },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) {
                // Its own window: Now Playing covers the whole screen, the app's menu bar included.
                MusicNowPlayingScreen(
                    onManageQueue = { showNowPlaying = false; panel = "Queue" },
                    onClose = { showNowPlaying = false },
                    onOpenSettings = { showNowPlaying = false; panel = "Settings" },
                    onOpenMusicVideo = { song, start -> showVideoFor(song, start) },
                    onOpenAlbum = { id, title, artist, cover ->
                        showNowPlaying = false
                        panel = ""
                        if (!id.isNullOrBlank()) vm.openDetail(id, title, artist, cover, BrowseType.ALBUM)
                        else nowPlaying?.let { vm.openAlbum(it) }
                    },
                    onOpenArtist = { id, artist, cover ->
                        showNowPlaying = false
                        panel = ""
                        if (!id.isNullOrBlank()) vm.openDetail(id, artist, artistLabel, cover, BrowseType.ARTIST)
                        else nowPlaying?.let { vm.openArtist(it) }
                    }
                )
            }
            musicVideo?.let { request ->
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val bounds = constraints
                    var width by remember(bounds) { mutableStateOf((maxWidth * .65f).coerceAtMost(320.dp)) }
                    var offset by remember(bounds) { mutableStateOf(Offset.Zero) }
                    MusicVideoPlayerScreen(
                        video = request.video,
                        startPositionMs = request.startPositionMs,
                        minimized = musicVideoMinimized,
                        onMinimize = { minimizeVideo() },
                        onExpand = { expandVideo() },
                        onClose = ::closeVideo,
                        onSkip = { skipVideo(it) },
                        onSelectQueue = ::selectVideoQueue,
                        onEnded = { skipVideo(direction = 1, auto = true) },
                        pipGestureModifier = Modifier.pointerInput(bounds) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val limit = minOf(maxWidth, maxHeight * (16f / 9f), 480.dp)
                                width = (width * zoom).coerceIn(minOf(180.dp, limit), limit)
                                val px = with(density) { width.toPx() }
                                offset = Offset(
                                    (offset.x + pan.x).coerceIn(minOf(0f, px - bounds.maxWidth), 0f),
                                    (offset.y + pan.y).coerceIn(minOf(0f, px * 9f / 16f - bounds.maxHeight), 0f)
                                )
                            }
                        },
                        modifier = if (musicVideoMinimized) Modifier.align(Alignment.BottomEnd)
                            .offset { IntOffset(offset.x.toInt(), offset.y.toInt()) }
                            .width(width).aspectRatio(16f / 9f) else Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
    if (editRows) MusicHomeRowsSheet { editRows = false }
    selected?.let { song ->
        var newName by remember(song) { mutableStateOf("") }
        var saveTo by remember(song) { mutableStateOf(false) }
        val accountLikes by MusicAccountRepository.likedSongs.collectAsState()
        val likes = remember(likedTracks, accountLikes, playlists) { Likes(likedTracks, accountLikes, spotifyLikes(playlists)) }
        val dislikedSongs by MusicLibrary.disliked.collectAsState()
        val disliked = remember(dislikedSongs, song) { song in Dislikes(dislikedSongs) }
        val liked = song in likes && !disliked
        val downloads by MusicDownloads.state.collectAsState()
        val entry = downloads.entry(song.videoId)
        if (saveTo) {
            SongFolderSheet(FolderSheetMode.SaveTo) { saveTo = false; selected = null }
            return@let
        }
        // Long-press a song anywhere in Music: Play, Add to queue, Download (or Cancel/Try again/Remove), Save songs to, then the rest.
        LocalSheet(onDismiss = { selected = null }) {
            SheetHeader(song.thumbnailUrl, song.title, listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.albumName).joinToString(" · "))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SheetRow(Icons.Default.PlayArrow, stringResource(R.string.music_dl_play)) { play(listOf(song), 0); selected = null }
                val nextDone = stringResource(R.string.look_play_next_done)
                val nextStarted = stringResource(R.string.look_play_next_started)
                val nextSame = stringResource(R.string.look_play_next_same)
                SheetRow(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(R.string.look_play_next)) {
                    val done = when (MusicPlayer.playNext(song)) {
                        QueueAddResult.ADDED -> nextDone
                        QueueAddResult.STARTED -> nextStarted
                        QueueAddResult.ALREADY_QUEUED -> nextSame
                        else -> null
                    }
                    if (done != null) android.widget.Toast.makeText(app, done, android.widget.Toast.LENGTH_SHORT).show()
                    selected = null
                }
                SheetRow(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.music_dl_add_queue)) { MusicPlayer.enqueue(song); selected = null }
                if (song.localUri.isNullOrBlank()) when (entry?.status) {
                    null -> SheetRow(Icons.Default.Download, stringResource(R.string.music_dl_download),
                        if (MusicDownloads.songFiles.folder.value == SongFolder.PhoneMusic) stringResource(R.string.music_dl_folder_music_short) else null) {
                        MusicDownloads.download(song); selected = null
                    }
                    MusicDownloadStatus.COMPLETE -> SheetRow(Icons.Default.Delete, stringResource(R.string.music_dl_remove_download), danger = true) {
                        MusicDownloads.remove(song.videoId); selected = null
                    }
                    MusicDownloadStatus.FAILED -> SheetRow(Icons.Default.Refresh, stringResource(R.string.music_dl_try_again), entry?.error) {
                        entry?.let { MusicDownloads.retry(it) }; selected = null
                    }
                    else -> SheetRow(Icons.Default.Close, stringResource(R.string.music_dl_cancel_download)) {
                        MusicDownloads.cancel(song.videoId); selected = null
                    }
                }
                SheetRow(Icons.Default.Folder, stringResource(R.string.music_dl_save_songs_to)) { saveTo = true }
                if (song.isEpisode) {
                    val places by com.nuvio.mobilemedia.music.MusicEpisodes.places.collectAsState()
                    val heard = places[song.videoId]?.done == true
                    SheetRow(Icons.Default.Check, stringResource(if (heard) R.string.mpod_mark_new else R.string.mpod_mark_heard)) {
                        com.nuvio.mobilemedia.music.MusicEpisodes.mark(song, !heard); selected = null
                    }
                } else SheetRow(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, stringResource(if (liked) R.string.look_unlike else R.string.look_like)) {
                    toggleLike(song, scope)
                }
                if (!song.isEpisode) SheetRow(if (disliked) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown,
                    stringResource(if (disliked) R.string.music_dislike_undo else R.string.touch_youtube_ui_dislike),
                    if (disliked) null else stringResource(R.string.music_dislike_sub)) {
                    if (toggleDislike(song, scope)) { if (MusicPlayer.state.value.song?.videoId == song.videoId) MusicPlayer.leaveDisliked(); selected = null }
                }
                if (openPlaylist != null && panel.isEmpty() && !detail.open && openPlaylist.songs.any { it.videoId == song.videoId }) {
                    SheetRow(Icons.Default.Delete, stringResource(R.string.look_remove_from_playlist), danger = true) {
                        MusicLibrary.removeFromPlaylist(openPlaylist.id, song.videoId); selected = null
                    }
                }
                if (!song.isEpisode && !song.isFree()) {
                    SheetRow(Icons.Default.Radio, stringResource(R.string.look_start_radio), stringResource(R.string.look_radio_sub)) { MusicPlayer.startRadio(song); selected = null }
                    SheetRow(Icons.Default.Person, stringResource(R.string.look_go_artist)) { panel = ""; vm.openArtist(song); selected = null }
                    SheetRow(Icons.Default.Album, stringResource(R.string.look_go_album)) { panel = ""; vm.openAlbum(song); selected = null }
                }
                SheetRow(Icons.Default.Timer, stringResource(R.string.look_queue_timer)) { showNowPlaying = false; panel = "Queue"; selected = null }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    SearchBox(newName, stringResource(R.string.touch_music_ui_new_playlist), { newName = it }, stringResource(R.string.look_create)) {
                        if (newName.isNotBlank()) {
                            MusicLibrary.addToPlaylist(MusicLibrary.createPlaylist(newName).id, song)
                            selected = null
                        }
                    }
                }
                playlists.forEach { SheetRow(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.look_add_to, it.name)) { MusicLibrary.addToPlaylist(it.id, song); selected = null } }
            }
        }
    }
}

@Composable
internal fun Confirm(label: String, run: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Choice(label) { confirm = true }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("$label?") },
        confirmButton = { TextButton({ confirm = false; run() }) { Text(stringResource(R.string.look_confirm)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(androidx.compose.ui.res.stringResource(R.string.touch_action_cancel)) } })
}

@Composable
private fun Playlist(item: StoredPlaylist, back: () -> Unit, play: (Int) -> Unit) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    var confirm by remember(item.id) { mutableStateOf(false) }
    var renaming by remember(item.id) { mutableStateOf(false) }
    if (renaming) AlertDialog(onDismissRequest = { renaming = false }, title = { Text(stringResource(R.string.look_rename)) },
        text = { OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.look_playlist_name)) }, singleLine = true) },
        confirmButton = { TextButton({ MusicLibrary.renamePlaylist(item.id, name.trim()); renaming = false }, enabled = name.isNotBlank()) { Text(stringResource(R.string.look_rename)) } },
        dismissButton = { TextButton({ renaming = false }) { Text(stringResource(R.string.touch_action_cancel)) } })
    Column {
        MusicLocalPlaylistScreen(item, back, play, { confirm = true }, { renaming = true })
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(androidx.compose.ui.res.stringResource(R.string.touch_music_delete_playlist_question)) },
        confirmButton = { TextButton({ MusicLibrary.deletePlaylist(item.id); back() }) { Text(androidx.compose.ui.res.stringResource(R.string.touch_media_delete)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(androidx.compose.ui.res.stringResource(R.string.touch_action_cancel)) } })
}

private data class MusicVideoRequest(val video: Song, val startPositionMs: Long)

/** A queue item that can open the full-screen video player instead of audio-only. */
private fun Song.hasMusicVideo(): Boolean =
    localUri == null &&
        !videoId.startsWith("local:") &&
        !videoId.startsWith("webdav:") &&
        !videoId.startsWith("navidrome:") && !MusicAddonRegistry.isAddonTrack(videoId)

private fun browseTypeOf(browseId: String): BrowseType = when {
    browseId.startsWith("mpreb", ignoreCase = true) -> BrowseType.ALBUM
    browseId.startsWith("UC") -> BrowseType.ARTIST
    browseId.startsWith("VL") || browseId.startsWith("PL") ||
        browseId.startsWith("OLAK5uy") -> BrowseType.PLAYLIST
    browseId.startsWith("MPSP") -> BrowseType.PODCAST
    else -> BrowseType.OTHER
}

internal fun videoQueueTarget(index: Int, size: Int, direction: Int, repeat: RepeatMode): Int? {
    if (index !in 0 until size || direction == 0) return null
    val target = index + if (direction > 0) 1 else -1
    if (target in 0 until size) return target
    return if (repeat == RepeatMode.ALL) Math.floorMod(target, size) else null
}
