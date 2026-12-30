/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.mobilemedia.Choice
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.Strip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the import page's buttons do, so it can be drawn without an account. */
internal class ImportActions(
    val files: () -> Unit = {}, val text: (String) -> Unit = {}, val signIn: (String) -> Unit = {}, val signOut: () -> Unit = {}, val load: () -> Unit = {},
    val import: (List<SpotifyList>) -> Unit = {}, val copy: (String) -> Unit = {}, val go: () -> Unit = {}, val open: ((String) -> Unit)? = {},
    val forget: (String) -> Unit = {}, val pick: (String, ImportTrack, StoredSong?) -> Unit = { _, _, _ -> },
)

@Composable
internal fun MusicImportPage(onOpen: ((String) -> Unit)?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val spotify = library.spotify
    val account by spotify.state.collectAsState()
    val status by MusicImport.state.collectAsState()
    var note by remember { mutableStateOf<String?>(null) }
    val nothing = stringResource(R.string.mimp_nothing)
    val broken = stringResource(R.string.mimp_broken)
    val noBrowser = stringResource(R.string.mimp_no_browser)
    val added = stringResource(R.string.mimp_added)
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { MusicImport.init(context); runCatching { spotify.init(context) } }
        MusicImport.resume()
        if (spotify.state.value.signedIn && spotify.state.value.lists == null) spotify.loadLists()
    }
    fun take(lists: List<ImportList>) {
        note = if (lists.isEmpty()) nothing else added.format(lists.size, lists.sumOf { it.tracks.size })
        MusicImport.add(lists)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { links ->
        if (links.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val lists = withContext(Dispatchers.IO) {
                runCatching {
                    links.flatMap { link ->
                        val name = context.contentResolver.query(link, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                        context.contentResolver.openInputStream(link)?.use { MusicImportFiles.read(name ?: "Spotify", it) }.orEmpty()
                    }
                }.getOrNull()
            }
            if (lists == null) note = broken else take(lists)
        }
    }
    MusicImportContent(account, status, note, ImportActions(
        files = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { note = broken } },
        text = { take(MusicImportFiles.readText(MusicImportFiles.PASTED, it)) },
        signIn = { if (!spotify.signIn(context, it)) note = noBrowser },
        signOut = spotify::signOut, load = spotify::loadLists, import = spotify::import,
        copy = { clipboard.setText(AnnotatedString(it)) },
        go = MusicImport::resume, open = onOpen, forget = MusicImport::forget, pick = MusicImport::pick,
    ))
}

@Composable
internal fun MusicImportContent(account: SpotifyState, status: ImportStatus, note: String?, actions: ImportActions) {
    var openJob by rememberSaveable { mutableStateOf<String?>(null) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var clientId by rememberSaveable(account.clientId) { mutableStateOf(account.clientId) }
    val chosen = remember { mutableStateListOf<String>() }
    val liked = SpotifyList(SpotifyAccountStore.LIKED_ID, stringResource(R.string.mimp_liked), null)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Head(stringResource(R.string.mimp_spotify)); Words(stringResource(R.string.mimp_about)) }
        if (note != null) item(key = "note") { Text(note, color = MusicPalette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        if (status.jobs.isNotEmpty()) {
            item(key = "jobs") {
                Head(stringResource(R.string.mimp_jobs))
                if (status.paused) Card {
                    Words(stringResource(R.string.mimp_paused))
                    Spacer(Modifier.height(8.dp))
                    Choice(stringResource(R.string.mimp_continue), action = actions.go)
                }
            }
            items(status.jobs, key = { "job:" + it.id }) { job ->
                JobCard(job, status.running, openJob == job.id, { openJob = if (openJob == job.id) null else job.id }, actions)
            }
        }
        item(key = "files") {
            Head(stringResource(R.string.mimp_files))
            Card {
                Words(stringResource(R.string.mimp_files_how))
                Spacer(Modifier.height(10.dp))
                Strip {
                    Choice(stringResource(R.string.mimp_pick_files), true, actions.files)
                    Choice(stringResource(R.string.mimp_paste), pasting) { pasting = !pasting }
                }
                if (pasting) {
                    OutlinedTextField(pasted, { pasted = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.mimp_paste_label)) }, minLines = 3, maxLines = 8)
                    Button({ actions.text(pasted); pasted = ""; pasting = false }, Modifier.padding(top = 8.dp), enabled = pasted.isNotBlank()) { Text(stringResource(R.string.mimp_import)) }
                }
            }
        }
        item(key = "account") {
            Head(stringResource(R.string.mimp_account))
            Card {
                when (account.problem) {
                    SpotifyProblem.SIGN_IN -> Problem(R.string.mimp_problem_sign_in)
                    SpotifyProblem.REFUSED -> Problem(R.string.mimp_problem_refused)
                    SpotifyProblem.OFFLINE -> Problem(R.string.mimp_problem_offline)
                    null -> Unit
                }
                if (account.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                if (!account.signedIn) {
                    Words(stringResource(R.string.mimp_account_how))
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(10.dp)).background(MusicPalette.surface).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(SpotifyAccountStore.REDIRECT, Modifier.weight(1f), color = MusicPalette.text, fontSize = 14.sp)
                        androidx.compose.material3.TextButton({ actions.copy(SpotifyAccountStore.REDIRECT) }) { Text(stringResource(R.string.mimp_copy)) }
                    }
                    OutlinedTextField(clientId, { clientId = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.mopt_client_id)) }, singleLine = true)
                    Button({ actions.signIn(clientId) }, Modifier.padding(top = 8.dp), enabled = clientId.isNotBlank() && !account.busy) { Text(stringResource(R.string.mimp_sign_in)) }
                } else {
                    Words(stringResource(R.string.mimp_choose))
                    Spacer(Modifier.height(8.dp))
                    Strip {
                        Choice(stringResource(R.string.mimp_reload), action = actions.load)
                        Choice(stringResource(R.string.mimp_sign_out), action = actions.signOut)
                    }
                }
            }
        }
        if (account.signedIn && account.lists != null) {
            val all = listOf(liked) + account.lists
            items(all, key = { "list:" + it.id }) { list ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { if (!chosen.remove(list.id)) chosen += list.id }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    MusicArtwork(list.cover, Modifier.size(44.dp), cornerRadius = 8.dp, iconSize = 18.dp, artworkPx = 160)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(list.name, color = MusicPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        list.songs?.let { Text(pluralStringResource(R.plurals.music_share_track_count, it, it), color = MusicPalette.textSecondary, fontSize = 13.sp) }
                    }
                    Checkbox(list.id in chosen, { if (!chosen.remove(list.id)) chosen += list.id })
                }
            }
            item(key = "go") {
                Button({ actions.import(all.filter { it.id in chosen }); chosen.clear() }, enabled = chosen.isNotEmpty() && !account.busy) { Text(stringResource(R.string.mimp_import_count, chosen.size)) }
            }
        }
    }
}

