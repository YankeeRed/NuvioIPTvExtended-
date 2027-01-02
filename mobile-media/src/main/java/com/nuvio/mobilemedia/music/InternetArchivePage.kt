/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.Choice
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.SearchBox
import com.nuvio.mobilemedia.Strip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A list that comes in pages, as far as it is read. */
internal data class ArchiveList(val shows: List<ArchiveShow> = emptyList(), val loading: Boolean = true, val failed: Boolean = false, val more: Boolean = false, val pages: Int = 0)

internal data class ArchiveStart(val popular: ArchiveList = ArchiveList(), val bands: ArchiveList = ArchiveList(), val releases: ArchiveList = ArchiveList())

/** What the pages' buttons do, so they can be drawn without the Internet. */
internal class ArchiveActions(
    val search: (String) -> Unit = {}, val open: (ArchiveShow) -> Unit = {}, val favorites: () -> Unit = {}, val account: () -> Unit = {},
    val quality: (ArchiveQuality) -> Unit = {}, val more: () -> Unit = {}, val retry: () -> Unit = {}, val play: (List<Song>, Int) -> Unit = { _, _ -> },
    val favorite: (ArchiveShow, Boolean) -> Unit = { _, _ -> }, val newest: (Boolean) -> Unit = {}, val inside: (String) -> Unit = {},
    val download: (ArchiveShow, List<Song>) -> Unit = { _, _ -> },
)

private suspend fun <T> tried(block: suspend () -> T): T? = try { block() } catch (error: CancellationException) { throw error } catch (error: Exception) { null }

private fun readAll(found: List<ArchiveShow>?) = ArchiveList(found.orEmpty(), loading = false, failed = found == null)

