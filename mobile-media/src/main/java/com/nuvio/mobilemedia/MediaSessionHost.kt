/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class PanelOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

internal data class MusicOwner(val id: Int, val key: Any = Any())

object MobileMedia {
    /** Fixed playback stage, HTTP code and timing only. Never include URLs or account data. */
    @Volatile var report: (String) -> Unit = {}
    var beforeMusic: () -> Unit = {}
    /** Every piece read from the network, for the app's data use page. Called often, from any thread. */
    @Volatile var dataUsed: (MediaData, Long) -> Unit = { _, _ -> }
    /** Asks Gemini with the user's own key. Null without a key; throws when no answer came. */
    @Volatile var askGemini: suspend (String) -> String? = { null }
    /** The app's download folder (a picked folder's address), for Music's "Save songs to › With your other downloads". */
    @Volatile var downloadsFolder: () -> String? = { null }
    /** Where the phone's own music page opens when Music › Local sends you there (navidrome, webdav, queues); read once. */
    @Volatile var localStart: String? = null
    fun takeLocalStart(): String? = localStart.also { localStart = null }
    private var music: MusicOwner? = null
    private val switching = Mutex()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun pause() { MusicRuntime.current?.musicPlayer?.pause() }

    fun closeMusic(context: Context) {
        val owner = music ?: return
        music = null
        MusicRuntime.current?.close(context.applicationContext)
        io.launch { switching.withLock { YouTubeAccountScopes.closeMusic(owner.key) } }
    }

    fun checkProfile(context: Context, profile: Int, enabled: Boolean) {
        if (!enabled || music?.id != profile) closeMusic(context)
    }

    /** The profile's likes, playlists and listening as text for a backup. Null when there is nothing. */
    suspend fun backUp(context: Context, profile: Int): String? =
        withContext(Dispatchers.IO) { com.nuvio.mobilemedia.music.MusicBackups.read(context.applicationContext, profile) }

    /** Adds what [backUp] gave. False when this phone had it all. */
    suspend fun restore(context: Context, profile: Int, text: String): Boolean =
        withContext(Dispatchers.IO) { com.nuvio.mobilemedia.music.MusicBackups.restore(context.applicationContext, profile, text) }

    suspend fun forget(context: Context, profile: Int) {
        withContext(Dispatchers.Main.immediate) {
            if (music?.id == profile) closeMusic(context)
        }
        withContext(Dispatchers.IO) {
            switching.withLock { MediaProfileCleanup(context.applicationContext).removeProfile(profile) }
        }
    }

    /** Draws the app's own Music switches (play while browsing, background play) at the top of the page's ⚙. */
    var musicSwitches: (@Composable () -> Unit)? = null

    /** Starts Music for [profile] if it isn't running yet (Settings › Downloads reads its song settings). */
    suspend fun ensureMusic(app: Context, profile: Int): Boolean = switching.withLock {
        if (MusicRuntime.current?.profile == profile) true else startMusic(app, profile)
    }

    /** Starts Music for [profile] (once), like opening the Music page. False if another start replaced it. Call under [switching]. */
    private suspend fun startMusic(app: Context, profile: Int): Boolean {
        checkProfile(app, profile, true)
        val holder = music ?: MusicOwner(profile).also { music = it }
        val scope = withContext(Dispatchers.IO) {
            YouTubeAccountScopes.openMusic(app, profile, holder.key)
        }
        if (music !== holder) return false
        if (MusicRuntime.current == null) {
            val session = MusicRuntime.attach(profile, scope)
            try {
                withContext(Dispatchers.IO) { session.prepare(app) }
                if (music !== holder) return false
                session.musicPlayer.init(app)
            } catch (e: Exception) {
                if (music === holder) closeMusic(app)
                throw e
            }
        }
        return true
    }

