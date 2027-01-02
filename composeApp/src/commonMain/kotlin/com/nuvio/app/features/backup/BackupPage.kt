package com.nuvio.app.features.backup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.format.formatLocalDateTime
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.sync.SyncClientIdentity
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.insights.addSites
import com.nuvio.app.features.insights.WatchHistoryRepository
import com.nuvio.app.features.insights.parseHistoryBackup
import com.nuvio.app.features.livetv.ui.rememberLiveTvBackupExporter
import com.nuvio.app.features.livetv.ui.rememberLiveTvBackupImporter
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.features.settings.SettingsSecretTextField
import com.nuvio.app.features.settings.SettingsSwitchRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val FILE_NAME = "nuvio-phone-backup.json"
internal const val SHORTEST_PASSWORD = 6

internal fun kindName(kind: BackupKind): StringResource = when (kind) {
    BackupKind.SAGAS -> Res.string.backup_kind_sagas
    BackupKind.HISTORY -> Res.string.backup_kind_history
    BackupKind.CURIO -> Res.string.backup_kind_curio
    BackupKind.MUSIC -> Res.string.backup_kind_music
    BackupKind.DOWNLOADS -> Res.string.backup_kind_downloads
    BackupKind.SOURCES -> Res.string.backup_kind_sources
    BackupKind.KEYS -> Res.string.backup_kind_keys
    BackupKind.SIGN_INS -> Res.string.backup_kind_sign_ins
    BackupKind.LIVE_TV -> Res.string.backup_kind_live_tv
    BackupKind.VPN -> Res.string.backup_kind_vpn
}

private suspend fun names(kinds: List<BackupKind>): String = kinds.map { getString(kindName(it)) }.joinToString(", ")

/** What came back, in words. */
internal suspend fun restoredText(done: BackupRestored.Done): String {
    val signIns = signInsPart.last.value.takeIf { BackupKind.SIGN_INS in done.added || BackupKind.SIGN_INS in done.same }
    return listOfNotNull(
        done.added.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_added, names(it)) },
        done.same.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_same, names(it)) },
        done.failed.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_part_failed, names(it)) },
        signIns?.back?.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_signed_in, it.joinToString(", ")) },
        signIns?.kept?.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_sign_in_kept, it.joinToString(", ")) },
        signIns?.failed?.takeIf { it.isNotEmpty() }?.let { getString(Res.string.backup_sign_in_failed, it.joinToString(", ")) },
        if (BackupKind.VPN in done.added) getString(Res.string.backup_vpn_off) else null,
    ).joinToString("\n\n")
}

