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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import androidx.compose.ui.text.input.PasswordVisualTransformation

/**
 * Every Music setting. The page's ⚙ and Settings › Music both draw this list, so the two match.
 * [onImports] opens the imports inside the Music page; without it they open over the page.
 * [appSwitches]: the app's own Music switches (play while browsing, background play), shown on the page's ⚙;
 * Settings › Music already has them above this list. [scroll]: false inside Settings, whose list already scrolls.
 */
@Composable
internal fun MusicOptions(appSwitches: Boolean = true, scroll: Boolean = true, onImports: (() -> Unit)? = null) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val settings = MusicSettings
    val player = MusicPlayer
    val registry = MusicAddonRegistry
    LaunchedEffect(app) {
        settings.init(app)
        registry.init(app)
        withContext(Dispatchers.IO) { library.internetArchive.init(app) }
        MusicLosslessOutput.init(app)
        MusicLosslessOutput.refresh()
    }
    val audio by settings.audioQuality.collectAsState()
    val autoplay by settings.autoplay.collectAsState()
    val silence by settings.skipSilence.collectAsState()
    val speed by settings.playbackSpeed.collectAsState()
    val even by settings.evenVolume.collectAsState()
    val fade by settings.fadeSeconds.collectAsState()
    val equalizer by settings.equalizerPreset.collectAsState()
    val prefer by settings.preferAddonSources.collectAsState()
    val songsOnly by settings.songsNotVideos.collectAsState()
    val addons by registry.configs.collectAsState()
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    @Composable fun s(id: Int) = stringResource(id)
    Column(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        if (appSwitches) MobileMedia.musicSwitches?.invoke()
        OptionPanel {
        var accounts by remember { mutableStateOf(false) }
        ListItem(
            headlineContent = { Text(s(R.string.macc_title)) },
            supportingContent = { Text(s(R.string.macc_entry_sub)) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.clickable { accounts = true },
        )
        if (accounts) Over(s(R.string.macc_title), { accounts = false }) { MusicAccountsOver() }
        // Which rows Music Home shows, and in what order.
        var editHome by remember { mutableStateOf(false) }
        ListItem(
            headlineContent = { Text(s(R.string.mhome_home_rows)) },
            supportingContent = { Text(s(R.string.mhome_home_rows_sub)) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.clickable { editHome = true },
        )
        if (editHome) MusicTheme { MusicHomeRowsSheet { editHome = false } }
        var imports by remember { mutableStateOf(false) }
        ListItem(
            headlineContent = { Text(s(R.string.mimp_title)) },
            supportingContent = { Text(s(R.string.mimp_entry_sub)) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.clickable { if (onImports != null) onImports() else imports = true },
        )
        if (imports) Over(s(R.string.mimp_title), { imports = false }) { MusicTheme { MusicImportPage(onOpen = null) } }
        // Song download folder and quality, Wi-Fi and Google Drive now live in Settings › Downloads.
        }
        OptionPanel {
        Text(s(R.string.mopt_streaming_quality))
        Strip { MusicAudioQuality.entries.forEach { Choice(s(it.labelRes), it == audio) { player.setAudioQuality(it) } } }
        val best by library.internetArchive.quality.collectAsState()
        Text(s(R.string.march_quality))
        Strip { ArchiveQuality.entries.forEach { Choice(s(it.label()), it == best) { library.internetArchive.setQuality(it) } } }
        Text(s(R.string.march_best_how), style = MaterialTheme.typography.bodySmall)
        Toggle(s(R.string.mopt_songs_not_videos), songsOnly, settings::setSongsNotVideos)
        Toggle(s(R.string.mopt_autoplay), autoplay, player::setAutoplay)
        Toggle(s(R.string.mopt_skip_silence), silence, player::setSkipSilence)
        Text(s(R.string.mopt_speed))
        Strip { listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f).forEach { Choice("$it×", it == speed) { player.setPlaybackSpeed(it) } } }
        Toggle(s(R.string.mopt_even_volume), even, settings::setEvenVolume)
        Text(s(R.string.mopt_fade))
        Strip { listOf(0, 1, 2, 3, 5, 8, 10).forEach { Choice(stringResource(R.string.mopt_seconds, it), it == fade) { player.setFadeSeconds(it) } } }
        Text(s(R.string.mopt_equalizer))
        Strip { MusicEqualizerPreset.entries.forEach { Choice(s(it.labelRes), it == equalizer) { player.setEqualizerPreset(it) } } }
        }
        OptionGroup(s(R.string.mopt_music_addons)) {
        Toggle(s(R.string.mopt_prefer_addons), prefer, settings::setPreferAddonSources)
        var testStatus by remember { mutableStateOf("") }
        if (testStatus.isNotEmpty()) Text(testStatus)
        val checking = s(R.string.mopt_checking)
        val connected = s(R.string.mopt_connected)
        val unreachable = s(R.string.mopt_unreachable)
        addons.forEach { addon ->
            Toggle(addon.name, addon.enabled) { registry.setEnabled(addon.id, it) }
            Strip {
                addon.qualities.forEach { Choice(it.label, addon.quality == it.value) { registry.setQuality(addon.id, it.value) } }
                Choice(s(R.string.mopt_test_connection)) {
                    if (!busy) scope.launch {
                        busy = true
                        try {
                            testStatus = checking.format(addon.name)
                            val ok = withContext(Dispatchers.IO) { registry.test(addon.baseUrl).isSuccess }
                            testStatus = (if (ok) connected else unreachable).format(addon.name)
                        } finally { busy = false }
                    }
                }
                Confirm(s(R.string.mopt_remove_addon)) { registry.remove(addon.id) }
            }
        }
        SearchBox(url, s(R.string.mopt_manifest_url), { url = it }, s(R.string.mopt_install)) {
            if (!busy && url.isNotBlank()) scope.launch {
                busy = true
                val entered = url.trim()
                error = withContext(Dispatchers.IO) { registry.add(entered).isFailure }
                if (!error) url = ""
                busy = false
            }
        }
        if (busy) LinearProgressIndicator()
        if (error) Text(s(R.string.mopt_connect_failed))
        }
    }
}

@Composable
internal fun ColumnScope.LastFmSetting() {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val scrobbler = MusicScrobbler
    val account by scrobbler.config.collectAsState()
    val clients = library.integrations
    val keys by clients.lastFm.collectAsState()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    @Composable fun s(id: Int) = stringResource(id)
    if (!keys.ready) ClientForm(false)
    else if (account.configured) {
        Toggle(stringResource(R.string.mopt_scrobble_as, account.username), account.enabled) { scrobbler.setEnabled(app, it) }
        Choice(s(R.string.mopt_disconnect)) { scrobbler.logout(app) }
    } else {
        if (!busy) Confirm(s(R.string.mopt_remove_lastfm_keys)) { clients.store(false, "", "") }
        OutlinedTextField(username, { username = it }, label = { Text(s(R.string.mopt_lastfm_username)) }, singleLine = true)
        OutlinedTextField(password, { password = it }, label = { Text(s(R.string.mopt_lastfm_password)) },
            singleLine = true, visualTransformation = PasswordVisualTransformation())
        Choice(s(R.string.mopt_connect_lastfm)) {
            if (!busy) scope.launch {
                busy = true
                try { error = scrobbler.login(app, username, password).isFailure }
                finally { password = ""; busy = false }
            }
        }
        if (busy) LinearProgressIndicator()
        if (error) Text(s(R.string.mopt_connect_failed))
    }
}

/** A page of its own over the settings. */
@Composable
private fun Over(title: String, close: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(close, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                MediaHeader(title, onBack = close)
                content()
            }
        }
    }
}