    /**
     * The qualities [videoId] can be downloaded in, found the way NuTube's player finds its streams. Works with NuTube
     * closed too (a retry on the Downloads page): the profile's sign-in is opened just for the lookup.
     */
    suspend fun videoDownload(
        context: Context, profile: Int, videoId: String, refused: Set<String> = emptySet(),
    ): VideoDownloadLinks = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val key = Any()
        val job = currentCoroutineContext()
        val opened = switching.withLock {
            if (YouTubeAccountScopes.currentOrNull() != null) false
            else { YouTubeAccountScopes.open(app, profile, key); true }
        }
        try {
            VideoDownloadLookup.find(app, videoId, refused) { job.ensureActive() }
        } finally {
            if (opened) withContext(NonCancellable) {
                switching.withLock { YouTubeAccountScopes.leaveVideos(app, profile, key) }
            }
        }
    }

    /**
     * Settings › NuTube and Settings › Music: the same settings list the page's ⚙ shows, inside the app's settings
     * list (no scrolling of its own). Opens the section's sign-in and storage like the page does, without pausing music.
     */
    @Composable
    fun Options(profile: Int, video: Boolean) = key(profile, video) {
        val app = LocalContext.current.applicationContext
        val owner = remember { PanelOwner() }
        var started by remember { mutableStateOf<Boolean?>(null) }
        DisposableEffect(owner) {
            onDispose {
                owner.viewModelStore.clear()
                if (video) io.launch { switching.withLock { YouTubeAccountScopes.leaveVideos(app, profile, owner) } }
            }
        }
        LaunchedEffect(owner) {
            try {
                switching.withLock {
                    if (video) withContext(Dispatchers.IO) { YouTubeAccountScopes.open(app, profile, owner) }
                    else if (!startMusic(app, profile)) return@LaunchedEffect
                    started = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                started = false
            }
        }
        when (started) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            false -> Text(stringResource(R.string.mopt_start_failed))
            true -> if (video) {
                // No Home feed: this view model is only for "Clear search history".
                val feed = viewModel<YouTubeViewModel>(viewModelStoreOwner = owner) { YouTubeViewModel(app, loadHome = false) }
                VideoOptions(feed, scroll = false, refreshOnClose = false)
            } else MusicOptions(appSwitches = false, scroll = false)
        }
    }

    @Composable
    fun Panel(
        profile: Int,
        video: Boolean,
        resume: String? = null,
        whileBrowsing: Boolean,
        download: (String, String, String) -> Unit,
        save: (String, String, String, String) -> Unit,
        /** The page's name (NuTube or Music) for the heading. */
        title: String,
        /** Back arrow beside the name when the page was opened over another page; null in the menu bar. */
        onBack: (() -> Unit)?,
        personal: @Composable () -> Unit,
    ) {
        val app = LocalContext.current.applicationContext
        var online by rememberSaveable(profile, video) { mutableStateOf(true) }
        val ui = remember(profile, video) { MediaUi() }
        ui.inline = onBack == null
        // The heading: the page's name and its icons, or the page opened from them with a back arrow.
        val panelTitle = when (ui.panel) {
            "Account" -> stringResource(R.string.media_account)
            "Settings" -> stringResource(R.string.media_settings)
            "Party" -> stringResource(R.string.media_party)
            "Queue" -> stringResource(R.string.media_queue)
            "Lyrics" -> stringResource(R.string.media_lyrics)
            "Downloads" -> stringResource(R.string.media_downloads)
            "Drive" -> "Google Drive"
            "Import" -> stringResource(R.string.mimp_title)
            else -> null
        }
        if (ui.watching && online) {
            // A video is playing: no heading or tabs over it.
        } else if (panelTitle != null) {
            MediaHeader(panelTitle, onBack = { ui.panel = "" })
        } else {
            MediaHeader(title, onBack) {
                MediaIconButton(MediaIcons.Search, stringResource(R.string.media_search)) {
                    online = true; ui.personal = null
                    if (video) ui.searchOpen = !ui.searchOpen else ui.musicTab = MusicTab.SEARCH
                }
                if (!video) MediaIconButton(MediaIcons.Party, stringResource(R.string.media_party)) {
                    online = true; ui.personal = null; ui.panel = "Party"
                }
                MediaIconButton(MediaIcons.Account, stringResource(R.string.media_account)) {
                    online = true; ui.personal = null; ui.panel = "Account"
                }
                MediaIconButton(MediaIcons.Settings, stringResource(R.string.media_settings)) {
                    online = true; ui.personal = null; ui.panel = "Settings"
                }
            }
            // Places to browse only; the page's own saved things (NuTube) or this phone's music come last.
            val local = stringResource(if (video) R.string.media_saved else R.string.media_on_this_phone)
            MediaTabRow {
                if (video) {
                    val tabs = remember { YouTubeSettings.visibleTabs(app) }
                    val current = ui.videoTab ?: tabs.firstOrNull()
                    tabs.forEach { tab ->
                        MediaChip(stringResource(tab.titleRes), online && current == tab && !ui.searchOpen) {
                            online = true; ui.searchOpen = false; ui.videoTab = tab
                        }
                    }
                } else {
                    // Local (downloaded songs, this phone's music and your servers) sits with the other tabs, like the TV.
                    listOf(MusicTab.HOME, MusicTab.EXPLORE, MusicTab.LIBRARY, MusicTab.LOCAL).forEach { tab ->
                        val picked = if (tab == MusicTab.LOCAL) ui.musicTab == tab || ui.personal != null else ui.personal == null && ui.musicTab == tab
                        MediaChip(stringResource(tab.titleRes), picked) {
                            online = true; ui.personal = null; ui.panel = ""; ui.musicTab = tab
                        }
                    }
                }
                if (video) MediaChip(local, !online) { online = false; ui.panel = "" }
            }
        }
        if (if (video) !online else ui.personal != null) {
            // Music › Local's Navidrome, WebDAV and saved queues: the phone's own music page. Back returns to Local.
            if (!video) androidx.activity.compose.BackHandler { ui.personal = null }
            personal()
            return
        }
        val owner = remember(profile, video) { PanelOwner() }
        var started by remember(owner) { mutableStateOf<Boolean?>(null) }
        val keepPlaying by rememberUpdatedState(whileBrowsing)
        DisposableEffect(owner) {
            onDispose {
                owner.viewModelStore.clear()
                if (video) io.launch {
                    switching.withLock { YouTubeAccountScopes.leaveVideos(app, profile, owner) }
                } else if (!keepPlaying) pause()
            }
        }
        LaunchedEffect(owner) {
            try {
                switching.withLock {
                    if (video) {
                        pause()
                        withContext(Dispatchers.IO) { YouTubeAccountScopes.open(app, profile, owner) }
                    } else if (!startMusic(app, profile)) return@LaunchedEffect
                    started = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                started = false
            }
        }
        when (started) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            false -> Text(stringResource(R.string.mopt_start_failed))
            true -> {
                val accounts = viewModel<YouTubeAccountViewModel>(viewModelStoreOwner = owner) { YouTubeAccountViewModel(app) }
                LaunchedEffect(accounts) { accounts.refresh() }
                if (video) Videos(owner, accounts, download, save, resume, ui)
                else CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner) {
                    Music(owner, accounts, ui)
                }
            }
        }
    }
}

