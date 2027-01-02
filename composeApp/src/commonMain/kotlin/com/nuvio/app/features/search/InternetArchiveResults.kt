package com.nuvio.app.features.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.downloads.DownloadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.everything_archive_empty
import nuvio.composeapp.generated.resources.everything_archive_offline
import nuvio.composeapp.generated.resources.everything_archive_open
import nuvio.composeapp.generated.resources.everything_archive_pick
import org.jetbrains.compose.resources.stringResource

internal data class ArchiveResults(val finds: List<ArchiveFind> = emptyList(), val waiting: Boolean = false, val failed: Boolean = false)

@Composable
internal fun rememberArchiveResults(query: String): ArchiveResults {
    val results by produceState(ArchiveResults(), query) {
        val asks = query.length >= 3
        value = ArchiveResults(waiting = asks)
        if (!asks) return@produceState
        delay(700)
        value = try {
            ArchiveResults(InternetArchiveFiles.search(query))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            ArchiveResults(failed = true)
        }
    }
    return results
}

/** Shows what is in it when it is touched. */
@Composable
internal fun ArchiveFindRow(
    find: ArchiveFind,
    downloading: Map<String, DownloadItem>,
    onCloudFilePlay: ((CloudLibraryItem, CloudLibraryFile) -> Unit)?,
    onDownloadPlay: ((DownloadItem) -> Unit)?,
    onDownloadsClick: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FoundRow(
        icon = find.kind.icon,
        title = find.title,
        about = listOf(find.by, find.year, InternetArchiveFiles.NAME).filter(String::isNotEmpty).joinToString(" · "),
        ticketAbout = listOf(find.by, InternetArchiveFiles.NAME).filter(String::isNotEmpty).joinToString(" · "),
        number = find.year.ifEmpty { stringResource(find.kind.label) },
        unit = stringResource(Res.string.everything_archive_open),
        onClick = { open = true },
    )
    if (!open) return
    val item by produceState<Result<CloudLibraryItem?>?>(null, find.id) {
        value = try { Result.success(InternetArchiveFiles.open(find.id)) } catch (error: CancellationException) { throw error } catch (error: Exception) { Result.failure(error) }
    }
    ArchiveFilesDialog(find, item, downloading, { open = false }, onCloudFilePlay, onDownloadPlay, onDownloadsClick)
}

@Composable
internal fun ArchiveFilesDialog(
    find: ArchiveFind,
    /** Null while it is being read. */
    item: Result<CloudLibraryItem?>?,
    downloading: Map<String, DownloadItem>,
    close: () -> Unit,
    onCloudFilePlay: ((CloudLibraryItem, CloudLibraryFile) -> Unit)?,
    onDownloadPlay: ((DownloadItem) -> Unit)?,
    onDownloadsClick: () -> Unit,
) {
    val files = remember(item) { item?.getOrNull()?.let(EverythingSearch::filesOf).orEmpty() }
    DialogSurface(
        onDismissRequest = close,
        title = find.title,
        message = when {
            item == null -> null
            item.isFailure -> stringResource(Res.string.everything_archive_offline)
            files.isEmpty() -> stringResource(Res.string.everything_archive_empty)
            else -> stringResource(Res.string.everything_archive_pick)
        },
    ) {
        if (item == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(files, key = { it.key }) { hit ->
                CloudFileRow(
                    hit = hit,
                    download = downloading[hit.key],
                    onCloudFilePlay = { cloudItem, file -> close(); onCloudFilePlay?.invoke(cloudItem, file) },
                    onDownloadPlay = { close(); onDownloadPlay?.invoke(it) },
                    onDownloadsClick = { close(); onDownloadsClick() },
                )
            }
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = close) }
    }
}