@Composable
internal fun InternetArchivePage(onPlay: (List<Song>, Int) -> Unit) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val archive = InternetArchive
    val account by archive.account.collectAsState()
    val quality by archive.quality.collectAsState()
    val places by archive.places.collectAsState()
    val favorites by archive.favorites.collectAsState()
    val downloads = MusicDownloads.state.collectAsState()
    val saved by remember(downloads) { derivedStateOf { downloads.value.completed.mapTo(HashSet()) { it.videoId } as Set<String> } }
    // Only what the pages show of it: the place in the song changes all the time.
    val player = MusicPlayer.state.collectAsState()
    val playingId by remember(player) { derivedStateOf { player.value.song?.videoId } }
    val playing by remember(player) { derivedStateOf { player.value.isPlaying } }
    var start by remember { mutableStateOf(ArchiveStart()) }
    var tries by remember { mutableIntStateOf(0) }
    var signing by remember { mutableStateOf(false) }
    val notTaken = stringResource(R.string.march_not_taken)
    val needAccount = stringResource(R.string.march_need_account)
    LaunchedEffect(tries) {
        withContext(Dispatchers.IO) { runCatching { archive.init(app) } }
        if (start.popular.shows.isEmpty()) start = start.copy(popular = ArchiveList())
        launch { if (start.popular.shows.isEmpty()) start = start.copy(popular = readAll(tried { archive.popular() })) }
        launch { if (start.bands.shows.isEmpty()) start = start.copy(bands = readAll(tried { archive.bands() })) }
        launch { if (start.releases.shows.isEmpty()) start = start.copy(releases = readAll(tried { archive.releases() })) }
    }
    LaunchedEffect(account.signedIn, tries) { if (account.signedIn && favorites == null) tried { archive.loadFavorites() } }
    fun say(text: String) = android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()
    fun heart(show: ArchiveShow, on: Boolean) {
        if (!account.signedIn) { say(needAccount); signing = true; return }
        scope.launch { if (tried { archive.favorite(show, on) } != true) say(notTaken) }
    }
    val open: (ArchiveShow) -> Unit = { archive.open(if (it.artist) ArchivePlace.Artist(it) else ArchivePlace.Show(it)) }
    val pages = rememberSaveableStateHolder()
    val place = places.lastOrNull()
    pages.SaveableStateProvider("${places.size}:" + when (place) {
        null -> "start"
        is ArchivePlace.Found -> place.words
        is ArchivePlace.Artist -> place.show.id
        is ArchivePlace.Show -> place.show.id
        ArchivePlace.Favorites -> "favorites"
    }) {
        when (place) {
            null -> ArchiveStartContent(start, account, quality, favorites, ArchiveActions(search = archive::search, open = open, favorites = { archive.open(ArchivePlace.Favorites) },
                account = { signing = true }, quality = archive::setQuality, retry = { tries++ }))
            is ArchivePlace.Found -> Paged(place, { page -> archive.search(place.words, page) }) { list, more, retry ->
                ArchiveListContent(list, place.words, null, false, ArchiveActions(search = archive::search, open = open, more = more, retry = retry))
            }
            is ArchivePlace.Artist -> {
                var newest by rememberSaveable { mutableStateOf(false) }
                var inside by rememberSaveable { mutableStateOf("") }
                Paged(Triple(place, newest, inside), { page -> archive.of(place.show, inside, newest, page) }) { list, more, retry ->
                    ArchiveListContent(list, inside, place.show, newest, ArchiveActions(open = open, more = more, retry = retry, newest = { newest = it }, inside = { inside = it }))
                }
            }
            is ArchivePlace.Show -> {
                var again by remember { mutableIntStateOf(0) }
                val album by produceState<Result<ArchiveAlbum>?>(null, place, again) { value = null; value = tried { archive.album(place.show.id) }.let { if (it == null) Result.failure(IllegalStateException()) else Result.success(it) } }
                val songs = remember(album, quality) { album?.getOrNull()?.let { archive.songs(it) }.orEmpty() }
                ArchiveShowContent(place.show, album, songs, playingId, playing, favorites?.any { it.id == place.show.id } == true,
                    ArchiveActions(play = onPlay, retry = { again++ }, favorite = ::heart, download = { show, list ->
                        MusicDownloads.downloadAll(list, collection = musicFolder("$ARCHIVE_ID${show.id}", listOf(show.by, show.date, ArchiveRead.place(show)).filter { it.isNotBlank() }.joinToString(" - "), album = true))
                        say(app.resources.getQuantityString(R.plurals.music_dl_collection_added, list.size, list.size))
                    }), saved)
            }
            ArchivePlace.Favorites -> ArchiveListContent(ArchiveList(favorites.orEmpty(), loading = favorites == null), null, null, false, ArchiveActions(open = open))
        }
    }
    if (signing) LocalSheet({ signing = false }) { ArchiveSignInSheet(account, { signing = false }) }
}

/** Reads a list page by page. What was read is kept, so coming back finds the same place in it. */
@Composable
private fun Paged(key: Any, read: suspend (Int) -> List<ArchiveShow>, content: @Composable (ArchiveList, more: () -> Unit, retry: () -> Unit) -> Unit) {
    val name = key.toString()
    val kept = InternetArchive.lists
    var list by remember(name) { mutableStateOf(kept[name] ?: ArchiveList()) }
    var wanted by remember(name) { mutableIntStateOf(list.pages.coerceAtLeast(1)) }
    var tries by remember { mutableIntStateOf(0) }
    val load by rememberUpdatedState(read)
    LaunchedEffect(name, wanted, tries) {
        while (list.pages < wanted) {
            list = list.copy(loading = true, failed = false)
            val found = tried { load(list.pages + 1) }
            if (found == null) { list = list.copy(loading = false, failed = true); break }
            val known = list.shows.mapTo(HashSet()) { it.id }
            list = ArchiveList(list.shows + found.filter { it.id !in known }, loading = false, more = found.size >= InternetArchiveStore.PAGE, pages = list.pages + 1)
            if (kept.size > 30) kept.clear()
            kept[name] = list
        }
    }
    content(list, { if (!list.loading && list.more && !list.failed) wanted = list.pages + 1 }, { tries++ })
}

