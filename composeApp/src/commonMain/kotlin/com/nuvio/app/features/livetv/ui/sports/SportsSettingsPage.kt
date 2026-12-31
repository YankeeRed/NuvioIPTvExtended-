package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogOption
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.sports.ChannelRegions
import com.nuvio.app.features.livetv.sports.SportsAutoplay
import com.nuvio.app.features.livetv.sports.SportsAutoplayMode
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.SportsScoreDelay
import com.nuvio.app.features.livetv.sports.probe.sportsProbeSupported
import com.nuvio.app.features.livetv.ui.ChoiceDialog
import com.nuvio.app.features.settings.LocalTicketSettings
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.features.settings.SettingsSwitchRow
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.livetv_goal_popups
import nuvio.composeapp.generated.resources.livetv_goal_popups_description
import nuvio.composeapp.generated.resources.livetv_sports_automatic_region
import nuvio.composeapp.generated.resources.livetv_sports_autoplay
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_check
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_check_hint
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_hint
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_immediate
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_immediate_hint
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_limit
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_limit_hint
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_off
import nuvio.composeapp.generated.resources.livetv_sports_autoplay_off_hint
import nuvio.composeapp.generated.resources.livetv_sports_best_channel_first
import nuvio.composeapp.generated.resources.livetv_sports_best_channel_first_description
import nuvio.composeapp.generated.resources.livetv_sports_channels_from
import nuvio.composeapp.generated.resources.livetv_sports_clear_fixes
import nuvio.composeapp.generated.resources.livetv_sports_clear_fixes_description
import nuvio.composeapp.generated.resources.livetv_sports_edit_league_list
import nuvio.composeapp.generated.resources.livetv_sports_hide_scores
import nuvio.composeapp.generated.resources.livetv_sports_hide_scores_description
import nuvio.composeapp.generated.resources.livetv_sports_include_hidden_groups
import nuvio.composeapp.generated.resources.livetv_sports_include_hidden_groups_description
import nuvio.composeapp.generated.resources.livetv_sports_only_my_channels
import nuvio.composeapp.generated.resources.livetv_sports_only_my_channels_description
import nuvio.composeapp.generated.resources.livetv_sports_region
import nuvio.composeapp.generated.resources.livetv_sports_score_chip
import nuvio.composeapp.generated.resources.livetv_sports_score_chip_description
import nuvio.composeapp.generated.resources.livetv_sports_score_delay
import nuvio.composeapp.generated.resources.livetv_sports_score_delay_description
import nuvio.composeapp.generated.resources.livetv_sports_score_delay_minutes
import nuvio.composeapp.generated.resources.livetv_sports_score_delay_off
import nuvio.composeapp.generated.resources.livetv_sports_score_delay_one_minute
import nuvio.composeapp.generated.resources.livetv_sports_score_delay_seconds
import nuvio.composeapp.generated.resources.livetv_sports_settings
import nuvio.composeapp.generated.resources.livetv_sports_show
import nuvio.composeapp.generated.resources.livetv_sports_show_condensed
import nuvio.composeapp.generated.resources.livetv_sports_show_condensed_description
import nuvio.composeapp.generated.resources.livetv_sports_show_description
import nuvio.composeapp.generated.resources.livetv_sports_show_highlights
import nuvio.composeapp.generated.resources.livetv_sports_show_highlights_description
import nuvio.composeapp.generated.resources.mobile_card_design
import nuvio.composeapp.generated.resources.mobile_card_design_desc
import nuvio.composeapp.generated.resources.sports_channel_checks
import nuvio.composeapp.generated.resources.sports_channel_checks_description
import nuvio.composeapp.generated.resources.sports_channel_checks_idle
import nuvio.composeapp.generated.resources.sports_channel_checks_idle_description
import nuvio.composeapp.generated.resources.sports_channel_checks_off
import nuvio.composeapp.generated.resources.sports_channel_checks_off_description
import nuvio.composeapp.generated.resources.sports_channel_checks_preview
import nuvio.composeapp.generated.resources.sports_channel_checks_preview_description
import nuvio.composeapp.generated.resources.sports_channels_from_desc
import nuvio.composeapp.generated.resources.sports_fixes_cleared
import nuvio.composeapp.generated.resources.sports_leagues_desc
import nuvio.composeapp.generated.resources.sports_region_desc
import nuvio.composeapp.generated.resources.sports_section_channels
import nuvio.composeapp.generated.resources.sports_section_games
import nuvio.composeapp.generated.resources.sports_section_looks
import nuvio.composeapp.generated.resources.sports_section_menu
import nuvio.composeapp.generated.resources.sports_section_scores
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Settings › Sports. */
internal fun LazyListScope.sportsSettingsContent(isTablet: Boolean) {
    item(key = "sports_settings") { SportsSettingsBody(isTablet) }
}

