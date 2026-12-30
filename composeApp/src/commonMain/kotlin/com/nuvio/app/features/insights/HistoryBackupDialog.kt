package com.nuvio.app.features.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.ui.rememberLiveTvBackupExporter
import com.nuvio.app.features.livetv.ui.rememberLiveTvBackupImporter
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import kotlin.random.Random
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Saves the active profile's watch history and torrent site searches to a file, or adds one's contents. */
@Composable
internal fun HistoryBackupDialog(onDismiss: () -> Unit) {
    val profileId = ProfileRepository.activeProfileId
    val scope = rememberCoroutineScope()
    var withKeys by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf("") }

    val save = rememberLiveTvBackupExporter(fileName = BACKUP_FILE_NAME, text = { file }) { result ->
        scope.launch {
            message = result.fold(
                onSuccess = { written -> if (written) getString(Res.string.history_backup_saved) else null },
                onFailure = { getString(Res.string.history_backup_save_failed) },
            )
        }
    }
    val restore = rememberLiveTvBackupImporter { result ->
        scope.launch {
            val text = result.getOrElse {
                message = getString(Res.string.history_backup_unreadable)
                return@launch
            } ?: return@launch
            busy = true
            message = addBackup(profileId, text)
            busy = false
        }
    }

    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.history_backup_title),
        message = stringResource(Res.string.history_backup_message),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.history_backup_keys),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.nuvio.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = withKeys, onCheckedChange = { withKeys = it })
        }
        message?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.nuvio.colors.textPrimary)
        }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss)
            DialogButton(
                text = stringResource(Res.string.history_backup_restore),
                enabled = !busy,
                onClick = {
                    message = null
                    restore()
                },
            )
            DialogButton(
                text = stringResource(Res.string.history_backup_save),
                enabled = !busy,
                style = DialogButtonStyle.Primary,
                onClick = {
                    message = null
                    scope.launch {
                        TorrentSearchRepository.ensureLoaded()
                        file = historyBackupText(WatchHistoryRepository.snapshot(profileId), TorrentSearchRepository.sources.value, withKeys)
                        save()
                    }
                },
            )
        }
    }
}

/** Adds the torrent site searches of a backup to the active profile. Returns how many were new or got their key. */
internal fun addSites(saved: List<BackupSite>): Int {
    TorrentSearchRepository.ensureLoaded()
    val sites = sitesToRestore(TorrentSearchRepository.sources.value, saved) { Random.nextLong().toULong().toString(16) }
    sites.forEach(TorrentSearchRepository::save)
    return sites.size
}

private suspend fun addBackup(profileId: Int, text: String): String {
    val backup = parseHistoryBackup(text) ?: return getString(Res.string.history_backup_unreadable)
    return runCatching {
        val plays = WatchHistoryRepository.merge(profileId, backup.months)
        getString(Res.string.history_backup_restored, plays, addSites(backup.torrentSites))
    }.getOrElse { getString(Res.string.history_backup_restore_failed) }
}

private const val BACKUP_FILE_NAME = "nuvio-history-backup.json"