@Composable
internal fun ArchiveStartContent(start: ArchiveStart, account: ArchiveAccount, quality: ArchiveQuality, favorites: List<ArchiveShow>?, actions: ArchiveActions) {
    var words by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "search") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Words(stringResource(R.string.march_about), Modifier.padding(bottom = 4.dp))
                SearchBox(words, stringResource(R.string.march_search), { words = it }) { if (words.isNotBlank()) actions.search(words) }
                Strip {
                    if (account.signedIn) Choice(stringResource(R.string.march_favorites), action = actions.favorites)
                    Choice(if (account.signedIn) account.name else stringResource(R.string.march_sign_in), action = actions.account)
                }
                Text(stringResource(R.string.march_quality), Modifier.padding(top = 10.dp), color = MusicPalette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Strip { ArchiveQuality.entries.forEach { Choice(stringResource(it.label()), it == quality) { actions.quality(it) } } }
                if (quality == ArchiveQuality.AUTO) Words(stringResource(R.string.march_auto_how))
            }
        }
        if (!favorites.isNullOrEmpty()) row("favorites", R.string.march_favorites, ArchiveList(favorites.take(20), loading = false), actions)
        row("popular", R.string.march_popular, start.popular, actions)
        row("bands", R.string.march_bands, start.bands, actions)
        row("releases", R.string.march_releases, start.releases, actions)
    }
}

internal fun ArchiveQuality.label() = when (this) {
    ArchiveQuality.AUTO -> R.string.march_auto
    ArchiveQuality.LOSSLESS -> R.string.march_lossless
    ArchiveQuality.SMALL -> R.string.march_small
}

