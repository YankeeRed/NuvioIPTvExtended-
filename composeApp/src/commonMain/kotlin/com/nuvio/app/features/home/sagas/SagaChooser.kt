package com.nuvio.app.features.home.sagas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioBottomSheetActionRow
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Outlives the sheet, which closes at the same tap. */
private val saving = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun setHidden(ids: Collection<String>, hide: Boolean) {
    saving.launch {
        try {
            MySagas.setHidden(ids, hide)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            NuvioToastController.show(getString(Res.string.sagas_choose_failed))
        }
    }
}

/** For a saga that was held down on Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SagaHeldSheet(saga: Saga, onChoose: () -> Unit, onDone: () -> Unit) {
    NuvioModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(
                saga.name, Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
            NuvioBottomSheetActionRow(
                title = stringResource(Res.string.sagas_take_off), icon = Icons.Rounded.VisibilityOff,
                onClick = { setHidden(listOf(saga.id), hide = true); onDone() },
            )
            NuvioBottomSheetActionRow(
                title = stringResource(Res.string.sagas_choose), icon = Icons.Rounded.Checklist,
                onClick = { onDone(); onChoose() },
            )
        }
    }
}

/** Every saga with a checkmark: only the checked ones are on Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SagaChooser(onDone: () -> Unit) {
    val hidden by MySagas.hidden.collectAsStateWithLifecycle()
    val mine = rememberMySagas()
    val sagas by produceState(emptyList<Saga>(), mine) {
        // Waits for the user's own, and with them for what is hidden.
        if (mine != null) value = withContext(Dispatchers.Default) { listOf(mine, SagaCatalog.all).flatMap { list -> list.sortedBy { it.name.lowercase() } } }
    }
    NuvioModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(stringResource(Res.string.sagas_choose), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(Res.string.sagas_choose_desc), Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { setHidden(sagas.map { it.id }, hide = false) }) { Text(stringResource(Res.string.sagas_choose_all)) }
                TextButton(onClick = { setHidden(sagas.map { it.id }, hide = true) }) { Text(stringResource(Res.string.sagas_choose_none)) }
            }
        }
        val news by SagaNewsCheck.state.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { SagaNewsCheck.open(ProfileRepository.activeProfileId) }
        Row(
            Modifier.fillMaxWidth().clickable { SagaNewsCheck.setOn(!news.on) }.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.sagas_news_setting), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.sagas_news_setting_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = news.on, onCheckedChange = null)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(bottom = 16.dp)) {
            items(sagas, key = { it.id }) { saga ->
                val shown = saga.id !in hidden
                Row(
                    Modifier.fillMaxWidth().clickable { setHidden(listOf(saga.id), hide = shown) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(saga.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Checkbox(checked = shown, onCheckedChange = null)
                }
            }
        }
    }
}
