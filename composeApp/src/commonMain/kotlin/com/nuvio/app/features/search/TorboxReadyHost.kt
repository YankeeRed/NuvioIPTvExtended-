package com.nuvio.app.features.search

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.sync.AppForegroundMonitor
import com.nuvio.app.core.sync.AppVisibility
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.torrentsearch.TorboxReady
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.torbox_ready_message
import org.jetbrains.compose.resources.stringResource

/** TorBox often has a torrent already, so the first look comes soon. */
private const val FIRST_CHECK_MS = 5_000L
private const val NEXT_CHECKS_MS = 30_000L

/** Asks TorBox about added torrents while the app is on screen, and shows the files of one that is ready. */
@Composable
internal fun TorboxReadyHost(
    activeProfileId: Int?,
    onCloudFilePlay: (CloudLibraryItem, CloudLibraryFile) -> Unit,
    onDownloadPlay: (DownloadItem) -> Unit,
    onDownloadsClick: () -> Unit,
) {
    LaunchedEffect(activeProfileId) { if (activeProfileId != null) TorboxReady.ensureLoaded() }
    val pending by TorboxReady.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        if (pending.isEmpty()) return@LaunchedEffect
        AppForegroundMonitor.events().collectLatest { visibility ->
            if (visibility != AppVisibility.Foreground) return@collectLatest
            delay(FIRST_CHECK_MS)
            while (true) {
                TorboxReady.check()
                delay(NEXT_CHECKS_MS)
            }
        }
    }

    val item = TorboxReady.opened.collectAsStateWithLifecycle().value ?: return
    val downloads by DownloadsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { DownloadsRepository.ensureLoaded() }
    val files = remember(item) { EverythingSearch.filesOf(item) }
    val saved = remember(downloads) { downloads.items.filter { it.isFile }.associateBy { it.parentMetaId } }
    DialogSurface(
        onDismissRequest = TorboxReady::close,
        title = item.name,
        message = stringResource(Res.string.torbox_ready_message),
    ) {
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(files, key = { it.key }) { hit ->
                CloudFileRow(
                    hit = hit,
                    download = saved[hit.key],
                    onCloudFilePlay = { cloudItem, file -> TorboxReady.close(); onCloudFilePlay(cloudItem, file) },
                    onDownloadPlay = { TorboxReady.close(); onDownloadPlay(it) },
                    onDownloadsClick = { TorboxReady.close(); onDownloadsClick() },
                )
            }
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = TorboxReady::close) }
    }
}
