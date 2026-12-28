package com.nuvio.app.features.home.sagas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioToastController
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** "2025-01-31 18:05", in the time zone of the device. */
private fun logTime(at: Long): String =
    Instant.fromEpochMilliseconds(at).toLocalDateTime(TimeZone.currentSystemDefault()).toString().take(16).replace('T', ' ')

/** What Gemini was asked for sagas and what it answered: a list, and one of them to read or copy. */
@Composable
internal fun SagaLogDialog(profileId: Int, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { SagaLog.load(); SagaTitles.load() }
    val all by SagaLog.entries.collectAsStateWithLifecycle()
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val entries = all.filter { it.profileId == profileId }
    var open by remember { mutableStateOf<SagaLogEntry?>(null) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val shown = open
    if (shown == null) {
        DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.sagas_log), message = stringResource(Res.string.sagas_log_desc)) {
            if (entries.isEmpty()) Text(stringResource(Res.string.sagas_log_empty), style = MaterialTheme.typography.bodyMedium)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(entries) { entry ->
                    Column(Modifier.fillMaxWidth().clickable { open = entry }.padding(vertical = 9.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyMedium)
                        val result = entry.saga?.let { stringResource(Res.string.sagas_log_titles, it.stops.distinctBy { stop -> stop.titleKey }.size) }
                            ?: entry.problem ?: stringResource(Res.string.sagas_log_stopped)
                        Text("${logTime(entry.at)} • $result", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            DialogButtons {
                if (entries.isNotEmpty()) {
                    DialogButton(text = stringResource(Res.string.sagas_log_clear), onClick = { SagaLog.clear(profileId) }, style = DialogButtonStyle.Destructive)
                }
                DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss, style = DialogButtonStyle.Secondary)
            }
        }
        return
    }
    val text = remember(shown, answers) { shown.asText(logTime(shown.at), answers) }
    // By line: one text of this length would be slow to scroll.
    val lines = remember(text) { text.lines() }
    DialogSurface(onDismissRequest = { open = null }, title = shown.title) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(lines) { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.sagas_log_back), onClick = { open = null }, style = DialogButtonStyle.Secondary)
            DialogButton(
                text = stringResource(Res.string.sagas_log_copy),
                onClick = {
                    clipboard.setText(AnnotatedString(text))
                    scope.launch { NuvioToastController.show(getString(Res.string.sagas_log_copied)) }
                },
                style = DialogButtonStyle.Primary,
            )
        }
    }
}