@Composable
private fun JobCard(job: ImportJob, running: Boolean, open: Boolean, toggle: () -> Unit, actions: ImportActions) {
    var picking by remember { mutableStateOf<ImportSong?>(null) }
    val found = job.count(ImportState.FOUND)
    val waiting = job.count(ImportState.WAITING)
    val toCheck = job.songs.filter { it.state == ImportState.UNSURE || it.state == ImportState.MISSING }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(job.name, color = MusicPalette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(if (waiting > 0) R.string.mimp_job_running else R.string.mimp_job_done, found, job.songs.size), color = MusicPalette.textSecondary, fontSize = 13.sp)
            }
            IconButton({ actions.forget(job.id) }) { Icon(Icons.Default.Close, stringResource(R.string.mimp_forget), tint = MusicPalette.textSecondary) }
        }
        if (waiting > 0 && job.songs.isNotEmpty()) LinearProgressIndicator({ (job.songs.size - waiting).toFloat() / job.songs.size }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Strip {
            if (found > 0 && actions.open != null) Choice(stringResource(R.string.mimp_open)) { actions.open.invoke(job.id) }
            if (toCheck.isNotEmpty()) Choice(stringResource(R.string.mimp_check, toCheck.size), open, toggle)
        }
        if (open) toCheck.forEach { song ->
            Row(Modifier.fillMaxWidth().clickable { picking = song }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.track.title, color = MusicPalette.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.track.artist + " · " + stringResource(if (song.state == ImportState.UNSURE) R.string.mimp_unsure else R.string.mimp_missing),
                        color = MusicPalette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ChevronRight, null, tint = MusicPalette.textSecondary)
            }
        }
    }
    picking?.let { song ->
        LocalSheet({ picking = null }) {
            SheetHeader(null, song.track.title, song.track.artist)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(song.choices, key = { it.videoId }) { choice ->
                    Row(Modifier.fillMaxWidth().clickable { actions.pick(job.id, song.track, choice); picking = null }.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MusicArtwork(choice.thumbnailUrl, Modifier.size(48.dp), cornerRadius = 8.dp, iconSize = 18.dp, artworkPx = 160)
                        Column(Modifier.weight(1f)) {
                            Text(choice.title, color = MusicPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(choice.artist, choice.durationText.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), color = MusicPalette.textSecondary, fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            SheetRow(Icons.Default.Close, stringResource(R.string.mimp_leave_out)) { actions.pick(job.id, song.track, null); picking = null }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(top = 12.dp, bottom = 8.dp), color = MusicPalette.text, fontFamily = MusicDisplay, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Words(text: String) = Text(text, color = MusicPalette.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)

@Composable
private fun Problem(text: Int) = Text(stringResource(text), Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error, fontSize = 14.sp, lineHeight = 19.sp)

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MusicPalette.surfaceRaised.copy(alpha = 0.6f)).padding(14.dp), content = content)