/** The same settings from the gear in Sports, over the page, so closing them leaves you where you were. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SportsSettingsSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val ticketLook = LocalTicketLook.current
        if (ticketLook) TicketHeading(stringResource(Res.string.livetv_sports_settings), Modifier.padding(horizontal = NuvioTokens.Space.s16, vertical = NuvioTokens.Space.s8), 29.sp)
        else Text(
            stringResource(Res.string.livetv_sports_settings),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.nuvio.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = NuvioTokens.Space.s16, vertical = NuvioTokens.Space.s8),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = NuvioTokens.Space.s12).padding(bottom = NuvioTokens.Space.s16)) {
            CompositionLocalProvider(LocalTicketSettings provides ticketLook) { SportsSettingsBody(isTablet = false, inSports = true) }
        }
    }
}

private enum class SportsChoice { LEAGUES, ALERTS, REGION, CHANNELS_FROM, CARD_DESIGN, SCORE_DELAY, CHANNEL_CHECKS, AUTOPLAY, AUTOPLAY_CHECKS }

/** Every Sports setting. [inSports]: opened inside Sports, without the switch that takes Sports out of the menu. */
@Composable
internal fun SportsSettingsBody(isTablet: Boolean, inSports: Boolean = false) {
    val sports by SportsRepository.settings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<SportsChoice?>(null) }
    val cleared = stringResource(Res.string.sports_fixes_cleared)
    Column(verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s18)) {
        SettingsSection(title = stringResource(Res.string.sports_section_games), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.livetv_sports_edit_league_list),
                    description = stringResource(Res.string.sports_leagues_desc),
                    isTablet = isTablet,
                    onClick = { open = SportsChoice.LEAGUES },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.livetv_sports_region),
                    description = stringResource(Res.string.sports_region_desc),
                    isTablet = isTablet,
                    trailingContent = { ValueLabel(stringResource(SportsCatalog.regionName(SportsCatalog.regionOf(sports)))) },
                    onClick = { open = SportsChoice.REGION },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_only_my_channels),
                    description = stringResource(Res.string.livetv_sports_only_my_channels_description),
                    checked = sports.onlyOnMyChannels,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(onlyOnMyChannels = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.livetv_sports_autoplay),
                    description = stringResource(Res.string.livetv_sports_autoplay_hint),
                    isTablet = isTablet,
                    trailingContent = { ValueLabel(stringResource(sports.gameAutoplay.titleResource())) },
                    onClick = { open = SportsChoice.AUTOPLAY },
                )
                if (sports.gameAutoplay == SportsAutoplayMode.CHECK) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.livetv_sports_autoplay_limit),
                        description = stringResource(Res.string.livetv_sports_autoplay_limit_hint),
                        isTablet = isTablet,
                        trailingContent = { ValueLabel(sports.gameAutoplayChecks.toString()) },
                        onClick = { open = SportsChoice.AUTOPLAY_CHECKS },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                GameAlertsRow(isTablet = isTablet, onClick = { open = SportsChoice.ALERTS })
            }
        }
        SettingsSection(title = stringResource(Res.string.sports_section_scores), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_hide_scores),
                    description = stringResource(Res.string.livetv_sports_hide_scores_description),
                    checked = sports.hideScores,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(hideScores = on) } },
                )
                if (!sports.hideScores) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.livetv_sports_score_delay),
                        description = stringResource(Res.string.livetv_sports_score_delay_description),
                        isTablet = isTablet,
                        trailingContent = { ValueLabel(scoreDelayLabel(sports.scoreDelaySeconds)) },
                        onClick = { open = SportsChoice.SCORE_DELAY },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.livetv_goal_popups),
                        description = stringResource(Res.string.livetv_goal_popups_description),
                        checked = sports.goalPopups,
                        isTablet = isTablet,
                        onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(goalPopups = on) } },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_score_chip),
                    description = stringResource(Res.string.livetv_sports_score_chip_description),
                    checked = sports.scoreOnInfoBar,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(scoreOnInfoBar = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = "Game corner card",
                    description = "Show the current game when Live TV controls are open.",
                    checked = sports.cornerCard != false,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(cornerCard = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = "Pinned scores",
                    description = "Pin up to three live games from their game pages during playback.",
                    checked = sports.pinnedScores != false,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(pinnedScores = on) } },
                )
            }
        }
        SettingsSection(title = stringResource(Res.string.sports_section_channels), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_best_channel_first),
                    description = stringResource(Res.string.livetv_sports_best_channel_first_description),
                    checked = sports.bestChannelFirst,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(bestChannelFirst = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.livetv_sports_channels_from),
                    description = stringResource(Res.string.sports_channels_from_desc),
                    isTablet = isTablet,
                    trailingContent = { ValueLabel(stringResource(ChannelRegions.name(sports.channelRegion))) },
                    onClick = { open = SportsChoice.CHANNELS_FROM },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SportsPreferredGroupsRow(settings = sports, isTablet = isTablet)
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_include_hidden_groups),
                    description = stringResource(Res.string.livetv_sports_include_hidden_groups_description),
                    checked = sports.includeHiddenGroups,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(includeHiddenGroups = on) } },
                )
                if (sportsProbeSupported) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.sports_channel_checks),
                        description = stringResource(Res.string.sports_channel_checks_description),
                        isTablet = isTablet,
                        trailingContent = { ValueLabel(stringResource(sportsChannelCheckMode(sports.autoCheckChannels, sports.checkChannelsDuringPlayback).label)) },
                        onClick = { open = SportsChoice.CHANNEL_CHECKS },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.livetv_sports_clear_fixes),
                    description = stringResource(Res.string.livetv_sports_clear_fixes_description),
                    isTablet = isTablet,
                    onClick = { SportsRepository.clearFixes(); NuvioToastController.show(cleared) },
                )
            }
        }
        SettingsSection(title = stringResource(Res.string.sports_section_looks), isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.mobile_card_design),
                    description = stringResource(Res.string.mobile_card_design_desc),
                    isTablet = isTablet,
                    trailingContent = { ValueLabel(sports.cardDesign.replaceFirstChar { it.uppercase() }) },
                    onClick = { open = SportsChoice.CARD_DESIGN },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_show_highlights),
                    description = stringResource(Res.string.livetv_sports_show_highlights_description),
                    checked = sports.showHighlights,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(showHighlights = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.livetv_sports_show_condensed),
                    description = stringResource(Res.string.livetv_sports_show_condensed_description),
                    checked = sports.showCondensed,
                    isTablet = isTablet,
                    onCheckedChange = { on -> SportsRepository.updateSettings { it.copy(showCondensed = on) } },
                )
            }
        }
        if (!inSports) {
            SettingsSection(title = stringResource(Res.string.sports_section_menu), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.livetv_sports_show),
                        description = stringResource(Res.string.livetv_sports_show_description),
                        checked = sports.showInSidebar,
                        isTablet = isTablet,
                        onCheckedChange = { on -> SportsRepository.setShowInSidebar(on) },
                    )
                }
            }
        }
    }
    val close = { open = null }
    when (open) {
        null -> Unit
        SportsChoice.LEAGUES -> LeaguesSheet(onDismiss = close)
        SportsChoice.ALERTS -> GameAlertsSheet(onDismiss = close)
        SportsChoice.REGION -> ChoiceDialog(
            title = stringResource(Res.string.livetv_sports_region),
            options = listOf("" to stringResource(Res.string.livetv_sports_automatic_region, stringResource(SportsCatalog.regionName(SportsCatalog.deviceRegion())))) +
                SportsCatalog.regions.map { (code, name) -> code to stringResource(name) },
            selected = sports.region,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(region = v) } }
        SportsChoice.CHANNELS_FROM -> ChoiceDialog(
            title = stringResource(Res.string.livetv_sports_channels_from),
            options = ChannelRegions.all.map { (code, name) -> code to stringResource(name) },
            selected = sports.channelRegion,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(channelRegion = v) } }
        SportsChoice.CARD_DESIGN -> ChoiceDialog(
            title = stringResource(Res.string.mobile_card_design),
            options = listOf("gradient", "split", "ghost", "studio").map { key -> key to key.replaceFirstChar { it.uppercase() } },
            selected = sports.cardDesign,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(cardDesign = v) } }
        SportsChoice.SCORE_DELAY -> ChoiceDialog(
            title = stringResource(Res.string.livetv_sports_score_delay),
            options = SportsScoreDelay.CHOICES.map { it to scoreDelayLabel(it) },
            selected = sports.scoreDelaySeconds,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(scoreDelaySeconds = v) } }
        SportsChoice.CHANNEL_CHECKS -> SportsChannelChecksDialog(
            selected = sportsChannelCheckMode(sports.autoCheckChannels, sports.checkChannelsDuringPlayback),
            onDismiss = close,
        )
        SportsChoice.AUTOPLAY -> ChoiceDialog(
            title = stringResource(Res.string.livetv_sports_autoplay),
            options = SportsAutoplayMode.entries.map { it to stringResource(it.titleResource()) + " · " + stringResource(it.hintResource()) },
            selected = sports.gameAutoplay,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(gameAutoplayChoice = v) } }
        SportsChoice.AUTOPLAY_CHECKS -> ChoiceDialog(
            title = stringResource(Res.string.livetv_sports_autoplay_limit),
            options = SportsAutoplay.checkChoices.map { it to it.toString() },
            selected = sports.gameAutoplayChecks,
            onDismiss = close,
        ) { v -> SportsRepository.updateSettings { it.copy(gameAutoplayChecks = v) } }
    }
}

