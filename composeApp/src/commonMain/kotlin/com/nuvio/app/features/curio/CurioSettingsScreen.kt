package com.nuvio.app.features.curio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.features.settings.SettingsSwitchRow
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CurioSettingsScreen(onBack: () -> Unit) {
    val (profileId, state) = rememberCurioState()
    val connected by TrackingProviderRegistry.connectedProviderIds.collectAsStateWithLifecycle()
    fun change(change: (CurioStoredState) -> CurioStoredState) = CurioStateRepository.update(profileId, change)
    NuvioScreen(titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = stringResource(Res.string.curio_settings), onBack = onBack) }
        item(key = "home") {
            SettingsSection(title = stringResource(Res.string.curio_settings_home), isTablet = false) {
                SettingsGroup(isTablet = false) {
                    HomeRowChoices(state.homeRows) { key -> change { it.copy(homeRows = if (key in it.homeRows) it.homeRows - key else it.homeRows + key) } }
                }
            }
        }
        item(key = "ratings") {
            SettingsSection(title = stringResource(Res.string.curio_settings_ratings), isTablet = false) {
                SettingsGroup(isTablet = false) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.curio_settings_ask_title),
                        description = stringResource(Res.string.curio_settings_ask_sub),
                        checked = state.asksAfterWatching,
                        isTablet = false,
                        onCheckedChange = { on -> change { it.copy(askAfterWatching = on) } },
                    )
                    if (TrackingProviderId.TRAKT in connected) {
                        SettingsGroupDivider(isTablet = false)
                        SettingsSwitchRow(
                            title = stringResource(Res.string.curio_settings_trakt_import_title),
                            description = stringResource(Res.string.curio_settings_trakt_import_sub),
                            checked = state.traktImport == true,
                            isTablet = false,
                            onCheckedChange = { on ->
                                change { it.copy(traktImport = on) }
                                if (on) CurioPicksStore.requestRebuild()
                            },
                        )
                        SettingsGroupDivider(isTablet = false)
                        SettingsSwitchRow(
                            title = stringResource(Res.string.curio_settings_trakt_export_title),
                            description = stringResource(Res.string.curio_settings_trakt_export_sub),
                            checked = state.traktExport == true,
                            isTablet = false,
                            onCheckedChange = { on -> change { it.copy(traktExport = on) } },
                        )
                    }
                }
            }
        }
        item(key = "rated") {
            SettingsSection(title = stringResource(Res.string.curio_settings_rated), isTablet = false) {
                SettingsGroup(isTablet = false) {
                    val times = state.ratedAt.orEmpty()
                    listOf(
                        Res.string.curio_settings_loved to state.loved,
                        Res.string.curio_settings_liked to state.liked,
                        Res.string.curio_settings_not_for_me to state.dismissed,
                    ).forEachIndexed { index, (label, keys) ->
                        if (index > 0) SettingsGroupDivider(isTablet = false)
                        RatedTitles(label, keys.sortedByDescending { times[it] ?: 0L }) { key ->
                            CurioPicksStore.start()
                            CurioStateRepository.rate(profileId, key, CurioRating.Cleared)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeRowChoices(chosen: List<String>, onToggle: (String) -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Note(stringResource(Res.string.curio_settings_home_sub))
        CurioHomeTypes.filter { it.hasMoods }.forEach { type ->
            Text(stringResource(type.label), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CurioMoodId.entries.forEach { mood ->
                    val key = curioHomeRowKey(type, mood)
                    Chip(stringResource(mood.label), selected = key in chosen, onClick = { onToggle(key) })
                }
            }
        }
        Text(stringResource(Res.string.curio_settings_home_more), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CurioHomeTypes.filterNot { it.hasMoods }.forEach { type ->
                val key = curioHomeRowKey(type, CurioMoodId.ForYou)
                Chip(stringResource(type.label), selected = key in chosen, onClick = { onToggle(key) })
            }
        }
    }
}

/** A list to open; tapping a title in it takes its rating back. */
@Composable
private fun RatedTitles(label: StringResource, keys: List<String>, onClear: (String) -> Unit) {
    var open by rememberSaveable(label.key) { mutableStateOf(false) }
    SettingsNavigationRow(
        title = stringResource(label, keys.size),
        description = if (open && keys.isNotEmpty()) stringResource(Res.string.curio_settings_rated_tap) else null,
        enabled = keys.isNotEmpty(),
        isTablet = false,
        onClick = { open = !open },
    )
    if (!open) return
    val names = remember(keys) { CurioPicksStore.ratedTitles(keys).associate { it.key to it.name } }
    keys.forEach { key ->
        SettingsGroupDivider(isTablet = false)
        // A title Curio hasn't looked up yet is only known by its id.
        SettingsNavigationRow(title = names[key]?.takeIf { it.isNotBlank() } ?: key.substringAfter(':'), description = null, isTablet = false, onClick = { onClear(key) })
    }
}
