package com.nuvio.app.features.setup

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.features.backup.BackupLock
import com.nuvio.app.features.backup.OwnServer
import com.nuvio.app.features.backup.PhoneBackups
import com.nuvio.app.features.backup.RestoreDialog
import com.nuvio.app.features.backup.RestoreFrom
import com.nuvio.app.features.backup.parsePhoneBackup
import com.nuvio.app.features.backup.restoredText
import com.nuvio.app.features.livetv.ui.rememberLiveTvBackupImporter
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.tv.link.TvLinkCopies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Goes on with what was picked on the first page, once a profile is open. */
@Composable
internal fun FirstStartHost(activeProfileId: Int?, canAsk: Boolean, openPage: (SettingsPage) -> Unit) {
    if (!BackupLock.available || activeProfileId == null) return
    val step by FirstStart.step.collectAsStateWithLifecycle()
    val open by rememberUpdatedState(openPage)
    fun through(setup: Boolean) {
        FirstStart.go(FirstStep.DONE)
        if (setup) open(SettingsPage.Setup)
    }
    LaunchedEffect(Unit) { FirstStart.load() }
    LaunchedEffect(step, canAsk) {
        if (canAsk) when (step) {
            // In use since before there was a first page.
            FirstStep.WELCOME -> through(setup = false)
            FirstStep.NEW, FirstStep.COPY -> through(setup = true)
            else -> Unit
        }
    }
    if (step == FirstStep.RESTORE && canAsk) FindBackup(activeProfileId) { through(setup = true) }
    CopiedFromPhone(activeProfileId, canAsk)
}

/** The newest backup of the server, or else a file. */
@Composable
private fun FindBackup(profileId: Int, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf<RestoreFrom?>(null) }
    var looked by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(profileId) {
        if (OwnServer.isUsedBy(AuthRepository.state.value)) {
            val newest = try {
                PhoneBackups.refresh(profileId).firstOrNull()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                problem = getString(Res.string.backup_no_answer)
                null
            }
            if (newest != null) {
                // Otherwise it would be offered once more.
                PhoneBackups.offered(profileId)
                from = RestoreFrom.Server(newest)
            }
        }
        looked = true
    }
    val openFile = rememberLiveTvBackupImporter { result ->
        scope.launch {
            val text = result.getOrElse { problem = getString(Res.string.backup_not_one); return@launch } ?: return@launch
            val backup = parsePhoneBackup(text)
            if (backup == null) problem = getString(Res.string.backup_not_one) else from = RestoreFrom.File(backup)
        }
    }
    val found = from
    if (found != null) RestoreDialog(profileId, found, onDismiss = onDone)
    else if (looked) DialogSurface(onDismissRequest = onDone, title = stringResource(Res.string.first_no_backup), message = stringResource(Res.string.first_no_backup_text)) {
        problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.first_no_backup_skip), onClick = onDone, style = DialogButtonStyle.Secondary)
            DialogButton(text = stringResource(Res.string.first_no_backup_file), onClick = { problem = null; openFile() }, style = DialogButtonStyle.Primary)
        }
    }
}

/** What a paired phone sent goes in as soon as a profile is open, and the TV says what came. */
@Composable
private fun CopiedFromPhone(profileId: Int, canAsk: Boolean) {
    val waiting by TvLinkCopies.waiting.collectAsStateWithLifecycle()
    var result by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(waiting, canAsk, profileId) {
        val copy = waiting
        if (copy == null || !canAsk) return@LaunchedEffect
        result = try {
            restoredText(PhoneBackups.restoreCopy(profileId, copy))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            getString(Res.string.history_backup_restore_failed)
        }
        TvLinkCopies.take(copy)
    }
    result?.let { text ->
        DialogSurface(onDismissRequest = { result = null }, title = stringResource(Res.string.tvlink_copied_title), message = text) {
            DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = { result = null }, style = DialogButtonStyle.Primary) }
        }
    }
}