private fun LazyListScope.row(key: String, title: Int, list: ArchiveList, actions: ArchiveActions) {
    item(key = key) {
        Column(Modifier.padding(top = 20.dp)) {
            MusicSectionHeader(stringResource(title))
            Spacer(Modifier.height(10.dp))
            when {
                list.failed -> Failed(actions.retry)
                list.loading -> Box(Modifier.fillMaxWidth().height(190.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = MusicPalette.accent) }
                else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list.shows, key = { it.id }) { show ->
                        Column(Modifier.width(136.dp).clip(RoundedCornerShape(12.dp)).clickable { actions.open(show) }) {
                            MusicArtwork(show.cover, Modifier.size(136.dp), cornerRadius = 12.dp, artworkPx = 300)
                            Text(if (show.artist || show.kind != "etree") show.title else show.by, Modifier.padding(top = 6.dp), color = MusicPalette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(show.about(named = show.kind != "etree"), color = MusicPalette.textSecondary, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private fun day(date: String) = runCatching { dates.format(LocalDate.parse(date)) }.getOrDefault(date)

/** The line under a name. With [named] the place or title is above it already. */
@Composable
private fun ArchiveShow.about(named: Boolean): String = when {
    artist -> pluralStringResource(R.plurals.march_shows, count, count)
    kind != "etree" -> by.ifBlank { day(date) }
    else -> listOf(if (named) by else ArchiveRead.place(this), day(date)).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
internal fun ArchiveListContent(list: ArchiveList, words: String?, band: ArchiveShow?, newest: Boolean, actions: ArchiveActions) {
    var typed by rememberSaveable(words) { mutableStateOf(words.orEmpty()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp, start = 16.dp, end = 16.dp)) {
        item(key = "head") {
            if (band != null) Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MusicArtwork(band.cover, Modifier.size(84.dp), cornerRadius = 12.dp, artworkPx = 300)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(band.title, color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Words(pluralStringResource(R.plurals.march_shows, band.count, band.count))
                }
            }
            if (words != null) SearchBox(typed, stringResource(if (band != null) R.string.march_search_band else R.string.march_search), { typed = it }) { if (band != null) actions.inside(typed) else if (typed.isNotBlank()) actions.search(typed) }
            if (band != null) Strip {
                Choice(stringResource(R.string.march_most_played), !newest) { actions.newest(false) }
                Choice(stringResource(R.string.march_newest), newest) { actions.newest(true) }
            }
        }
        itemsIndexed(list.shows, key = { _, show -> show.id }) { index, show ->
            if (index == list.shows.lastIndex - 5 || index == list.shows.lastIndex) LaunchedEffect(list.shows.size) { actions.more() }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { actions.open(show) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MusicArtwork(show.cover, Modifier.size(54.dp), cornerRadius = 8.dp, iconSize = 20.dp, artworkPx = 200)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(if (show.artist) show.title else ArchiveRead.place(show), color = MusicPalette.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Words(show.about(named = true))
                }
            }
        }
        item(key = "end") {
            when {
                list.failed -> Failed(actions.retry)
                list.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = MusicPalette.accent) }
                list.shows.isEmpty() -> Words(stringResource(if (words == null) R.string.march_no_favorites else R.string.march_nothing), Modifier.padding(vertical = 16.dp))
            }
        }
    }
}

@Composable
internal fun ArchiveShowContent(show: ArchiveShow, album: Result<ArchiveAlbum>?, songs: List<Song>, playingId: String?, playing: Boolean, liked: Boolean, actions: ArchiveActions, saved: Set<String> = emptySet()) {
    val tracks = album?.getOrNull()?.tracks.orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp, start = 12.dp, end = 12.dp)) {
        item(key = "head") {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MusicArtwork(show.cover, Modifier.size(104.dp), cornerRadius = 12.dp, artworkPx = 400)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(ArchiveRead.place(show), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Words(listOf(show.by, day(show.date)).filter { it.isNotBlank() }.joinToString(" · "))
                    val forms = tracks.flatMap { it.files }.map { it.format }.distinct().sorted()
                    if (forms.isNotEmpty()) Words(forms.joinToString(" · ") { it.label })
                }
            }
            if (songs.isNotEmpty()) Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({ actions.play(songs, 0) }) { Icon(Icons.Default.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.music_dl_play_all)) }
                IconButton({ actions.play(songs.shuffled(), 0) }) { Icon(Icons.Default.Shuffle, stringResource(R.string.music_dl_shuffle), tint = MusicPalette.text) }
                val missing = songs.filter { it.videoId !in saved }
                if (album?.getOrNull()?.downloads == true) IconButton({ actions.download(show, songs) }, enabled = missing.isNotEmpty()) {
                    Icon(if (missing.isEmpty()) Icons.Default.DownloadDone else Icons.Default.Download, stringResource(R.string.music_lib_download_all), tint = if (missing.isEmpty()) MusicPalette.accent else MusicPalette.text)
                }
                IconButton({ actions.favorite(show, !liked) }) {
                    Icon(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, stringResource(if (liked) R.string.march_unfavorite else R.string.march_favorite), tint = if (liked) MusicPalette.accent else MusicPalette.text)
                }
            }
        }
        if (album?.getOrNull()?.downloads == false) item(key = "rules") { Words(stringResource(R.string.march_listen_only), Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) }
        itemsIndexed(songs, key = { _, song -> song.videoId }) { index, song ->
            MusicTrackRow(song, index, isCurrent = song.videoId == playingId, isPlaying = playing && song.videoId == playingId, onClick = { actions.play(songs, index) }, showArtwork = false, compact = true, last = index == songs.lastIndex)
        }
        if (songs.isEmpty()) item(key = "end") {
            when {
                album == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = MusicPalette.accent) }
                album.isFailure -> Failed(actions.retry)
                else -> Words(stringResource(R.string.march_no_songs), Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun Failed(retry: () -> Unit) = Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Words(stringResource(R.string.march_offline), Modifier.weight(1f))
    Choice(stringResource(R.string.music_dl_try_again), action = retry)
}

@Composable
internal fun Words(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = MusicPalette.textSecondary, fontSize = 13.5.sp, lineHeight = 18.sp)

@Composable
private fun ArchiveSignInSheet(account: ArchiveAccount, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<ArchiveSignIn?>(null) }
    ArchiveSignInContent(account, busy, problem, signOut = { InternetArchive.signOut(); close() }, join = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://archive.org/account/signup")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }) { email, password ->
        scope.launch {
            busy = true; problem = null
            val result = tried { InternetArchive.signIn(email, password) } ?: ArchiveSignIn.OFFLINE
            busy = false
            if (result == ArchiveSignIn.OK) close() else problem = result
        }
    }
}

@Composable
internal fun ArchiveSignInContent(account: ArchiveAccount, busy: Boolean, problem: ArchiveSignIn?, signOut: () -> Unit, join: () -> Unit, signIn: (String, String) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    // Not kept when the screen turns: a password is never written down.
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Internet Archive", color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (account.signedIn) {
            Words(stringResource(R.string.march_signed_in, account.name))
            Button(signOut) { Text(stringResource(R.string.mimp_sign_out)) }
        } else {
            Words(stringResource(R.string.march_sign_in_how))
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.march_email)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.march_password)) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
            if (problem != null) Text(stringResource(when (problem) {
                ArchiveSignIn.NO_ACCOUNT -> R.string.march_no_account
                ArchiveSignIn.WRONG_PASSWORD -> R.string.march_wrong_password
                ArchiveSignIn.OFFLINE -> R.string.march_offline
                else -> R.string.march_refused
            }), color = MusicPalette.error, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({ signIn(email, password) }, enabled = !busy && email.isNotBlank() && password.isNotEmpty()) { Text(stringResource(R.string.march_sign_in)) }
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = MusicPalette.accent) else TextButton(join) { Text(stringResource(R.string.march_join)) }
            }
        }
    }
}

