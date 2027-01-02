package com.nuvio.app.features.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.features.settings.SettingsSliderRow
import com.nuvio.app.features.settings.SettingsSwitchRow
import com.nuvio.app.features.streams.StreamPreferenceSheet
import com.nuvio.app.features.streams.streamFilterLabel
import com.nuvio.app.isIos
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_done
import nuvio.composeapp.generated.resources.active_downloads_desc
import nuvio.composeapp.generated.resources.active_downloads_title
import nuvio.composeapp.generated.resources.auto_source_choices
import nuvio.composeapp.generated.resources.auto_source_choices_desc
import nuvio.composeapp.generated.resources.auto_source_tap
import nuvio.composeapp.generated.resources.auto_source_tap_desc
import nuvio.composeapp.generated.resources.compose_settings_root_downloads_title
import nuvio.composeapp.generated.resources.dlp_backup
import nuvio.composeapp.generated.resources.dlp_movies
import nuvio.composeapp.generated.resources.downloads_folder_desc
import nuvio.composeapp.generated.resources.dlp_quality
import nuvio.composeapp.generated.resources.dlp_show_button
import nuvio.composeapp.generated.resources.dlp_show_button_desc
import nuvio.composeapp.generated.resources.dlp_when
import nuvio.composeapp.generated.resources.dlp_where
import nuvio.composeapp.generated.resources.download_help_title
import nuvio.composeapp.generated.resources.download_limit_desc
import nuvio.composeapp.generated.resources.download_limit_title
import nuvio.composeapp.generated.resources.download_switch_desc
import nuvio.composeapp.generated.resources.download_switch_title
import nuvio.composeapp.generated.resources.downloads_episodes
import nuvio.composeapp.generated.resources.playlist_download_choose
import nuvio.composeapp.generated.resources.smart_downloads_background
import nuvio.composeapp.generated.resources.smart_downloads_background_desc
import nuvio.composeapp.generated.resources.smart_downloads_next_at
import nuvio.composeapp.generated.resources.smart_downloads_next_at_desc
import nuvio.composeapp.generated.resources.smart_downloads_next_at_percent
import nuvio.composeapp.generated.resources.smart_downloads_network
import nuvio.composeapp.generated.resources.smart_downloads_network_desc
import nuvio.composeapp.generated.resources.smart_downloads_network_mobile
import nuvio.composeapp.generated.resources.smart_downloads_network_wifi
import nuvio.composeapp.generated.resources.smart_downloads_episodes
import nuvio.composeapp.generated.resources.smart_downloads_episodes_desc
import nuvio.composeapp.generated.resources.smart_downloads_gb
import nuvio.composeapp.generated.resources.smart_downloads_no_limit
import nuvio.composeapp.generated.resources.smart_downloads_off
import nuvio.composeapp.generated.resources.smart_downloads_prefer
import nuvio.composeapp.generated.resources.smart_downloads_prefer_any
import nuvio.composeapp.generated.resources.smart_downloads_prefer_anime
import nuvio.composeapp.generated.resources.smart_downloads_prefer_anime_desc
import nuvio.composeapp.generated.resources.smart_downloads_prefer_desc
import nuvio.composeapp.generated.resources.smart_downloads_prefer_only
import nuvio.composeapp.generated.resources.smart_downloads_prefer_only_desc
import nuvio.composeapp.generated.resources.action_remove
import nuvio.composeapp.generated.resources.smart_downloads_remove
import nuvio.composeapp.generated.resources.smart_downloads_remove_all
import nuvio.composeapp.generated.resources.smart_downloads_remove_now
import nuvio.composeapp.generated.resources.smart_downloads_remove_now_title
import nuvio.composeapp.generated.resources.smart_downloads_remove_smart
import nuvio.composeapp.generated.resources.smart_downloads_remove_desc
import nuvio.composeapp.generated.resources.smart_downloads_size
import nuvio.composeapp.generated.resources.smart_downloads_size_desc
import nuvio.composeapp.generated.resources.smart_downloads_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Downloads (also the ⚙ on the Downloads page): every download choice in one place. Where films,
 * NuTube videos and songs save, their quality, Wi-Fi and keeping going with the app closed, Google Drive.
 */