/** Settings › Backup. */
internal fun LazyListScope.backupContent(isTablet: Boolean) {
    item {
        val profileId = ProfileRepository.activeProfileId
        val state by PhoneBackups.state.collectAsState()
        val auth by AuthRepository.state.collectAsState()
        val server by ServerConfigurationRepository.active.collectAsState()
        val ready = remember(auth, server) { OwnServer.isUsedBy(auth) }
        val scope = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf<String?>(null) }
        var askPassword by remember { mutableStateOf(false) }
        var restoring by remember { mutableStateOf<RestoreFrom?>(null) }
        var file by remember { mutableStateOf("") }

        LaunchedEffect(profileId, ready) {
            PhoneBackups.open(profileId)
            if (ready) try {
                PhoneBackups.refresh(profileId)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message = getString(Res.string.backup_no_answer)
            }
        }
        val saveFile = rememberLiveTvBackupExporter(fileName = FILE_NAME, text = { file }) { result ->
            file = ""
            scope.launch {
                val written = result.getOrElse { message = getString(Res.string.history_backup_save_failed); return@launch }
                // What is missing from the file was already said.
                if (written && message == null) message = getString(Res.string.history_backup_saved)
            }
        }
        val openFile = rememberLiveTvBackupImporter { result ->
            scope.launch {
                val text = result.getOrElse { message = getString(Res.string.backup_not_one); return@launch } ?: return@launch
                val backup = parsePhoneBackup(text)
                // The file "Back up watch history" makes.
                val history = if (backup == null) parseHistoryBackup(text) else null
                when {
                    backup != null -> restoring = RestoreFrom.File(backup)
                    history != null -> message = try {
                        getString(Res.string.history_backup_restored, WatchHistoryRepository.merge(profileId, history.months), addSites(history.torrentSites))
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        getString(Res.string.history_backup_restore_failed)
                    }
                    else -> message = getString(Res.string.backup_not_one)
                }
            }
        }
        fun work(failed: StringResource, action: suspend () -> Unit) {
            if (busy) return
            busy = true
            message = null
            scope.launch {
                try {
                    action()
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    message = getString(failed)
                } finally {
                    busy = false
                }
            }
        }

        BackupPage(
            state = state, ready = ready, busy = busy, message = message, thisDevice = SyncClientIdentity.currentClientId(), isTablet = isTablet,
            onBackUp = {
                work(Res.string.backup_failed) {
                    val made = PhoneBackups.backUp(profileId)
                    message = when {
                        made.missing.isNotEmpty() -> getString(Res.string.backup_missing, names(made.missing))
                        made.copy == null -> getString(Res.string.backup_nothing)
                        else -> getString(Res.string.history_backup_saved)
                    }
                }
            },
            onAutomatic = PhoneBackups::setAutomatic,
            onPassword = { on -> if (on) askPassword = true else work(Res.string.backup_password_failed) { PhoneBackups.setPassword(null) } },
            onCopy = { message = null; restoring = RestoreFrom.Server(it) },
            onSaveFile = {
                work(Res.string.history_backup_save_failed) {
                    val (text, missing) = PhoneBackups.fileText(profileId)
                    if (missing.isNotEmpty()) message = getString(Res.string.backup_missing, names(missing))
                    if (text == null) message = getString(Res.string.backup_nothing) else {
                        file = text
                        saveFile()
                    }
                }
            },
            onOpenFile = { message = null; openFile() },
        )
        if (askPassword) PasswordDialog(
            onDismiss = { askPassword = false },
            onPassword = { typed ->
                askPassword = false
                work(Res.string.backup_password_failed) { PhoneBackups.setPassword(typed) }
            },
        )
        restoring?.let { from -> RestoreDialog(profileId, from, onDismiss = { restoring = null }) }
    }
}

