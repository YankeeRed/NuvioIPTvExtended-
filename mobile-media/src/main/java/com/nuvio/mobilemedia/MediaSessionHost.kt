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
    /** The phone's small window for a video when the app is left. */
    var videoWindow: VideoWindow? = null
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

    /** Used with a remote: nothing can be swiped away. */
    var onTv by mutableStateOf(false)

    fun stopMusic() { MusicRuntime.current?.musicPlayer?.stop() }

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

    /** Names of the sign-ins [signIn] knows. */
    val signIns: Set<String> get() = com.nuvio.mobilemedia.music.SignInStores.ids

    /** The sign-in [id] of a profile, for a backup that is locked with a password. Null when nobody is signed in. */
    suspend fun signIn(context: Context, profile: Int, id: String): String? =
        withContext(Dispatchers.IO) { com.nuvio.mobilemedia.music.SignInStores.read(context.applicationContext, profile, id) }

    /** Puts back what [signIn] gave. False when somebody is signed in there already. */
    suspend fun restoreSignIn(context: Context, profile: Int, id: String, text: String): Boolean =
        withContext(Dispatchers.IO) { com.nuvio.mobilemedia.music.SignInStores.write(context.applicationContext, profile, id, text) }

    /** Music reads its sign-ins when it starts, so after [restoreSignIn] it starts anew the next time it is opened. */
    suspend fun startAnew(context: Context, profile: Int) = withContext(Dispatchers.Main.immediate) { if (music?.id == profile) closeMusic(context) }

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

    /** On a TV: draws a link as a code for the phone's camera. Null on a phone, which opens the page itself. */
    var signInQr: (@Composable (link: String) -> Unit)? = null

    /** Starts Music for [profile] if it isn't running yet (Settings › Downloads reads its song settings). */
    suspend fun ensureMusic(app: Context, profile: Int): Boolean = switching.withLock {
        if (MusicRuntime.current?.profile == profile) true else startMusic(app, profile)
    }

    /** Set by the app: gets its settings ready without a screen and says whose Music to open; null when Music is off. */
    var forCar: (suspend () -> Int?)? = null

    /** Android Auto connected. False when there is no Music to show. */
    internal suspend fun startForCar(app: Context): Boolean = withContext(Dispatchers.Main) {
        val profile = forCar?.invoke() ?: return@withContext false
        // Never away from the profile that is on.
        MusicRuntime.current?.let { return@withContext it.profile == profile }
        ensureMusic(app, profile)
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

    /**
     * The new look around a page or the bar: Free-Tube's film ([video] true) or Music's hi-fi (false). Null leaves the
     * app's own look.
     */
    @Composable
    fun Look(video: Boolean?, content: @Composable () -> Unit) =
        MediaSkinned(when (video) { null -> MediaSkin.PLAIN; true -> MediaSkin.FILM; false -> MediaSkin.HIFI }, content)

    /** The page color of the new look. */
    val lookGround: androidx.compose.ui.graphics.Color get() = SkinGround

    /** The app's bottom bar while Free-Tube or Music is open, in the section's own look. [room]: the space the phone's own buttons need. */
    @Composable
    fun BottomBar(video: Boolean, tabs: List<SectionTab>, pick: (String) -> Unit, room: PaddingValues, player: @Composable () -> Unit) =
        Look(video) { SectionBar(video, tabs, pick, room, player = player) }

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
        /** The arrow beside the name: out of the section, back to the rest of the app. */
        onBack: (() -> Unit)?,
        /** A page of the app's own screen, whose menu bar shows what [onTabs] hands over; false when opened over another page. */
        inline: Boolean,
        onTabs: (List<SectionTab>, (String) -> Unit) -> Unit = { _, _ -> },
        personal: @Composable () -> Unit,
    ) {
        val app = LocalContext.current.applicationContext
        var online by rememberSaveable(profile, video) { mutableStateOf(true) }
        val ui = remember(profile, video) { MediaUi() }
        ui.inline = inline
        // The bottom row: Free-Tube and Music are sections of their own, with their own places in place of the app's menu.
        val feeds = remember(ui.panel, ui.taps) { if (video) YouTubeSettings.visibleTabs(app) else emptyList() }
        val feed = ui.shownTab ?: ui.videoTab ?: remember { if (video) YouTubeSettings.lastTab(app) else YtTab.HOME }
        val section = if (!online) TubeSection.LIBRARY else if (ui.searchOpen) TubeSection.SEARCH else sectionOf(feed)
        val tabs = if (video) tubeTabs(feeds, section) else musicTabs(if (ui.personal != null) MusicTab.LOCAL else ui.musicTab)
        fun openFeed(tab: YtTab) {
            online = true; ui.panel = ""; ui.searchOpen = false; ui.videoTab = tab; ui.taps++; ui.tabTaps++
        }
        fun pick(id: String) {
            if (!video) {
                online = true; ui.personal = null; ui.panel = ""; ui.musicTab = MusicTab.valueOf(id); ui.taps++; ui.tabTaps++
                return
            }
            val wanted = TubeSection.valueOf(id)
            if (wanted == TubeSection.SEARCH) {
                online = true; ui.panel = ""; ui.searchOpen = true; ui.taps++
                return
            }
            val first = wanted.opensOn(feeds)
            if (first != null) openFeed(first) else { ui.panel = ""; ui.searchOpen = false; online = false; ui.taps++ }
        }
        SideEffect { onTabs(tabs, ::pick) }
        // Back goes to the section's Home first, and from there out of the section.
        val home = tabs.firstOrNull { it.id == MusicTab.HOME.name }
        androidx.activity.compose.BackHandler(resume == null && home?.selected == false) { pick(MusicTab.HOME.name) }
        if (inline) PanelPage(profile, video, resume, whileBrowsing, download, save, title, onBack, personal, ui, online, section, feeds, ::openFeed) { online = false }
        else Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                PanelPage(profile, video, resume, whileBrowsing, download, save, title, onBack, personal, ui, online, section, feeds, ::openFeed) { online = false }
            }
            if (!(ui.watching && online)) SectionRow(tabs, ::pick)
        }
    }

    @Composable
    private fun PanelPage(
        profile: Int, video: Boolean, resume: String?, whileBrowsing: Boolean, download: (String, String, String) -> Unit,
        save: (String, String, String, String) -> Unit, title: String, onBack: (() -> Unit)?, personal: @Composable () -> Unit,
        ui: MediaUi, online: Boolean, section: TubeSection, feeds: List<YtTab>, openFeed: (YtTab) -> Unit, openSaved: () -> Unit,
    ) {
        val app = LocalContext.current.applicationContext
        // The heading: the page's name and its icons, or the page opened from them with a back arrow.
        val panelTitle = when (ui.panel) {
            "Account" -> stringResource(if (video) R.string.media_account else R.string.macc_title)
            "Settings" -> stringResource(R.string.media_settings)
            "Party" -> stringResource(R.string.media_party)
            "Listening" -> stringResource(R.string.mstats_title)
            "Queue" -> stringResource(R.string.media_queue)
            "Lyrics" -> stringResource(R.string.media_lyrics)
            "Downloads" -> stringResource(R.string.media_downloads)
            "Drive" -> "Google Drive"
            "Import" -> stringResource(R.string.mimp_title)
            "Archive" -> "Internet Archive"
            "Jamendo" -> "Jamendo"
            else -> null
        }
        if (ui.watching && online) {
            // A video is playing: no heading or tabs over it.
        } else if (panelTitle != null) {
            // Imports is a page of the settings.
            MediaHeader(panelTitle, onBack = { if (ui.panel != "Archive" || com.nuvio.mobilemedia.music.MusicRuntime.current?.internetArchive?.back() != true) ui.panel = if (ui.panel == "Import") "Settings" else "" })
        } else {
            // In the new look the heading names the place picked in the bottom row.
            val place = when {
                LocalMediaSkin.current == MediaSkin.PLAIN -> title
                video -> when (section) {
                    TubeSection.HOME -> title
                    TubeSection.SHORTS -> stringResource(R.string.nutube_tab_shorts)
                    TubeSection.SEARCH -> stringResource(R.string.media_search)
                    TubeSection.SUBSCRIPTIONS -> stringResource(R.string.nutube_tab_subscriptions)
                    TubeSection.LIBRARY -> stringResource(R.string.music_tab_library)
                }
                ui.personal != null -> stringResource(MusicTab.LOCAL.titleRes)
                ui.musicTab == MusicTab.HOME -> title
                else -> stringResource(ui.musicTab.titleRes)
            }
            MediaHeader(place, onBack) {
                if (online && ui.personal == null) {
                    if (!video) MediaIconButton(MediaIcons.Party, stringResource(R.string.media_party)) { ui.panel = "Party" }
                    if (!video) MediaIconButton(MediaIcons.Listening, stringResource(R.string.mstats_title)) { ui.panel = "Listening" }
                    MediaIconButton(MediaIcons.Account, stringResource(if (video) R.string.media_account else R.string.macc_title)) { ui.panel = "Account" }
                    MediaIconButton(MediaIcons.Settings, stringResource(R.string.media_settings)) { ui.panel = "Settings" }
                }
            }
            // The feeds of the place picked in the bottom row, when it has more than one.
            val shown = section.feeds.filter { it in feeds }
            if (video && (shown.size > 1 || section == TubeSection.LIBRARY)) MediaTabRow {
                val now = ui.shownTab ?: ui.videoTab
                shown.forEach { tab -> MediaChip(stringResource(tab.titleRes), online && now == tab) { openFeed(tab) } }
                if (section == TubeSection.LIBRARY) MediaChip(stringResource(R.string.media_saved), !online) { openSaved() }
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(if (film && !LocalChoiceButtons.current) 21.dp else 6.dp),
        Alignment.CenterVertically, content)
}

@Composable
internal fun Choice(label: String, selected: Boolean = false, action: () -> Unit) {
    // The app's own chip, so buttons here match the rest of the app (not Android's stock purple chips).
    MediaChip(label, selected, action)
}

@Composable
internal fun Accounts(accounts: YouTubeAccountViewModel, name: String) = CompositionLocalProvider(LocalChoiceButtons provides true) {
    val context = LocalContext.current
    val state by accounts.state.collectAsState()
    val code = state.code
    // Open the sign-in page once for each new code, in a browser (never the YouTube app).
    var openedFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(code) {
        if (code != null && code != openedFor && MobileMedia.signInQr == null) {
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
                    state.activateLink?.let { link -> MobileMedia.signInQr?.let { qr -> qr(link); Spacer(Modifier.height(12.dp)) } }
                    Text(stringResource(R.string.look_code_title), color = colors.onSurfaceVariant)
                    Text(code, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineLarge, color = colors.primary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                    Text(stringResource(R.string.look_code_at, state.url), Modifier.padding(top = 4.dp, bottom = 14.dp), color = colors.onSurface)
                    if (MobileMedia.signInQr == null) MediaButton(openPage, Modifier.fillMaxWidth()) { Text(stringResource(R.string.look_open_page)) }
                    Row {
                        TextButton({ copy(code) }) { Text(stringResource(R.string.nutube_copy_code)) }
                        TextButton(cancel) { Text(stringResource(R.string.touch_action_cancel)) }
                    }
                }
            } else if (state.checked) Column {
                MediaButton(signIn, Modifier.fillMaxWidth()) {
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