@Composable
internal fun Strip(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically, content)
}

@Composable
internal fun Choice(label: String, selected: Boolean = false, action: () -> Unit) {
    // The app's own chip, so buttons here match the rest of the app (not Android's stock purple chips).
    MediaChip(label, selected, action)
}

@Composable
internal fun Accounts(accounts: YouTubeAccountViewModel, name: String) {
    val context = LocalContext.current
    val state by accounts.state.collectAsState()
    val code = state.code
    // Open the sign-in page once for each new code, in a browser (never the YouTube app).
    var openedFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(code) {
        if (code != null && code != openedFor) {
            openedFor = code
            state.activateLink?.let { YouTubeSignInReturn.openActivatePage(context, it) }
        }
    }
    val clipboard = LocalClipboardManager.current
    AccountPage(state, name,
        select = accounts::selectAccount, signIn = accounts::startSignIn, signOut = accounts::signOut, cancel = accounts::cancelSignIn,
        refresh = { if (state.signedIn) accounts.refreshAccountInfo() else accounts.refresh() },
        openPage = { state.activateLink?.let { YouTubeSignInReturn.openActivatePage(context, it) } },
        copy = { clipboard.setText(AnnotatedString(it)) })
}

@Composable
internal fun AccountPage(state: YouTubeAccountState, name: String, select: (Int) -> Unit, signIn: () -> Unit, signOut: () -> Unit,
                         cancel: () -> Unit, refresh: () -> Unit, openPage: () -> Unit, copy: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(stringResource(R.string.look_account_about, name), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (!state.checked) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
            state.error?.let { Text(it, Modifier.padding(top = 10.dp), color = colors.error) }
        }
        items(state.accounts, key = { it.id }) { account ->
            MediaCard(Modifier.clickable(enabled = !account.selected) { select(account.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        Text(account.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                        if (!account.avatar.isNullOrBlank()) AsyncImage(account.avatar, null, Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(account.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        account.detail?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (account.selected) Text(stringResource(R.string.look_selected), color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        item {
            val code = state.code
            if (code != null) MediaCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.look_code_title), color = colors.onSurfaceVariant)
                    Text(code, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineLarge, color = colors.primary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                    Text(stringResource(R.string.look_code_at, state.url), Modifier.padding(top = 4.dp, bottom = 14.dp), color = colors.onSurface)
                    Button(openPage, Modifier.fillMaxWidth()) { Text(stringResource(R.string.look_open_page)) }
                    Row {
                        TextButton({ copy(code) }) { Text(stringResource(R.string.nutube_copy_code)) }
                        TextButton(cancel) { Text(stringResource(R.string.touch_action_cancel)) }
                    }
                }
            } else if (state.checked) Column {
                Button(signIn, Modifier.fillMaxWidth()) {
                    Text(stringResource(if (state.signedIn) R.string.look_add_account else R.string.look_sign_in))
                }
                Row {
                    TextButton(refresh) { Text(stringResource(R.string.look_refresh)) }
                    if (state.signedIn) TextButton(signOut) { Text(stringResource(R.string.look_sign_out), color = colors.error) }
                }
            }
        }
    }
}