@Composable
internal fun Party() {
    val context = LocalContext.current
    val manager = MusicPartyManager
    val party by manager.state.collectAsState()
    val colors = MaterialTheme.colorScheme
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            party.error?.let { Text(it, Modifier.padding(bottom = 10.dp), color = colors.error) }
            if (!party.running) MediaNotice(MediaIcons.Party, stringResource(R.string.look_party_title), stringResource(R.string.look_party_about),
                stringResource(R.string.look_party_start)) { manager.start(context.applicationContext) }
            else MediaCard {
                val link = party.url.orEmpty()
                val label = stringResource(R.string.look_party_link)
                Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Text(link, Modifier.padding(top = 4.dp, bottom = 12.dp), color = colors.primary, style = MaterialTheme.typography.titleMedium)
                Button({ sharePlainText(context, label, link) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.look_share)) }
                Toggle(stringResource(R.string.look_party_approve), party.requireApproval, manager::setRequireApproval)
                Toggle(stringResource(R.string.look_party_lock), party.locked, manager::setLocked)
                TextButton({ manager.stop() }) { Text(stringResource(R.string.look_party_end), color = colors.error) }
            }
        }
        if (party.pending.isNotEmpty()) item {
            Text(stringResource(R.string.look_party_requests), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLarge)
        }
        items(party.pending) { request ->
            MediaCard {
                Text(request.song.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(listOf(request.song.artist, request.guestName).filter { it.isNotBlank() }.joinToString(" · "), color = colors.onSurfaceVariant)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ manager.approvePending(request.id) }) { Text(stringResource(R.string.look_approve)) }
                    TextButton({ manager.rejectPending(request.id) }) { Text(stringResource(R.string.look_decline)) }
                }
            }
        }
    }
}

@Composable
internal fun ClientForm(drive: Boolean) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    Text(stringResource(if (drive) R.string.mopt_drive_client_note else R.string.mopt_lastfm_client_note))
    Text(stringResource(R.string.mopt_stored_encrypted), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(id, { id = it }, label = { Text(stringResource(if (drive) R.string.mopt_client_id else R.string.mopt_api_key)) },
        singleLine = true, visualTransformation = PasswordVisualTransformation())
    OutlinedTextField(secret, { secret = it }, label = { Text(stringResource(if (drive) R.string.mopt_client_secret else R.string.mopt_shared_secret)) },
        singleLine = true, visualTransformation = PasswordVisualTransformation())
    Button({ library.integrations.store(drive, id, secret); id = ""; secret = "" },
        enabled = id.isNotBlank() && secret.isNotBlank()) { Text(stringResource(R.string.mopt_save_on_device)) }
}