internal fun LazyListScope.downloadsSettingsContent(isTablet: Boolean) {
    item(key = "downloads_where") {
        SettingsSection(title = stringResource(Res.string.dlp_where), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                val picker = rememberPlaylistDownloadFolderPicker(ProfileRepository.activeProfileId)
                if (picker != null) {
                    SettingsNavigationRow(
                        title = stringResource(Res.string.dlp_movies),
                        description = stringResource(Res.string.downloads_folder_desc),
                        isTablet = isTablet,
                        trailingContent = { DownloadSettingValue(picker.folder?.label ?: stringResource(Res.string.playlist_download_choose)) },
                        onClick = picker.choose,
                    )
                }
                MediaDownloads.whereRows?.let { rows ->
                    if (picker != null) SettingsGroupDivider(isTablet = isTablet)
                    rows(isTablet)
                }
            }
        }
    }
    MediaDownloads.qualityRows?.let { rows ->
        item(key = "downloads_quality") {
            val media by LiveTvPreferences.settings.collectAsStateWithLifecycle()
            if (!media.videosEnabled && !media.musicEnabled) return@item
            SettingsSection(title = stringResource(Res.string.dlp_quality), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) { rows(isTablet) }
            }
        }
    }
    MediaDownloads.whenRows?.let { rows ->
        item(key = "downloads_when") {
            SettingsSection(title = stringResource(Res.string.dlp_when), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) { rows(isTablet) }
            }
        }
    }
    item(key = "downloads_smart") {
        val smart by remember {
            DownloadsRepository.ensureLoaded()
            DownloadsRepository.smartSettings
        }.collectAsStateWithLifecycle()
        SettingsSection(title = stringResource(Res.string.smart_downloads_title), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                DownloadChoiceRow(
                    title = stringResource(Res.string.smart_downloads_episodes),
                    description = stringResource(Res.string.smart_downloads_episodes_desc),
                    choices = SmartEpisodeChoices.map { count ->
                        if (count == 0) stringResource(Res.string.smart_downloads_off)
                        else pluralStringResource(Res.plurals.downloads_episodes, count, count)
                    },
                    selected = SmartEpisodeChoices.indexOf(smart.episodes),
                    isTablet = isTablet,
                    onPick = { index -> DownloadsRepository.updateSmartSettings { it.copy(episodes = SmartEpisodeChoices[index]) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                DownloadChoiceRow(
                    title = stringResource(Res.string.smart_downloads_next_at),
                    description = stringResource(Res.string.smart_downloads_next_at_desc),
                    choices = SmartPercentChoices.map { percent ->
                        if (percent == 0) stringResource(Res.string.smart_downloads_off)
                        else stringResource(Res.string.smart_downloads_next_at_percent, "$percent%")
                    },
                    selected = SmartPercentChoices.indexOf(smart.nextAtPercent),
                    isTablet = isTablet,
                    onPick = { index -> DownloadsRepository.updateSmartSettings { it.copy(nextAtPercent = SmartPercentChoices[index]) } },
                )
                if (smart.isOn) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SmartSizeRow(smart, isTablet)
                    SettingsGroupDivider(isTablet = isTablet)
                    if (!isIos) {
                        DownloadChoiceRow(
                            title = stringResource(Res.string.smart_downloads_network),
                            description = stringResource(Res.string.smart_downloads_network_desc),
                            choices = listOf(
                                stringResource(Res.string.smart_downloads_network_wifi),
                                stringResource(Res.string.smart_downloads_network_mobile),
                            ),
                            selected = if (smart.mobileData) 1 else 0,
                            isTablet = isTablet,
                            onPick = { index -> DownloadsRepository.updateSmartSettings { it.copy(mobileData = index == 1) } },
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                    }
                    SmartPreferenceRows(smart, isTablet)
                    if (!isIos && smart.episodes > 0) {
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsSwitchRow(
                            title = stringResource(Res.string.smart_downloads_background),
                            description = stringResource(Res.string.smart_downloads_background_desc),
                            checked = smart.inBackground,
                            isTablet = isTablet,
                            onCheckedChange = { on -> DownloadsRepository.updateSmartSettings { it.copy(inBackground = on) } },
                        )
                    }
                }
                SettingsGroupDivider(isTablet = isTablet)
                RemoveWatchedRow(smart, isTablet)
            }
        }
    }
    item(key = "downloads_help") {
        val smart by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
        SettingsSection(title = stringResource(Res.string.download_help_title), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.download_switch_title),
                    description = stringResource(Res.string.download_switch_desc),
                    checked = smart.switchSources,
                    isTablet = isTablet,
                    onCheckedChange = { on -> DownloadsRepository.updateSmartSettings { it.copy(switchSources = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                DownloadChoiceRow(
                    title = stringResource(Res.string.download_limit_title),
                    description = stringResource(Res.string.download_limit_desc),
                    choices = StorageLimitChoices.map { gb ->
                        if (gb == 0) stringResource(Res.string.smart_downloads_no_limit) else stringResource(Res.string.smart_downloads_gb, gb)
                    },
                    selected = StorageLimitChoices.indexOf(smart.storageLimitGb),
                    isTablet = isTablet,
                    onPick = { index -> DownloadsRepository.updateSmartSettings { it.copy(storageLimitGb = StorageLimitChoices[index]) } },
                )
            }
        }
    }
    item(key = "downloads_button") {
        val live by LiveTvPreferences.settings.collectAsStateWithLifecycle()
        SettingsGroup(isTablet = isTablet) {
            SettingsSwitchRow(
                title = stringResource(Res.string.dlp_show_button),
                description = stringResource(Res.string.dlp_show_button_desc),
                checked = live.showDownloadButton,
                isTablet = isTablet,
                onCheckedChange = { on -> LiveTvPreferences.updateSettings { it.copy(showDownloadButton = on) } },
            )
        }
    }
    MediaDownloads.backupRows?.let { rows ->
        item(key = "downloads_backup") {
            val media by LiveTvPreferences.settings.collectAsStateWithLifecycle()
            if (!media.musicEnabled) return@item
            SettingsSection(title = stringResource(Res.string.dlp_backup), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) { rows(isTablet) }
            }
        }
    }
}

private val StorageLimitChoices = listOf(0, 10, 20, 30, 40, 60, 80, 100, 150, 200)

/** Remove after watching: off, what Smart downloads saved, or every download. Asks first when that removes something now. */
@Composable
private fun RemoveWatchedRow(smart: SmartDownloadSettings, isTablet: Boolean) {
    var asking by remember { mutableStateOf<SmartDownloadSettings?>(null) }
    fun choose(index: Int, from: SmartDownloadSettings) = from.copy(removeWatched = index > 0, removeAllWatched = index == 2)
    DownloadChoiceRow(
        title = stringResource(Res.string.smart_downloads_remove),
        description = stringResource(Res.string.smart_downloads_remove_desc),
        choices = listOf(
            stringResource(Res.string.smart_downloads_off),
            stringResource(Res.string.smart_downloads_remove_smart),
            stringResource(Res.string.smart_downloads_remove_all),
        ),
        selected = if (!smart.removeWatched) 0 else if (smart.removeAllWatched) 2 else 1,
        isTablet = isTablet,
        onPick = { index ->
            val chosen = choose(index, smart)
            if (SmartDownloads.watchedDownloads(chosen).isEmpty()) DownloadsRepository.updateSmartSettings { choose(index, it) }
            else asking = chosen
        },
    )
    asking?.let { chosen ->
        val items = SmartDownloads.watchedDownloads(chosen)
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(Res.string.smart_downloads_remove_now_title)) },
            text = {
                Text(stringResource(Res.string.smart_downloads_remove_now, items.size, formatBytes(items.sumOf { it.sizeOnDiskBytes })))
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    DownloadsRepository.updateSmartSettings {
                        it.copy(removeWatched = chosen.removeWatched, removeAllWatched = chosen.removeAllWatched)
                    }
                }) { Text(stringResource(Res.string.action_remove)) }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
}