/** The account among Music's settings. */
@Composable
internal fun ArchiveAccountSetting() {
    val app = LocalContext.current.applicationContext
    val archive = InternetArchive
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { archive.init(app) } } }
    val account by archive.account.collectAsState()
    var signing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Words(if (account.signedIn) stringResource(R.string.march_signed_in, account.name) else stringResource(R.string.march_account_how))
        Choice(stringResource(if (account.signedIn) R.string.mimp_sign_out else R.string.march_sign_in)) { if (account.signedIn) archive.signOut() else signing = true }
    }
    if (signing) LocalSheet({ signing = false }) { ArchiveSignInSheet(account, { signing = false }) }
}

/** The way in from Explore. */
@Composable
internal fun FreeEntry(name: String, about: String, cover: String?, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = open).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MusicArtwork(cover, Modifier.size(54.dp), cornerRadius = 10.dp, iconSize = 22.dp, artworkPx = 200)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, color = MusicPalette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Words(about)
        }
    }
}

/** What else the song playing can be played as. */
internal data class SongVersions(
    val youtube: Song? = null, val quality: MusicAudioQuality = MusicAudioQuality.HIGH, val recordings: List<ArchiveVersion> = emptyList(),
    /** The copy on one's own server, and whether it is what plays. */
    val own: OwnCopy? = null, val ownNow: Boolean = false, val jamendo: Song? = null,
    val current: String = "", val format: ArchiveFormat? = null, val loading: Boolean = true, val failed: Boolean = false,
)

