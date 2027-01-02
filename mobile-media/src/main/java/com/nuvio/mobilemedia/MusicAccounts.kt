/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.YouTubeAccountViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One place Music signs in to. [signedIn] is who is signed in there, null when nobody is. */
internal class MusicService(val name: String, val about: Int, val color: Color, val signedIn: String?, val content: @Composable () -> Unit)

private const val YOUTUBE = "YouTube Music"

/** Every sign-in of Music in one list. A new place is one more line of it. */
@Composable
internal fun MusicAccountsPage(youtube: YouTubeAccountViewModel) {
    val app = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { library.spotifyWeb.init(app) }
            runCatching { library.internetArchive.init(app) }
            runCatching { MusicScrobbler.init(app) }
        }
    }
    val tube by youtube.state.collectAsState()
    val spotify by library.spotifyWeb.state.collectAsState()
    val archive by library.internetArchive.account.collectAsState()
    val jamendo by JamendoMusic.key.collectAsState()
    val lastFm by MusicScrobbler.config.collectAsState()
    val connected = stringResource(R.string.macc_connected)
    MusicAccountsContent(listOf(
        MusicService(YOUTUBE, R.string.macc_youtube, Color(0xFFD93025), if (tube.signedIn) tube.accountName ?: connected else null) {
            // A list of its own inside this one, so it needs an end.
            Box(Modifier.heightIn(max = 560.dp)) { Accounts(youtube, "Music") }
        },
        MusicService("Spotify", R.string.macc_spotify, Color(0xFF1B8A45), connected.takeIf { spotify.signedIn }) { SpotifySignIn(spotify.signedIn) },
        MusicService("Internet Archive", R.string.macc_archive, Color(0xFF6B6F80), archive.name.takeIf { archive.signedIn }) { ArchiveAccountSetting() },
        MusicService("Jamendo", R.string.macc_jamendo, Color(0xFFC2185B), connected.takeIf { jamendo.isNotBlank() }) { JamendoKey() },
        MusicService("Last.fm", R.string.macc_lastfm, Color(0xFFB3261E), lastFm.username.takeIf { lastFm.configured }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { LastFmSetting() }
        },
    ), front = YOUTUBE.takeIf { tube.code != null })
}

@Composable
internal fun MusicAccountsContent(services: List<MusicService>, front: String? = null) = MusicTheme {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // A sign-in that waits for its code to be entered shows it, also when it was started somewhere else.
    LaunchedEffect(front) { if (front != null) open = front }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Words(stringResource(R.string.macc_about))
        services.forEach { service ->
            key(service.name) {
                MediaCard {
                    val shown = open == service.name
                    Row(Modifier.fillMaxWidth().clickable { open = if (shown) null else service.name }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(service.color), Alignment.Center) {
                            Text(service.name.take(1), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(service.name, color = MusicPalette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(service.signedIn ?: stringResource(service.about), color = if (service.signedIn != null) MusicPalette.accent else MusicPalette.textSecondary,
                                fontSize = 13.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(if (shown) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MusicPalette.textSecondary)
                    }
                    if (shown) Column(Modifier.fillMaxWidth().padding(top = 14.dp)) { service.content() }
                }
            }
        }
    }
}

@Composable
private fun SpotifySignIn(signedIn: Boolean) {
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.mimp_no_browser)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (signedIn) {
            Words(stringResource(R.string.macc_spotify_how))
            Choice(stringResource(R.string.mimp_sign_out), action = library.spotifyWeb::signOut)
        } else {
            Words(stringResource(R.string.mimp_web_how))
            if (MobileMedia.signInQr != null) Words(stringResource(R.string.macc_spotify_tv))
            Button({
                runCatching { context.startActivity(Intent(context, SpotifyLoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { android.widget.Toast.makeText(context, noBrowser, android.widget.Toast.LENGTH_LONG).show() }
            }) { Text(stringResource(R.string.mimp_sign_in)) }
        }
    }
}

/** The same page over Music's settings, which have no YouTube account at hand. */
@Composable
internal fun MusicAccountsOver() {
    val app = LocalContext.current.applicationContext
    val owner = remember { PanelOwner() }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val accounts = viewModel<YouTubeAccountViewModel>(viewModelStoreOwner = owner) { YouTubeAccountViewModel(app) }
    LaunchedEffect(accounts) { accounts.refresh() }
    MusicAccountsPage(accounts)
}