@Composable
private fun SmartSizeRow(smart: SmartDownloadSettings, isTablet: Boolean) {
    DownloadChoiceRow(
        title = stringResource(Res.string.smart_downloads_size),
        description = stringResource(Res.string.smart_downloads_size_desc),
        choices = SmartSizeChoices.map { gb ->
            if (gb == 0) stringResource(Res.string.smart_downloads_no_limit)
            else stringResource(Res.string.smart_downloads_gb, gb)
        },
        selected = SmartSizeChoices.indexOf(smart.maxGb),
        isTablet = isTablet,
        onPick = { index -> DownloadsRepository.updateSmartSettings { it.copy(maxGb = SmartSizeChoices[index]) } },
    )
}

/** How many downloads may run at once: 1 to 10, and at the end of the slider no limit (0). */
@Composable
internal fun ActiveDownloadsRow(limit: Int, isTablet: Boolean, onChange: (Int) -> Unit) {
    val none = MAX_ACTIVE_DOWNLOADS + 1
    SettingsSliderRow(
        title = stringResource(Res.string.active_downloads_title),
        value = if (limit == 0) none else limit,
        valueText = { if (it == none) stringResource(Res.string.smart_downloads_no_limit) else it.toString() },
        valueRange = 1..none,
        step = 1,
        isTablet = isTablet,
        onValueChange = { onChange(if (it == none) 0 else it) },
    )
    Text(
        text = stringResource(Res.string.active_downloads_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.nuvio.colors.textSecondary,
        modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp).padding(bottom = 12.dp),
    )
}

