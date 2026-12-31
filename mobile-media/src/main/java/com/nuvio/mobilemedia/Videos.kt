/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem

internal typealias SaveClip = (String, String, String, String) -> Unit
internal typealias Download = (String, String, String) -> Unit

internal fun videoCard(id: String, title: String, author: String?, poster: String? = null) =
    YtItem(YtKind.VIDEO, id, title, author, thumbnail = poster, badge = null,
        isLive = false, channelId = null, percentWatched = 0, source = YouTubeMediaItem.fromIds(id, null))

@Composable
internal fun Videos(owner: PanelOwner, accounts: YouTubeAccountViewModel, download: Download, save: SaveClip, resume: String?, ui: MediaUi) {
    val app = LocalContext.current.applicationContext
    val feed = viewModel<YouTubeViewModel>(viewModelStoreOwner = owner) { YouTubeViewModel(app) }
    val details = viewModel<YouTubePlayerViewModel>(viewModelStoreOwner = owner) { YouTubePlayerViewModel(app) }
    val state by feed.state.collectAsState()
    val account by accounts.state.collectAsState()
    val channels = remember(feed, account.accounts) { FeedChannels(feed::feedChannel) }
    val subscriptions = remember(state.subs) {
        state.subs?.channels.orEmpty().mapNotNull { channel ->
            val id = channel.channelId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val image = channel.thumbnail?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to FeedChannel(id, channel.title, image)
        }.toMap()
    }
    val error by feed.error.collectAsState()
    val resolving by feed.resolving.collectAsState()
    val menu by feed.menu.collectAsState()
    val suggestions by feed.suggestions.collectAsState()
    val focus = LocalFocusManager.current
    // Account and Settings open from the page heading.
    var panel by ui::panel
    var playing by remember { mutableStateOf<YtPlayable?>(null) }
    var docked by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var previousAccount by remember { mutableStateOf<List<YtAccount>?>(null) }
    LaunchedEffect(account.checked, account.accounts) {
        if (account.checked) {
            if (previousAccount != null && previousAccount != account.accounts) {
                feed.closeMenu()
                feed.selectTab(state.tab)
            }
            previousAccount = account.accounts
        }
    }
    fun play(video: YtPlayable) {
        MobileMedia.beforeMusic()
        MobileMedia.pause()
        save("history", video.videoId, video.title, "")
        playing = video
        docked = false
    }
    // What you didn't finish, for the film look's Home. Read again when a video is closed.
    val filmLook = film
    val keepWatching by produceState(emptyList<YouTubeHistoryItem>(), playing == null, state.tab, filmLook) {
        if (filmLook) value = withContext(Dispatchers.IO) { YouTubeProgress.unfinishedHere(app) }
    }
    fun choose(it: YtItem, items: List<YtItem>) {
        feed.activate(it, items, ::play)
    }
    fun search(text: String) {
        query = text.trim()
        searching = false
        focus.clearFocus()
        if (query.isNotEmpty()) feed.search(query)
    }
    LaunchedEffect(feed, resume) {
        if (resume != null) {
            val card = videoCard(resume, "Free-Tube", null)
            choose(card, listOf(card))
        }
    }
    val feedScroll = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val video = playing
    val context = LocalContext.current
    fun closeVideo() {
        playing = null
        docked = false
        WatchScreen.reset(context)
    }
    SideEffect { ui.shownTab = state.tab }
    // The feed picked in the bottom row or the chips; touching the one that's open goes back to its start.
    LaunchedEffect(ui.videoTab, ui.tabTaps) {
        val tab = ui.videoTab ?: return@LaunchedEffect
        searching = false
        query = ""
        if (tab != state.tab || feed.canGoBack) feed.selectTab(tab)
    }
    // The bottom row while a video plays: the video goes on in its small bar.
    LaunchedEffect(ui.taps) {
        val now = playing ?: return@LaunchedEffect
        if (now.isShorts && !now.isLive) closeVideo() else docked = true
    }
    // Leaving Free-Tube puts the app's own screen turn back.
    DisposableEffect(Unit) { onDispose { WatchScreen.reset(context) } }
    // The page heading and tabs step aside while a video plays (not while it's shrunk to the bar).
    SideEffect { ui.watching = video != null && !docked }

    // The browsing part: feeds, search, panels. Stays on screen while a video is shrunk to the bar.
    @Composable fun FeedPage() {
        BackHandler(panel.isNotEmpty() || feed.canGoBack || searching || ui.searchOpen) {
            when {
                panel.isNotEmpty() -> panel = ""
                searching -> searching = false
                ui.searchOpen && !feed.canGoBack -> { ui.searchOpen = false; query = "" }
                else -> feed.back()
            }
        }
        if (YouTubeSettings.showClock(app) && LocalConfiguration.current.screenWidthDp >= 600) {
            AndroidClock()
        }
        when (panel) {
            "Account" -> Accounts(accounts, "Free-Tube")
            "Settings" -> VideoOptions(feed)
            else -> {
                // The search box shows once the heading's Search is pressed (or while a search is shown).
                if (ui.searchOpen || query.isNotEmpty()) {
                    SearchBox(query, stringResource(R.string.look_search_videos), { query = it; searching = true; feed.suggest(it) }) { search(query) }
                }
                // The film look's Search opens on what you looked for before and your channels' new videos.
                val searchStart = filmLook && ui.searchOpen && query.isEmpty() && (state.search != null || state.subTitle == null)
                if (searchStart) {
                    val recent by feed.recentSearches.collectAsState()
                    val fresh by feed.fresh.collectAsState()
                    LaunchedEffect(account.checked, account.signedIn) { if (account.checked) feed.openSearchStart(account.signedIn) }
                    CompositionLocalProvider(LocalVideoMenu provides feed::openMenu) {
                        FilmSearchStart(recent, fresh, ::search, feed::forgetSearch, feed::forgetSearches, feed::openMenu) { choose(it, fresh) }
                    }
                }
                if (searching && !searchStart) SuggestionList(suggestions, ::search)
                if (!searchStart) {
                if (resolving != null || state.loadingMore || (state.loading && !state.isEmpty)) LinearProgressIndicator(Modifier.fillMaxWidth())
                val compact = LocalConfiguration.current.screenWidthDp < 600
                val previews = YouTubeSettings.videoPreviews(app) && menu == null && !searching && resolving == null
                if (filmLook && state.search != null) Unit // The search box says it.
                else if (feed.canGoBack) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ feed.back() }) { Icon(MediaIcons.Back, stringResource(R.string.media_back)) }
                    Text(state.subTitle.orEmpty(), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else state.subTitle?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
                // YouTube's filter chips over search results; picking one swaps the results in place.
                state.search?.let { search ->
                    Strip {
                        com.nuvio.mobilemedia.youtube.YtSearchFilter.entries.forEach { filter ->
                            Choice(androidx.compose.ui.res.stringResource(filter.labelRes), search.filter == filter) {
                                feed.setSearchFilter(filter)
                            }
                        }
                    }
                }
                val needsSignIn = account.checked && !account.signedIn && state.tab.needsSignIn && state.subTitle == null && state.search == null
                val problem = error ?: state.error
                if (needsSignIn) MediaNotice(MediaIcons.Account, stringResource(R.string.look_sign_in_title), stringResource(R.string.look_sign_in_sub),
                    stringResource(R.string.look_sign_in)) { panel = "Account" }
                else if (problem != null && state.isEmpty) MediaNotice(androidx.compose.material.icons.Icons.Default.CloudOff,
                    stringResource(R.string.look_video_problem), problem, stringResource(R.string.touch_whats_new_retry)) {
                    val query = state.search
                    if (query != null) search(query.query) else feed.selectTab(state.tab)
                }
                else problem?.let { Text(it, Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.error) }
                if (state.tab == YtTab.HOME && state.subTitle == null) Strip {
                    YouTubeSettings.pinnedPlaylists(app).forEach { (id, title) ->
                        Choice(title) { feed.openPlaylistById(id, title) }
                    }
                }
                CompositionLocalProvider(
                    LocalVideoMenu provides feed::openMenu,
                    LocalFeedChannels provides channels,
                    LocalFeedSubscriptions provides subscriptions,
                ) {
                    feedScroll.SaveableStateProvider("feed") { key(state.tab, state.subTitle, state.search?.filter) {
                        when {
                            needsSignIn && state.isEmpty -> Unit
                            state.isEmpty && state.loading -> FeedSkeleton()
                            state.isEmpty && problem == null -> if (state.search != null) MediaNotice(MediaIcons.Search,
                                stringResource(R.string.look_no_results), stringResource(R.string.look_no_results_sub))
                            else MediaNotice(MediaIcons.Play, stringResource(R.string.look_nothing_here), stringResource(R.string.look_nothing_videos))
                            // Subscriptions like the YouTube app: your channels along the top, then their videos.
                            state.tab == YtTab.SUBSCRIPTIONS && state.subTitle == null && state.search == null && state.subs != null ->
                                SubscriptionsFeed(state, feed, previews, feed::feedPreview, ::choose)
                            state.grid.isNotEmpty() && compact -> FeedGrid(
                                state, previews, feed::feedPreview, { choose(it, state.grid) }, feed::loadMore)
                            state.grid.isNotEmpty() -> FeedGridClassic(
                                state, { choose(it, state.grid) }, feed::loadMore)
                            compact -> FeedRows(state, previews, feed::feedPreview, ::choose, feed::loadMoreRow,
                                keepWatching = if (state.tab == YtTab.HOME && state.subTitle == null && state.search == null) keepWatching else emptyList(),
                                onKeep = { val card = videoCard(it.videoId, it.title, it.channel, it.posterOrStill); choose(card, listOf(card)) },
                                openFeed = { ui.videoTab = it; ui.tabTaps++ })
                            else -> FeedRowsClassic(state, ::choose, feed::loadMoreRow)
                        }
                    } }
                }
                }
            }
        }
        menu?.let { m ->
            VideoMenu(m, feed::closeMenu, preview = {
                if (m.item.kind == YtKind.VIDEO && !m.item.isLive && YouTubeSettings.videoPreviews(app)) MutedPreview(m.item, feed)
            }, act = { action ->
                val item = m.item
                val id = item.videoId
                when (action) {
                    VideoMenuAction.Download -> if (id != null) { feed.closeMenu(); download(id, item.title, item.author.orEmpty()) }
                    VideoMenuAction.Save -> if (id != null) { save("saved", id, item.title, item.author.orEmpty()); feed.closeMenu() }
                    VideoMenuAction.WatchLater -> if (id != null) { save("later", id, item.title, item.author.orEmpty()); feed.closeMenu() }
                    VideoMenuAction.Channel -> item.channelId?.let { feed.closeMenu(); feed.openChannel(it, item.author ?: item.title) }
                    VideoMenuAction.Subscribe -> feed.menuToggleSubscribe()
                    VideoMenuAction.HideChannel -> feed.menuBlockChannel()
                    VideoMenuAction.Pin -> feed.menuTogglePinned()
                    VideoMenuAction.DeletePlaylist -> feed.menuDeletePlaylist()
                    VideoMenuAction.NotInterested -> feed.menuNotInterested()
                }
            }, togglePlaylist = feed::menuTogglePlaylist, createPlaylist = feed::menuCreatePlaylist)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (video == null || docked) Column(Modifier.weight(1f)) { FeedPage() }
        if (video != null) Watch(video, feed, details, ::play, download, save, docked = docked,
            dock = { if (video.isShorts && !video.isLive) closeVideo() else docked = true },
            expand = { docked = false }, close = ::closeVideo)
    }
}

