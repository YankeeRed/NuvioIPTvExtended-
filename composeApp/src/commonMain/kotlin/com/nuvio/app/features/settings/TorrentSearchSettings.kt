package com.nuvio.app.features.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.features.torrentsearch.TorrentSearchClient
import com.nuvio.app.features.torrentsearch.TorrentSearchException
import com.nuvio.app.features.torrentsearch.TorrentSearchProblem
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchSource
import com.nuvio.app.features.torrentsearch.TorrentSearchType
import kotlin.random.Random
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_remove
import nuvio.composeapp.generated.resources.action_save
import nuvio.composeapp.generated.resources.torrent_search_add
import nuvio.composeapp.generated.resources.torrent_search_add_description
import nuvio.composeapp.generated.resources.torrent_search_address
import nuvio.composeapp.generated.resources.torrent_search_address_wrong
import nuvio.composeapp.generated.resources.torrent_search_hint_jackett
import nuvio.composeapp.generated.resources.torrent_search_hint_prowlarr
import nuvio.composeapp.generated.resources.torrent_search_hint_torznab
import nuvio.composeapp.generated.resources.torrent_search_key
import nuvio.composeapp.generated.resources.torrent_search_no_sites
import nuvio.composeapp.generated.resources.torrent_search_problem_answer
import nuvio.composeapp.generated.resources.torrent_search_problem_key
import nuvio.composeapp.generated.resources.torrent_search_problem_unreachable
import nuvio.composeapp.generated.resources.torrent_search_section
import nuvio.composeapp.generated.resources.torrent_search_test
import nuvio.composeapp.generated.resources.torrent_search_works
import nuvio.composeapp.generated.resources.torrent_search_works_sites
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal val TorrentSearchProblem.text: StringResource
    get() = when (this) {
        TorrentSearchProblem.Key -> Res.string.torrent_search_problem_key
        TorrentSearchProblem.Unreachable -> Res.string.torrent_search_problem_unreachable
        TorrentSearchProblem.Answer -> Res.string.torrent_search_problem_answer
    }

@Composable
internal fun TorrentSearchSettingsSection(isTablet: Boolean) {
    LaunchedEffect(Unit) { TorrentSearchRepository.ensureLoaded() }
    val sources by TorrentSearchRepository.sources.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsSection(title = stringResource(Res.string.torrent_search_section), isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            sources.forEach { source ->
                DebridPreferenceRow(
                    isTablet = isTablet,
                    title = source.label,
                    description = source.url,
                    value = "",
                    enabled = true,
                    onClick = { editing = source.id },
                )
                SettingsGroupDivider(isTablet = isTablet)
            }
            DebridPreferenceRow(
                isTablet = isTablet,
                title = stringResource(Res.string.torrent_search_add),
                description = stringResource(Res.string.torrent_search_add_description),
                value = "",
                enabled = true,
                onClick = { adding = true },
            )
        }
    }
    if (adding) TorrentSearchDialog(null) { adding = false }
    sources.firstOrNull { it.id == editing }?.let { source -> TorrentSearchDialog(source) { editing = null } }
}

/** Adds a torrent search, or changes [source]. */
@Composable
internal fun TorrentSearchDialog(source: TorrentSearchSource?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val id = rememberSaveable { source?.id ?: Random.nextLong().toULong().toString(16) }
    var type by rememberSaveable { mutableStateOf(source?.type ?: TorrentSearchType.Prowlarr) }
    var address by rememberSaveable { mutableStateOf(source?.url.orEmpty()) }
    var key by remember { mutableStateOf(source?.apiKey.orEmpty()) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val wrongAddress = stringResource(Res.string.torrent_search_address_wrong)

    fun entered(): TorrentSearchSource? = TorrentSearchSource.of(id, type, address, key).also {
        if (it == null) {
            result = wrongAddress
            failed = true
        }
    }

    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.torrent_search_section)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TorrentSearchType.entries.forEach { option ->
                FilterChip(
                    selected = type == option,
                    enabled = !testing,
                    onClick = { type = option; result = null },
                    label = { Text(option.name) },
                )
            }
        }
        Text(
            text = stringResource(
                when (type) {
                    TorrentSearchType.Prowlarr -> Res.string.torrent_search_hint_prowlarr
                    TorrentSearchType.Jackett -> Res.string.torrent_search_hint_jackett
                    TorrentSearchType.Torznab -> Res.string.torrent_search_hint_torznab
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NuvioInputField(
            value = address,
            onValueChange = { address = it; result = null },
            placeholder = stringResource(Res.string.torrent_search_address),
        )
        NuvioInputField(
            value = key,
            onValueChange = { key = it; result = null },
            placeholder = stringResource(Res.string.torrent_search_key),
        )
        result?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        DialogButtons {
            if (source != null) DialogButton(
                text = stringResource(Res.string.action_remove),
                enabled = !testing,
                onClick = {
                    onDismiss()
                    TorrentSearchRepository.remove(source.id)
                },
            ) else DialogButton(text = stringResource(Res.string.action_cancel), onClick = onDismiss)
            DialogButton(
                text = stringResource(Res.string.torrent_search_test),
                enabled = address.isNotBlank() && !testing,
                loading = testing,
                onClick = {
                    entered()?.let { entered ->
                        testing = true
                        result = null
                        scope.launch {
                            try {
                                val sites = TorrentSearchClient.test(entered)
                                failed = sites == 0
                                result = when (sites) {
                                    null -> getString(Res.string.torrent_search_works)
                                    0 -> getString(Res.string.torrent_search_no_sites)
                                    else -> getString(Res.string.torrent_search_works_sites, sites)
                                }
                            } catch (error: TorrentSearchException) {
                                failed = true
                                result = getString(error.problem.text)
                            } finally {
                                testing = false
                            }
                        }
                    }
                },
            )
            DialogButton(
                text = stringResource(Res.string.action_save),
                style = DialogButtonStyle.Primary,
                enabled = address.isNotBlank() && !testing,
                onClick = {
                    entered()?.let {
                        TorrentSearchRepository.save(it)
                        onDismiss()
                    }
                },
            )
        }
    }
}
