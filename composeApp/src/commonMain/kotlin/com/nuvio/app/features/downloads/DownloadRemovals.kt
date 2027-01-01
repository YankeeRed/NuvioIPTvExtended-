package com.nuvio.app.features.downloads

import com.nuvio.app.core.ui.NuvioToastController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.download_undo
import nuvio.composeapp.generated.resources.smart_downloads_removed_many
import nuvio.composeapp.generated.resources.smart_downloads_removed_one
import org.jetbrains.compose.resources.getString

/**
 * Takes watched downloads away so that it can be undone: they disappear at once, and their files go once
 * the time for Undo is over. Closing the app before that keeps them.
 */
internal object DownloadRemovals {
    const val UNDO_MS = 8_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    /** Gone from sight, but still there. */
    val pending: StateFlow<Set<String>> = _pending.asStateFlow()

    /** [keepAfterUndo]: what comes back is locked, or Remove after watching would take it again at once. */
    fun remove(items: List<DownloadItem>, keepAfterUndo: Boolean) {
        val ids = items.map { it.id }.filterNot { it in _pending.value }.toSet()
        if (ids.isEmpty()) return
        _pending.update { it + ids }
        val job = scope.launch {
            delay(UNDO_MS)
            withContext(NonCancellable) {
                ids.forEach(DownloadsRepository::cancelDownload)
                _pending.update { it - ids }
            }
        }
        scope.launch {
            val one = items.singleOrNull()
            NuvioToastController.show(
                message = if (one != null) getString(Res.string.smart_downloads_removed_one, one.nameWithCode())
                else getString(Res.string.smart_downloads_removed_many, ids.size),
                durationMillis = UNDO_MS - 500L,
                actionLabel = getString(Res.string.download_undo),
                onAction = {
                    job.cancel()
                    if (keepAfterUndo) DownloadsRepository.updateSmartSettings { settings ->
                        items.filter { it.id in ids }.fold(settings) { all, item -> all.lock(item, true) }
                    }
                    _pending.update { it - ids }
                },
            )
        }
    }
}