/** A profile-specific, local-only read. Opening Home does not attach MediaServiceCore. */
@Composable
fun ContinueVideos(profile: Int, select: @Composable (String, () -> Unit) -> Unit) = key(profile) {
    val app = LocalContext.current.applicationContext
    var selected by remember { mutableStateOf<String?>(null) }
    val revision by YouTubeSettings.homeRowChanges.collectAsState()
    val rows by produceState(emptyList<YouTubeHistoryItem>(), profile, revision, selected) {
        value = withContext(Dispatchers.IO) {
            if (YouTubeSettings.homeEnabled(app, profile)) YouTubeProgress.unfinished(app, profile)
            else emptyList()
        }
    }
    // Home's NuTube row: thumbnails with time left and a progress line, like the main Continue Watching row.
    if (rows.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.nutube_cw_title), style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("Free-Tube", Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rows, key = { it.videoId }) { item ->
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                Column(Modifier.width(200.dp).clip(shape).clickable { selected = item.videoId },
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(200.dp, 112.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        AsyncImage(item.posterOrStill, null, Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        val left = ((item.durationMs - item.positionMs) / 60_000L).toInt()
                        if (item.durationMs > 0 && left > 0) Text(
                            stringResource(R.string.nutube_cw_left, left),
                            Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 9.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .8f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall,
                        )
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = .25f))) {
                            Box(Modifier.fillMaxWidth(item.percent.coerceIn(0, 100) / 100f).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary))
                        }
                    }
                    Text(item.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.channel?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    selected?.let { select(it) { selected = null } }
}
