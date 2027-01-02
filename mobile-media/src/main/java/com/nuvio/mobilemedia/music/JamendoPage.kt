/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.Choice
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.SearchBox
import com.nuvio.mobilemedia.Strip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class JamendoList(val songs: List<Song> = emptyList(), val loading: Boolean = true, val failed: Boolean = false, val more: Boolean = false)

@Composable
internal fun JamendoPage(onPlay: (List<Song>, Int) -> Unit) {
    val jamendo = JamendoMusic
    val key by jamendo.key.collectAsState()
    if (key.isBlank()) { Column(Modifier.padding(horizontal = 16.dp)) { JamendoKey() }; return }
    val words by jamendo.words.collectAsState()
    var genre by rememberSaveable { mutableStateOf("") }
    var list by remember(words, genre) { mutableStateOf(JamendoList()) }
    var wanted by remember(words, genre) { mutableIntStateOf(1) }
    var tries by remember { mutableIntStateOf(0) }
    val player = MusicPlayer.state.collectAsState()
    val playingId by remember(player) { derivedStateOf { player.value.song?.videoId } }
    val playing by remember(player) { derivedStateOf { player.value.isPlaying } }
    LaunchedEffect(words, genre, wanted, tries) {
        list = list.copy(loading = true, failed = false)
        val offset = (wanted - 1) * Jamendo.PAGE
        list = try {
            val found = if (words.isNotBlank()) jamendo.find(words, Jamendo.PAGE, offset) else jamendo.popular(genre, offset)
            val known = list.songs.mapTo(HashSet()) { it.videoId }
            JamendoList(list.songs + found.filter { known.add(it.videoId) }, loading = false, more = found.size >= Jamendo.PAGE)
        } catch (error: CancellationException) { throw error } catch (error: Exception) { list.copy(loading = false, failed = true) }
    }
    JamendoContent(list, words, genre, playingId, playing, jamendo::search, { genre = it }, { if (!list.loading && !list.failed && list.more) wanted++ }, { tries++ }) { onPlay(list.songs, it) }
}

@Composable
internal fun JamendoContent(
    list: JamendoList, words: String, genre: String, playingId: String?, playing: Boolean,
    search: (String) -> Unit, pickGenre: (String) -> Unit, more: () -> Unit, retry: () -> Unit, play: (Int) -> Unit,
) {
    var typed by rememberSaveable(words) { mutableStateOf(words) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item(key = "head") {
            Words(stringResource(R.string.mjam_about), Modifier.padding(bottom = 4.dp))
            SearchBox(typed, stringResource(R.string.mjam_search), { typed = it; if (it.isBlank() && words.isNotBlank()) search("") }) { search(typed) }
            if (words.isBlank()) Strip {
                Choice(stringResource(R.string.mjam_all), genre.isEmpty()) { pickGenre("") }
                Jamendo.GENRES.zip(genreNames).forEach { (id, name) -> Choice(stringResource(name), genre == id) { pickGenre(id) } }
            }
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(list.songs, key = { _, song -> song.videoId }) { index, song ->
            if (index == list.songs.lastIndex) LaunchedEffect(list.songs.size) { more() }
            MusicTrackRow(song, index, isCurrent = song.videoId == playingId, isPlaying = playing && song.videoId == playingId, onClick = { play(index) }, compact = true, last = index == list.songs.lastIndex)
        }
        item(key = "end") {
            when {
                list.failed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Words(stringResource(R.string.mjam_offline), Modifier.weight(1f)); Choice(stringResource(R.string.music_dl_try_again), action = retry)
                }
                list.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = MusicPalette.accent) }
                list.songs.isEmpty() -> Words(stringResource(R.string.mjam_nothing), Modifier.padding(vertical = 16.dp))
            }
        }
    }
}

private val genreNames = listOf(R.string.mjam_rock, R.string.mjam_metal, R.string.mjam_pop, R.string.mjam_hiphop, R.string.mjam_electronic, R.string.mjam_songwriter,
    R.string.mjam_jazz, R.string.mjam_classical, R.string.mjam_lounge, R.string.mjam_relaxation, R.string.mjam_soundtrack, R.string.mjam_world)

/** Where the Client ID goes in, on the page the first time and in the settings of Music. */
@Composable
internal fun JamendoKey() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val jamendo = JamendoMusic
    val key by jamendo.key.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    JamendoKeyContent(key.isNotBlank(), busy, problem, get = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://devportal.jamendo.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }, remove = { library.integrations.storeJamendo("") }) { entered ->
        scope.launch {
            busy = true; problem = null
            problem = try { if (jamendo.take(entered)) null else R.string.mjam_wrong_key }
                catch (error: CancellationException) { throw error } catch (error: Exception) { R.string.mjam_offline }
            busy = false
        }
    }
}

@Composable
internal fun JamendoKeyContent(saved: Boolean, busy: Boolean, problem: Int?, get: () -> Unit, remove: () -> Unit, save: (String) -> Unit) {
    var entered by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (saved) {
            Words(stringResource(R.string.mjam_connected))
            Choice(stringResource(R.string.mopt_disconnect), action = remove)
        } else {
            Words(stringResource(R.string.mjam_key_how))
            OutlinedTextField(entered, { entered = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.mopt_client_id)) }, singleLine = true)
            if (problem != null) Text(stringResource(problem), color = MusicPalette.error, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({ save(entered) }, enabled = !busy && entered.isNotBlank()) { Text(stringResource(R.string.mjam_connect)) }
                TextButton(get) { Text(stringResource(R.string.mjam_get_key)) }
            }
        }
    }
}