@Composable
internal fun SongVersionsSheet(state: MusicPlayerStore.State, onSound: () -> Unit, onDismiss: () -> Unit) {
    val song = state.song ?: return
    val app = LocalContext.current.applicationContext
    val quality by MusicSettings.audioQuality.collectAsState()
    val fromArchive = song.fromArchive()
    val fromServer = song.videoId.startsWith("navidrome:")
    val title = remember(song.videoId) { if (fromArchive) song.title else titleWithoutArtist(song.title, tidyArtist(song.artist)) }
    val artist = remember(song.videoId) { tidyArtist(song.artist).let { MusicFilters.splitArtistNames(it).firstOrNull() ?: it } }
    var tries by remember { mutableIntStateOf(0) }
    val found by produceState(SongVersions(), title, artist, tries) {
        value = SongVersions()
        withContext(Dispatchers.IO) { runCatching { InternetArchive.init(app) } }
        launch {
            val other = if (!fromArchive && !fromServer && !song.fromJamendo()) song.takeIf { it.localUri == null } else tried {
                withContext(Dispatchers.IO) { YtMusicRepository.search("$title $artist", SearchFilter.SONGS) }.getOrNull().orEmpty().firstNotNullOfOrNull { row ->
                    (row as? SearchResult.Track)?.song?.takeIf { ArchiveRead.plain(it.title) == ArchiveRead.plain(title) && sameArtist(it.artist, artist) }
                }
            }
            value = value.copy(youtube = other)
        }
        launch {
            val own = tried {
                if (fromServer) withContext(Dispatchers.IO) { MusicNavidrome.search(OwnCopies.searchWords(song)) }.getOrNull()?.firstOrNull { it.song.videoId == song.videoId } ?: OwnCopy(song, "", 0)
                else if (song.isFree()) null else OwnSongs.find(song)
            }
            if (own != null) value = value.copy(own = own)
        }
        launch {
            val same = if (song.fromJamendo()) song else if (fromArchive) null else tried { JamendoMusic.same(song) }
            if (same != null) value = value.copy(jamendo = same)
        }
        // The concert playing comes first, whatever else there is.
        val own = if (fromArchive) tried { InternetArchive.album(ArchiveRead.showOf(song.videoId)).let { album ->
            album.tracks.firstOrNull { "$ARCHIVE_ID${album.show.id}/${it.key}" == song.videoId }?.let { ArchiveVersion(album.show, it) }
        } } else null
        if (own != null) value = value.copy(recordings = listOf(own))
        val others = tried { InternetArchive.versions(title, artist) }
        value = value.copy(recordings = listOfNotNull(own) + others.orEmpty().filter { it.show.id != own?.show?.id }, loading = false, failed = others == null)
    }
    LocalSheet(onDismiss) {
        SongVersionsContent(song, found.copy(quality = quality, current = song.videoId, ownNow = fromServer || state.playbackSource == "Navidrome", format = archiveFormat(state)), onSound, { tries++ },
            youtube = { level ->
                MusicPlayer.setAudioQuality(level)
                val wanted = found.youtube
                if (wanted != null && wanted.videoId == song.videoId) { if (state.playbackSource == "Navidrome") MusicPlayer.pickOwn(false) }
                else if (wanted != null) {
                    OwnSongs.pick(wanted, false)
                    MusicPlayer.switchVersion(wanted, if (fromServer || song.fromJamendo()) MusicPlayer.state.value.positionMs else 0L)
                }
            },
            own = { if (!fromServer && state.playbackSource != "Navidrome") MusicPlayer.pickOwn(true) },
            jamendo = { format ->
                found.jamendo?.let {
                    JamendoMusic.pick(it, format)
                    MusicPlayer.switchVersion(it, MusicPlayer.state.value.positionMs)
                }
            },
            archive = { version, file ->
                val next = ArchiveRead.song(version.show, version.track, file)
                InternetArchive.pick(next, file.format)
                // Another form of the same recording goes on where this one was.
                MusicPlayer.switchVersion(next, if (next.videoId == song.videoId) MusicPlayer.state.value.positionMs else 0L)
            })
    }
}