/** What "Pick best sources" goes by. The choices are those of Smart downloads. */
@Composable
internal fun BestSourceDialog(onDismiss: () -> Unit) {
    val smart by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.auto_source_choices)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(Res.string.auto_source_choices_desc))
                SmartPreferenceRows(smart, isTablet = false)
                SettingsGroupDivider(isTablet = false)
                SmartSizeRow(smart, isTablet = false)
                SettingsGroupDivider(isTablet = false)
                SettingsSwitchRow(
                    title = stringResource(Res.string.auto_source_tap),
                    description = stringResource(Res.string.auto_source_tap_desc),
                    checked = smart.pickOnTap,
                    isTablet = false,
                    onCheckedChange = { on -> DownloadsRepository.updateSmartSettings { it.copy(pickOnTap = on) } },
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_done)) } },
    )
}

/** Which sources Smart downloads tries first: the options of a source list's Filters, kept for next time. */
@Composable
private fun SmartPreferenceRows(smart: SmartDownloadSettings, isTablet: Boolean) {
    var choosing by remember { mutableStateOf(false) }
    val preferred = smart.preferredTags
    val names = preferred.flatMap { (group, options) -> options.map { streamFilterLabel(group, it) } }
    SettingsNavigationRow(
        title = stringResource(Res.string.smart_downloads_prefer),
        description = if (names.isEmpty()) stringResource(Res.string.smart_downloads_prefer_desc) else names.joinToString(" · "),
        isTablet = isTablet,
        trailingContent = {
            DownloadSettingValue(if (names.isEmpty()) stringResource(Res.string.smart_downloads_prefer_any) else names.size.toString())
        },
        onClick = { choosing = true },
    )
    if (names.isNotEmpty()) {
        SettingsGroupDivider(isTablet = isTablet)
        SettingsSwitchRow(
            title = stringResource(Res.string.smart_downloads_prefer_anime),
            description = stringResource(Res.string.smart_downloads_prefer_anime_desc),
            checked = smart.preferForAnimeOnly,
            isTablet = isTablet,
            onCheckedChange = { on -> DownloadsRepository.updateSmartSettings { it.copy(preferForAnimeOnly = on) } },
        )
        SettingsGroupDivider(isTablet = isTablet)
        SettingsSwitchRow(
            title = stringResource(Res.string.smart_downloads_prefer_only),
            description = stringResource(Res.string.smart_downloads_prefer_only_desc),
            checked = smart.onlyPreferred,
            isTablet = isTablet,
            onCheckedChange = { on -> DownloadsRepository.updateSmartSettings { it.copy(onlyPreferred = on) } },
        )
    }
    if (choosing) StreamPreferenceSheet(
        picked = preferred,
        onToggle = { group, option -> DownloadsRepository.updateSmartSettings { it.togglePreferred(group, option) } },
        onClear = { DownloadsRepository.updateSmartSettings { it.copy(prefer = emptyMap()) } },
        onDismiss = { choosing = false },
    )
}

private val SmartEpisodeChoices = listOf(0, 1, 2, 3, 5)
private val SmartPercentChoices = listOf(0, 10, 25, 50, 75, 90)
private val SmartSizeChoices = listOf(1, 2, 4, 8, 15, 0)

/** Settings › Downloads on its own, from the ⚙ on the Downloads page. */
@Composable
internal fun DownloadsSettingsScreen(onBack: () -> Unit) {
    NuvioScreen(titleAddsStatusBar = true) {
        stickyHeader {
            NuvioScreenHeader(
                title = stringResource(Res.string.compose_settings_root_downloads_title),
                onBack = onBack,
            )
        }
        downloadsSettingsContent(isTablet = false)
    }
}

/** The value shown at the end of a Settings › Downloads row ("Same as movies", "High · 320 kbps"). */
@Composable
internal fun DownloadSettingValue(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.nuvio.colors.accent,
        // A long folder name goes on below instead of squeezing what the row says.
        textAlign = TextAlign.End,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 8.dp).widthIn(max = 156.dp),
    )
}

/** A Settings › Downloads row that picks one of a few choices in a small dialog. */
@Composable
internal fun DownloadChoiceRow(
    title: String,
    description: String?,
    choices: List<String>,
    selected: Int,
    isTablet: Boolean,
    onPick: (Int) -> Unit,
) {
    var showing by remember { mutableStateOf(false) }
    SettingsNavigationRow(
        title = title,
        description = description,
        isTablet = isTablet,
        trailingContent = { DownloadSettingValue(choices.getOrNull(selected).orEmpty()) },
        onClick = { showing = true },
    )
    if (showing) AlertDialog(
        onDismissRequest = { showing = false },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEachIndexed { index, label ->
                    Row(
                        Modifier.fillMaxWidth().clickable { showing = false; onPick(index) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = index == selected, onClick = { showing = false; onPick(index) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { showing = false }) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