@Composable
private fun ValueLabel(text: String) {
    if (LocalTicketSettings.current) {
        TicketTitle(text.uppercase(), 19.sp, color = MaterialTheme.nuvio.colors.accent)
        return
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.nuvio.colors.accent)
}

private enum class SportsChannelCheckMode(val label: StringResource, val description: StringResource) {
    OFF(Res.string.sports_channel_checks_off, Res.string.sports_channel_checks_off_description),
    IDLE(Res.string.sports_channel_checks_idle, Res.string.sports_channel_checks_idle_description),
    WITH_PREVIEW(Res.string.sports_channel_checks_preview, Res.string.sports_channel_checks_preview_description),
}

private fun sportsChannelCheckMode(enabled: Boolean, withPreview: Boolean): SportsChannelCheckMode = when {
    !enabled -> SportsChannelCheckMode.OFF
    withPreview -> SportsChannelCheckMode.WITH_PREVIEW
    else -> SportsChannelCheckMode.IDLE
}

@Composable
private fun SportsChannelChecksDialog(selected: SportsChannelCheckMode, onDismiss: () -> Unit) {
    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sports_channel_checks),
        message = stringResource(Res.string.sports_channel_checks_description),
    ) {
        SportsChannelCheckMode.entries.forEach { mode ->
            DialogOption(
                text = stringResource(mode.label),
                description = stringResource(mode.description),
                selected = mode == selected,
                onClick = {
                    SportsRepository.updateSettings {
                        it.copy(
                            autoCheckChannels = mode != SportsChannelCheckMode.OFF,
                            checkChannelsDuringPlayback = mode == SportsChannelCheckMode.WITH_PREVIEW,
                        )
                    }
                    onDismiss()
                },
            )
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_cancel), onClick = onDismiss) }
    }
}

@Composable
private fun scoreDelayLabel(seconds: Int): String = when {
    seconds <= 0 -> stringResource(Res.string.livetv_sports_score_delay_off)
    seconds < 60 -> stringResource(Res.string.livetv_sports_score_delay_seconds, seconds)
    seconds == 60 -> stringResource(Res.string.livetv_sports_score_delay_one_minute)
    else -> stringResource(Res.string.livetv_sports_score_delay_minutes, seconds / 60)
}

private fun SportsAutoplayMode.titleResource(): StringResource = when (this) {
    SportsAutoplayMode.OFF -> Res.string.livetv_sports_autoplay_off
    SportsAutoplayMode.IMMEDIATE -> Res.string.livetv_sports_autoplay_immediate
    SportsAutoplayMode.CHECK -> Res.string.livetv_sports_autoplay_check
}

private fun SportsAutoplayMode.hintResource(): StringResource = when (this) {
    SportsAutoplayMode.OFF -> Res.string.livetv_sports_autoplay_off_hint
    SportsAutoplayMode.IMMEDIATE -> Res.string.livetv_sports_autoplay_immediate_hint
    SportsAutoplayMode.CHECK -> Res.string.livetv_sports_autoplay_check_hint
}