@Composable
internal fun BackupPage(
    state: PhoneBackupState,
    /** Signed in to a server of one's own. */
    ready: Boolean,
    busy: Boolean,
    message: String?,
    thisDevice: String,
    isTablet: Boolean,
    onBackUp: () -> Unit,
    onAutomatic: (Boolean) -> Unit,
    onPassword: (Boolean) -> Unit,
    onCopy: (BackupCopy) -> Unit,
    onSaveFile: () -> Unit,
    onOpenFile: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsGroup(isTablet = isTablet) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(if (!ready || state.failed) Icons.Rounded.CloudOff else if (state.lastAtMs > 0L) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload)
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                when {
                                    !ready -> Res.string.backup_no_server
                                    state.lastAtMs > 0L -> Res.string.backup_on_server
                                    else -> Res.string.backup_none_yet
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                        )
                        Text(
                            when {
                                !ready -> stringResource(Res.string.backup_no_server_text)
                                state.failed -> stringResource(Res.string.backup_auto_failed)
                                state.lastAtMs > 0L -> stringResource(Res.string.backup_last, formatLocalDateTime(state.lastAtMs))
                                else -> stringResource(Res.string.backup_none_yet_text)
                            },
                            style = MaterialTheme.typography.bodyMedium, color = colors.textMuted,
                        )
                    }
                }
                if (ready) Button(onClick = onBackUp, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    if (busy) NuvioLoadingIndicator(size = 20.dp) else Text(stringResource(Res.string.backup_now))
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary) }
            }
        }
        SettingsGroup(isTablet = isTablet) {
            if (ready) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.backup_automatic),
                    description = stringResource(Res.string.backup_automatic_text),
                    checked = state.automatic, isTablet = isTablet, onCheckedChange = onAutomatic,
                )
                SettingsGroupDivider(isTablet = isTablet)
            }
            SettingsSwitchRow(
                title = stringResource(Res.string.backup_secrets),
                description = stringResource(if (state.hasPassword) Res.string.backup_secrets_on else Res.string.backup_secrets_text),
                checked = state.hasPassword, enabled = !busy, isTablet = isTablet, onCheckedChange = onPassword,
            )
        }
        if (ready && !state.copies.isNullOrEmpty()) SettingsSection(title = stringResource(Res.string.backup_copies), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                state.copies.forEachIndexed { at, copy ->
                    if (at > 0) SettingsGroupDivider(isTablet = isTablet)
                    CopyRow(copy, copy.deviceId == thisDevice, enabled = !busy) { onCopy(copy) }
                }
            }
        }
        SettingsSection(title = stringResource(Res.string.backup_file), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.backup_file_save), description = stringResource(Res.string.backup_file_save_text),
                    icon = Icons.Rounded.FileUpload, enabled = !busy, isTablet = isTablet, onClick = onSaveFile,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.backup_file_open), description = stringResource(Res.string.backup_file_open_text),
                    icon = Icons.Rounded.FileDownload, enabled = !busy, isTablet = isTablet, onClick = onOpenFile,
                )
            }
        }
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Res.string.backup_note_inside, Res.string.backup_note_not, Res.string.backup_note_computer).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            }
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector) {
    val accent = MaterialTheme.nuvio.colors.accent
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun CopyRow(copy: BackupCopy, isThis: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = colors.textMuted)
        Column(Modifier.weight(1f)) {
            Text(formatLocalDateTime(copy.savedAtMs), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(
                if (isThis) stringResource(Res.string.backup_this_phone, copy.device) else copy.device,
                style = MaterialTheme.typography.bodySmall, color = colors.textMuted,
            )
        }
        if (copy.locked) Icon(Icons.Rounded.Lock, contentDescription = stringResource(Res.string.backup_locked), tint = colors.textMuted, modifier = Modifier.size(18.dp))
        Text(stringResource(Res.string.history_backup_restore), style = MaterialTheme.typography.labelLarge, color = colors.accent)
    }
}

@Composable
internal fun PasswordDialog(onDismiss: () -> Unit, onPassword: (String) -> Unit) {
    // Not kept when the app is closed: a password has no place in saved screens.
    var typed by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val differs = again.isNotEmpty() && !typed.startsWith(again)
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.backup_password_new), message = stringResource(Res.string.backup_password_new_text)) {
        SettingsSecretTextField(typed, { typed = it }, stringResource(Res.string.backup_password), Modifier.fillMaxWidth())
        SettingsSecretTextField(again, { again = it }, stringResource(Res.string.backup_password_again), Modifier.fillMaxWidth(), isError = differs)
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), onClick = onDismiss, style = DialogButtonStyle.Secondary)
            DialogButton(
                text = stringResource(Res.string.backup_password_use), enabled = typed.length >= SHORTEST_PASSWORD && typed == again,
                onClick = { onPassword(typed) }, style = DialogButtonStyle.Primary,
            )
        }
    }
}

/** What to restore. */
internal sealed interface RestoreFrom {
    data class Server(val copy: BackupCopy) : RestoreFrom
    data class File(val backup: PhoneBackup) : RestoreFrom
}