private fun sameArtist(a: String, b: String) = ArchiveRead.plain(tidyArtist(a)).removePrefix("the ").let { x -> ArchiveRead.plain(b).removePrefix("the ").let { y -> x == y || x.startsWith("$y ") } }

/** What is heard now, from the sound itself. */
internal fun archiveFormat(state: MusicPlayerStore.State): ArchiveFormat? {
    val codec = state.audioCodec?.lowercase() ?: return null
    return when {
        "flac" in codec -> ArchiveFormat.FLAC
        "mpeg" in codec || "mp3" in codec -> ArchiveFormat.MP3
        "vorbis" in codec -> ArchiveFormat.OGG
        else -> null
    }
}

@Composable
internal fun SongVersionsContent(
    song: Song, versions: SongVersions, sound: () -> Unit, retry: () -> Unit, youtube: (MusicAudioQuality) -> Unit,
    own: () -> Unit = {}, jamendo: (ArchiveFormat) -> Unit = {}, archive: (ArchiveVersion, ArchiveFile) -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.march_versions), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Words("${song.title} · ${tidyArtist(song.artist)}", Modifier.padding(bottom = 10.dp))
        if (versions.own != null) Version("Navidrome", stringResource(R.string.march_own_how), versions.ownNow) {
            Choice(versions.own.label.ifBlank { stringResource(R.string.march_own_file) }, versions.ownNow, own)
        }
        val youtubeNow = !versions.ownNow && versions.youtube?.videoId == versions.current
        if (versions.youtube != null) Version("YouTube", stringResource(R.string.march_youtube_how), youtubeNow) {
            MusicAudioQuality.entries.reversed().forEach { level ->
                Choice(stringResource(level.labelRes), youtubeNow && level == versions.quality) { youtube(level) }
            }
        }
        if (versions.jamendo != null) Version("Jamendo", stringResource(R.string.mjam_how), versions.jamendo.videoId == versions.current) {
            jamendoFormats.forEach { Choice(it.label, versions.jamendo.videoId == versions.current && it == versions.format) { jamendo(it) } }
        }
        if (versions.recordings.isNotEmpty()) Text("Internet Archive", Modifier.padding(top = 14.dp), color = MusicPalette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        versions.recordings.forEach { version ->
            val now = "$ARCHIVE_ID${version.show.id}/${version.track.key}" == versions.current
            Version(ArchiveRead.place(version.show), listOf(day(version.show.date), ArchiveRead.song(version.show, version.track, version.track.files.first()).durationText.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), now) {
                version.track.files.forEach { file ->
                    val chosen = now && (file.format == versions.format || file.format == ArchiveFormat.FLAC24 && versions.format == ArchiveFormat.FLAC && version.track.files.none { it.format == ArchiveFormat.FLAC })
                    Choice(listOfNotNull(file.format.label, file.kbps.takeIf { it > 0 }?.let { "$it kbps" }).joinToString(" · "), chosen) { archive(version, file) }
                }
            }
        }
        when {
            versions.loading -> Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = MusicPalette.accent, strokeWidth = 2.dp); Words(stringResource(R.string.march_looking))
            }
            versions.failed -> Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Words(stringResource(R.string.march_offline), Modifier.weight(1f)); Choice(stringResource(R.string.music_dl_try_again), action = retry)
            }
            versions.recordings.isEmpty() -> Words(stringResource(R.string.march_none), Modifier.padding(vertical = 14.dp))
        }
        TextButton(sound, Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.march_sound_details)) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Version(title: String, sub: String, current: Boolean, forms: @Composable RowScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f, fill = false), color = MusicPalette.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (current) Icon(Icons.Default.Check, stringResource(R.string.march_playing), Modifier.padding(start = 6.dp).size(18.dp), tint = MusicPalette.accent)
    }
    if (sub.isNotBlank()) Words(sub, Modifier.padding(bottom = 4.dp))
    Strip(forms)
}
