package com.nuvio.app.features.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.settings.text
import com.nuvio.app.features.torrentsearch.TorboxAddResult
import com.nuvio.app.features.torrentsearch.TorboxReady
import com.nuvio.app.features.torrentsearch.TorrentHit
import com.nuvio.app.features.torrentsearch.TorrentSearchClient
import com.nuvio.app.features.torrentsearch.TorrentSearchException
import com.nuvio.app.features.torrentsearch.TorrentSearchProblem
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchSource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.magnet_copied
import nuvio.composeapp.generated.resources.magnet_copy
import nuvio.composeapp.generated.resources.torrent_result_connect_torbox
import nuvio.composeapp.generated.resources.torrent_result_failed
import nuvio.composeapp.generated.resources.torrent_result_no_magnet
import nuvio.composeapp.generated.resources.torrent_result_seeders
import nuvio.composeapp.generated.resources.torrent_result_torbox
import nuvio.composeapp.generated.resources.torrent_result_torbox_added
import nuvio.composeapp.generated.resources.torrent_result_torbox_refused
import nuvio.composeapp.generated.resources.ticket_seeds
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Typing pauses this long before sites are asked: each search reaches all of them. */
private const val TYPING_PAUSE_MS = 1_000L
private const val SHORTEST_QUERY = 3

/** What each torrent search answered so far. */
internal data class TorrentResults(
    val sources: List<TorrentSearchSource> = emptyList(),
    val hits: Map<String, List<TorrentHit>> = emptyMap(),
    val problems: Map<String, TorrentSearchProblem> = emptyMap(),
    val waiting: Set<String> = emptySet(),
) {
    /** Most seeders first; a torrent that several sites have is there once. */
    fun shown(sourceIds: Collection<String>): List<TorrentHit> =
        sourceIds.flatMap { hits[it].orEmpty() }.sortedByDescending { it.seeders ?: -1 }.distinctBy { it.key }
}

@Composable
internal fun rememberTorrentResults(query: String): TorrentResults {
    LaunchedEffect(Unit) { TorrentSearchRepository.ensureLoaded() }
    val sources by TorrentSearchRepository.sources.collectAsStateWithLifecycle()
    val results by produceState(TorrentResults(), query, sources) {
        val asks = query.length >= SHORTEST_QUERY
        value = TorrentResults(sources, waiting = if (asks) sources.map { it.id }.toSet() else emptySet())
        if (!asks || sources.isEmpty()) return@produceState
        delay(TYPING_PAUSE_MS)
        coroutineScope {
            sources.forEach { source ->
                launch {
                    try {
                        val found = TorrentSearchClient.search(source, query)
                        value = value.copy(hits = value.hits + (source.id to found), waiting = value.waiting - source.id)
                    } catch (error: TorrentSearchException) {
                        value = value.copy(problems = value.problems + (source.id to error.problem), waiting = value.waiting - source.id)
                    }
                }
            }
        }
    }
    return results
}

@Composable
internal fun TorrentHitRow(hit: TorrentHit) {
    var open by remember { mutableStateOf(false) }
    val details = listOfNotNull(
        hit.sizeBytes?.let(::formatBytes),
        hit.seeders?.let { stringResource(Res.string.torrent_result_seeders, it) },
        hit.site.ifEmpty { null },
    ).joinToString(" · ")
    val size = hit.sizeBytes?.let(::formatBytes)
    val seeders = hit.seeders
    FoundRow(
        icon = hit.kind.icon,
        title = hit.title,
        about = details,
        ticketAbout = listOfNotNull(size, hit.site.ifEmpty { null }).joinToString(" · "),
        number = seeders?.toString() ?: "–",
        unit = stringResource(Res.string.ticket_seeds),
        onClick = { open = true },
    )
    if (open) TorrentHitDialog(hit, details) { open = false }
}

@Composable
private fun TorrentHitDialog(hit: TorrentHit, details: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { DebridSettingsRepository.ensureLoaded() }
    val torboxKey = DebridSettingsRepository.uiState.collectAsStateWithLifecycle().value.torboxApiKey
    var working by remember { mutableStateOf(false) }

    /** Runs [action], says what came of it, and closes when it worked. */
    fun run(action: suspend () -> Pair<String, Boolean>) {
        working = true
        scope.launch {
            val (message, done) = try {
                action()
            } catch (error: TorrentSearchException) {
                getString(Res.string.torrent_result_failed, getString(error.problem.text)) to false
            }
            NuvioToastController.show(message)
            working = false
            if (done) onDismiss()
        }
    }

    DialogSurface(
        onDismissRequest = onDismiss,
        title = hit.title,
        message = if (torboxKey.isBlank()) details + "\n\n" + stringResource(Res.string.torrent_result_connect_torbox) else details,
    ) {
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), onClick = onDismiss)
            DialogButton(
                text = stringResource(Res.string.magnet_copy),
                enabled = !working,
                onClick = {
                    run {
                        val magnet = TorrentSearchClient.torrentOf(hit).magnet
                        if (magnet == null) getString(Res.string.torrent_result_no_magnet) to false
                        else {
                            clipboard.setText(AnnotatedString(magnet))
                            getString(Res.string.magnet_copied) to true
                        }
                    }
                },
            )
            if (torboxKey.isNotBlank()) DialogButton(
                text = stringResource(Res.string.torrent_result_torbox),
                style = DialogButtonStyle.Primary,
                enabled = !working,
                loading = working,
                onClick = {
                    run {
                        when (val result = TorrentSearchClient.addToTorbox(torboxKey, TorrentSearchClient.torrentOf(hit))) {
                            is TorboxAddResult.Added -> {
                                TorboxReady.add(result, hit.title)
                                CloudLibraryRepository.refresh()
                                getString(Res.string.torrent_result_torbox_added) to true
                            }
                            is TorboxAddResult.Refused ->
                                getString(Res.string.torrent_result_torbox_refused, result.reason ?: "—") to false
                        }
                    }
                },
            )
        }
    }
}
