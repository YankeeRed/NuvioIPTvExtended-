package com.nuvio.app.features.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.downloads.DownloadRow
import com.nuvio.app.features.downloads.FileIcon
import com.nuvio.app.features.downloads.SeasonPackResults
import com.nuvio.app.features.downloads.SeasonPackSearch
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.settings.text
import com.nuvio.app.features.streams.releaseResolution
import com.nuvio.app.features.torrentsearch.TorboxAddResult
import com.nuvio.app.features.torrentsearch.TorboxReady
import com.nuvio.app.features.torrentsearch.TorboxSeason
import com.nuvio.app.features.torrentsearch.TorrentHit
import com.nuvio.app.features.torrentsearch.TorrentSearchClient
import com.nuvio.app.features.torrentsearch.TorrentSearchException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.season_pack_connect
import nuvio.composeapp.generated.resources.season_pack_confirm
import nuvio.composeapp.generated.resources.season_pack_download
import nuvio.composeapp.generated.resources.season_pack_no_sites
import nuvio.composeapp.generated.resources.season_pack_none
import nuvio.composeapp.generated.resources.season_pack_on_its_way
import nuvio.composeapp.generated.resources.season_pack_pick
import nuvio.composeapp.generated.resources.season_pack_ready
import nuvio.composeapp.generated.resources.season_pack_searching
import nuvio.composeapp.generated.resources.season_pack_title
import nuvio.composeapp.generated.resources.torrent_result_failed
import nuvio.composeapp.generated.resources.torrent_result_seeders
import nuvio.composeapp.generated.resources.torrent_result_torbox
import nuvio.composeapp.generated.resources.torrent_result_torbox_added
import nuvio.composeapp.generated.resources.torrent_result_torbox_refused
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Finds a whole season as one torrent and hands it to TorBox. [episode] is one that is out. */
@Composable
internal fun SeasonPackDialog(meta: MetaDetails, season: Int, episode: MetaVideo, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { DebridSettingsRepository.ensureLoaded() }
    val torboxKey = DebridSettingsRepository.uiState.collectAsStateWithLifecycle().value.torboxApiKey
    val title = stringResource(Res.string.season_pack_title, season)
    if (torboxKey.isBlank()) {
        DialogSurface(onDismissRequest = onDismiss, title = title, message = stringResource(Res.string.season_pack_connect)) {
            DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss) }
        }
        return
    }
    val flow = remember(meta.id, season) { MutableStateFlow(SeasonPackResults(waiting = 1)) }
    LaunchedEffect(meta.id, season, torboxKey) { SeasonPackSearch.search(meta.type, meta.id, meta.name, season, episode, torboxKey, flow) }
    val results by flow.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<TorrentHit?>(null) }

    picked?.let { hit ->
        ConfirmPack(meta, season, hit, hit.details(results), torboxKey, onBack = { picked = null }, onDone = onDismiss)
        return
    }
    DialogSurface(onDismissRequest = onDismiss, title = title, message = stringResource(Res.string.season_pack_pick)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (results.waiting > 0) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Hint(stringResource(Res.string.season_pack_searching))
            } else if (results.shown.isEmpty()) {
                Hint(stringResource(Res.string.season_pack_none))
            }
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(results.shown, key = { it.key }) { hit ->
                    DownloadRow(
                        artwork = { FileIcon(hit.kind.icon) },
                        title = hit.title,
                        subtitle = hit.details(results),
                        onClick = { picked = hit },
                        onLongClick = null,
                    )
                }
            }
            results.problem?.let { Hint(stringResource(it.text)) }
            if (!results.hasSites) Hint(stringResource(Res.string.season_pack_no_sites))
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss) }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun TorrentHit.details(results: SeasonPackResults): String = listOfNotNull(
    if (results.isReady(this)) stringResource(Res.string.season_pack_ready) else null,
    releaseResolution(title),
    sizeBytes?.let(::formatBytes),
    seeders?.let { stringResource(Res.string.torrent_result_seeders, it) },
    site.ifEmpty { null },
).joinToString(" · ")

@Composable
private fun ConfirmPack(
    meta: MetaDetails,
    season: Int,
    hit: TorrentHit,
    details: String,
    torboxKey: String,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }

    fun add(save: Boolean) {
        working = true
        scope.launch {
            val (message, done) = try {
                when (val result = TorrentSearchClient.addToTorbox(torboxKey, TorrentSearchClient.torrentOf(hit))) {
                    is TorboxAddResult.Added -> {
                        val show = CloudTitle(meta.id, meta.type, meta.name, meta.poster, meta.releaseInfo)
                        TorboxReady.add(result, hit.title, if (save) TorboxSeason(show, season) else null)
                        CloudLibraryRepository.refresh()
                        getString(if (save) Res.string.season_pack_on_its_way else Res.string.torrent_result_torbox_added) to true
                    }
                    is TorboxAddResult.Refused -> getString(Res.string.torrent_result_torbox_refused, result.reason ?: "—") to false
                }
            } catch (error: TorrentSearchException) {
                getString(Res.string.torrent_result_failed, getString(error.problem.text)) to false
            } finally {
                working = false
            }
            NuvioToastController.show(message)
            if (done) onDone()
        }
    }
    DialogSurface(
        onDismissRequest = { if (!working) onBack() },
        title = hit.title,
        message = details + "\n\n" + stringResource(Res.string.season_pack_confirm, season),
    ) {
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), enabled = !working, onClick = onBack)
            DialogButton(text = stringResource(Res.string.torrent_result_torbox), enabled = !working, onClick = { add(save = false) })
            DialogButton(
                text = stringResource(Res.string.season_pack_download),
                style = DialogButtonStyle.Primary,
                enabled = !working,
                loading = working,
                onClick = { add(save = true) },
            )
        }
    }
}