/** Fetches the backup, says what is in it, asks for the password when it needs one, and tells what came back. */
@Composable
internal fun RestoreDialog(profileId: Int, from: RestoreFrom, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var backup by remember(from) { mutableStateOf((from as? RestoreFrom.File)?.backup) }
    var needsPassword by remember(from) { mutableStateOf(false) }
    var password by remember(from) { mutableStateOf("") }
    var busy by remember(from) { mutableStateOf(true) }
    var problem by remember(from) { mutableStateOf<String?>(null) }
    var result by remember(from) { mutableStateOf<String?>(null) }

    LaunchedEffect(from) {
        try {
            if (from is RestoreFrom.Server) backup = PhoneBackups.load(profileId, from.copy)
            val loaded = backup
            if (loaded == null) problem = getString(Res.string.backup_gone) else needsPassword = !PhoneBackups.opensHere(loaded)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            problem = getString(Res.string.backup_no_answer)
        }
        busy = false
    }

    fun restore(withLocked: Boolean) {
        val chosen = backup ?: return
        busy = true
        problem = null
        scope.launch {
            try {
                when (val done = PhoneBackups.restore(profileId, chosen, password.takeIf { needsPassword }, withLocked)) {
                    BackupRestored.WrongPassword -> problem = getString(Res.string.backup_password_wrong)
                    is BackupRestored.Done -> result = listOfNotNull(
                        restoredText(done),
                        // Saved without a password, or opened without it.
                        if (!withLocked || BackupKind.SIGN_INS.id !in chosen.parts) getString(Res.string.backup_no_sign_ins) else null,
                    ).joinToString("\n\n")
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                problem = getString(Res.string.history_backup_restore_failed)
            }
            busy = false
        }
    }

    val inside = backup?.parts.orEmpty().mapNotNull(BackupKind::of).map { stringResource(kindName(it)) }.joinToString(", ")
    DialogSurface(
        onDismissRequest = { if (!busy) onDismiss() },
        title = stringResource(if (result == null) Res.string.backup_restore_title else Res.string.backup_restored),
        message = result ?: backup?.let { stringResource(Res.string.backup_restore_text, it.device, formatLocalDateTime(it.savedAtMs), inside) },
    ) {
        if (busy) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NuvioLoadingIndicator(size = 28.dp) }
        if (result == null && backup != null && needsPassword) SettingsSecretTextField(
            password, { password = it }, stringResource(Res.string.backup_password), Modifier.fillMaxWidth(), enabled = !busy,
        )
        problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        DialogButtons {
            if (result != null || backup == null) {
                DialogButton(text = stringResource(Res.string.action_close), enabled = !busy || backup == null, onClick = onDismiss)
            } else {
                if (needsPassword) DialogButton(
                    text = stringResource(Res.string.backup_without_password), enabled = !busy, onClick = { restore(withLocked = false) }, style = DialogButtonStyle.Secondary,
                ) else DialogButton(text = stringResource(Res.string.action_cancel), enabled = !busy, onClick = onDismiss, style = DialogButtonStyle.Secondary)
                DialogButton(
                    text = stringResource(Res.string.history_backup_restore), enabled = !busy && (!needsPassword || password.isNotEmpty()),
                    onClick = { restore(withLocked = true) }, style = DialogButtonStyle.Primary,
                )
            }
        }
    }
}

/** Keeps the backups going while the app is open, and offers the newest one on a phone that has nothing yet. */
@Composable
internal fun PhoneBackupHost(activeProfileId: Int?, canAsk: Boolean) {
    if (!BackupLock.available || activeProfileId == null) return
    val auth by AuthRepository.state.collectAsState()
    val server by ServerConfigurationRepository.active.collectAsState()
    val ready = remember(auth, server) { OwnServer.isUsedBy(auth) }
    var offer by remember(activeProfileId) { mutableStateOf<BackupCopy?>(null) }
    var restoring by remember(activeProfileId) { mutableStateOf<BackupCopy?>(null) }
    LaunchedEffect(activeProfileId, ready) {
        if (!ready) return@LaunchedEffect
        launch { PhoneBackups.keepUp(activeProfileId) }
        kotlinx.coroutines.delay(4_000)
        offer = PhoneBackups.toOffer(activeProfileId)
    }
    val copy = offer
    if (copy != null && canAsk) DialogSurface(
        onDismissRequest = { offer = null },
        title = stringResource(Res.string.backup_offer),
        message = stringResource(Res.string.backup_offer_text, copy.device, formatLocalDateTime(copy.savedAtMs)),
    ) {
        fun answered() {
            PhoneBackups.offered(activeProfileId)
            offer = null
        }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.backup_offer_no), onClick = ::answered, style = DialogButtonStyle.Secondary)
            DialogButton(text = stringResource(Res.string.backup_offer_yes), onClick = { restoring = copy; answered() }, style = DialogButtonStyle.Primary)
        }
    }
    restoring?.let { RestoreDialog(activeProfileId, RestoreFrom.Server(it), onDismiss = { restoring = null }) }
}
