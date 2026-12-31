package com.nuvio.app.features.livetv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioDropdownOption
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.SlantedShape
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketFilterChip
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.partsTicket
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.home.ticket.ticketMinutes
import com.nuvio.app.features.library.TicketFilter
import com.nuvio.app.features.library.TicketFilterSheet
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.data.NowNext
import com.nuvio.app.features.livetv.model.ChannelGroup
import com.nuvio.app.features.livetv.model.GuideCoverageFilter
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.livetv.model.LiveTvSettings
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.player.languageLabelResForCode
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_done
import nuvio.composeapp.generated.resources.downloads_locked
import nuvio.composeapp.generated.resources.livetv_group_channels
import nuvio.composeapp.generated.resources.livetv_group_one_channel
import nuvio.composeapp.generated.resources.livetv_guide_filter_all_languages
import nuvio.composeapp.generated.resources.livetv_guide_filter_all_listings
import nuvio.composeapp.generated.resources.livetv_guide_filter_coverage
import nuvio.composeapp.generated.resources.livetv_guide_filter_has_listings
import nuvio.composeapp.generated.resources.livetv_guide_filter_include_unknown
import nuvio.composeapp.generated.resources.livetv_guide_filter_language
import nuvio.composeapp.generated.resources.livetv_guide_filter_loading_languages
import nuvio.composeapp.generated.resources.livetv_guide_filter_no_listings
import nuvio.composeapp.generated.resources.livetv_guide_filter_placeholder
import nuvio.composeapp.generated.resources.livetv_ui_all_playlists
import nuvio.composeapp.generated.resources.livetv_ui_mv_add_channel
import nuvio.composeapp.generated.resources.livetv_ui_mv_audio_selected
import nuvio.composeapp.generated.resources.livetv_ui_mv_pane_n
import nuvio.composeapp.generated.resources.livetv_ui_pick_favorites
import nuvio.composeapp.generated.resources.ticket_channels
import nuvio.composeapp.generated.resources.ticket_known_language
import nuvio.composeapp.generated.resources.ticket_left
import nuvio.composeapp.generated.resources.ticket_playlist
import nuvio.composeapp.generated.resources.ticket_playlist_hold
import nuvio.composeapp.generated.resources.ticket_playlists
import nuvio.composeapp.generated.resources.ticket_show_channels
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// ---- The top of Live TV ----

/** The pages and buttons of Live TV, each on its own part of a ticket. */
@Composable
internal fun LiveActionsTicket(actions: List<LiveAction>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val rows = if (actions.size <= 5) listOf(actions) else actions.chunked((actions.size + 1) / 2)
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(66.dp * scale).partsTicket(List(row.size) { 1f / row.size })) {
                row.forEach { action ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = action.onClick).padding(horizontal = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(action.icon, action.label, Modifier.size(22.dp), tint = if (action.alert) colors.danger else colors.accent)
                        TicketTitle(action.name, if (row.size > 4) 15.sp else 17.sp)
                    }
                }
            }
        }
    }
}

internal class LiveAction(val icon: ImageVector, val label: String, val name: String, val alert: Boolean, val onClick: () -> Unit)

/** "58 groups" as a number with its word, for a stub. */
@Composable
private fun CountOnStub(text: String, size: TextUnit, color: Color = MaterialTheme.nuvio.colors.textPrimary) {
    val number = text.substringBefore(' ')
    if (number.firstOrNull()?.isDigit() == true && ' ' in text) StubNumber(number, text.substringAfter(' '), size, color)
    else StubLine(text, color, maxLines = 2)
}

/** Which playlist is shown. A tap lists them all. */
@Composable
internal fun PlaylistTicket(name: String, detail: String, onOpen: () -> Unit, onRename: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 56.dp * scale, stubWidth = 88.dp, modifier = Modifier.fillMaxWidth(), onClick = onOpen, onLongClick = onRename,
        stub = { Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { CountOnStub(detail, 23.sp) } },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.ticket_playlist), style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1)
                TicketTitle(name, 22.sp)
            }
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), tint = colors.textMuted)
        }
    }
}

/** All playlists at once. Holding one gives it another name. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlaylistSheet(
    choices: List<PlaylistChoice>,
    selectedId: String?,
    hidden: List<HiddenPlaylist>,
    onSelect: (String?) -> Unit,
    onRename: ((PlaylistChoice) -> Unit)?,
    onOpenHidden: ((HiddenPlaylist) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun pick(action: () -> Unit) {
        action()
        scope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) }
    }
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = nuvioSafeBottomPadding(16.dp))) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(stringResource(Res.string.ticket_playlists), 29.sp, Modifier.weight(1f))
                Text(choices.size.toString(), style = MaterialTheme.typography.labelLarge, color = colors.accent)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TicketChip(stringResource(Res.string.livetv_ui_all_playlists), choices.none { it.id == selectedId }) { pick { onSelect(null) } }
                choices.forEach { choice ->
                    // Renaming puts its own window in the place of this one.
                    TicketChip(choice.name, choice.id == selectedId, onLongClick = onRename?.let { rename -> { onDismiss(); rename(choice) } }) { pick { onSelect(choice.id) } }
                }
            }
            hidden.forEach { playlist -> HiddenPlaylistItem(playlist, onClick = onOpenHidden?.let { open -> { onDismiss(); open(playlist) } }) }
            if (onRename != null && choices.isNotEmpty()) Text(
                stringResource(Res.string.ticket_playlist_hold), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = colors.textMuted,
            )
        }
    }
}

// ---- Groups and channels ----

/** A group with a peek at its channels. Its stub counts them and says if it's open. */
@Composable
internal fun GroupTicket(
    group: ChannelGroup,
    channels: List<LiveChannel>,
    open: Boolean,
    playlistTag: String?,
    onPickFavorites: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val settings by LiveTvPreferences.settings.collectAsStateWithLifecycle()
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val arrow by animateFloatAsState(if (open) 180f else 0f)
    val logos = if (settings.phoneChannelLogos && !group.locked) channels.asSequence().filter { !it.logo.isNullOrBlank() }.take(4).toList() else emptyList()
    val color = if (open) colors.accent else colors.textPrimary
    TicketFrame(
        width = Dp.Unspecified, height = (if (logos.isEmpty()) 64.dp else 82.dp) * scale, stubWidth = 82.dp, modifier = Modifier.fillMaxWidth(), onClick = onToggle, onLongClick = onLongClick,
        stub = {
            if (group.locked) Icon(Icons.Filled.Lock, stringResource(Res.string.downloads_locked), Modifier.size(24.dp), tint = colors.textMuted)
            else Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (settings.showGroupCounts) CountOnStub(
                    if (group.count == 1) stringResource(Res.string.livetv_group_one_channel) else stringResource(Res.string.livetv_group_channels, group.count), 26.sp, color,
                )
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp).rotate(arrow), tint = if (open) colors.accent else colors.textMuted)
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Without a peek at the channels, the picture of what the group is about helps to find it.
                    if (logos.isEmpty() && settings.groupIcons && !group.locked) Icon(groupIcon(group), null, Modifier.size(20.dp), tint = colors.accent)
                    TicketTitle(group.title, 24.sp, Modifier.weight(1f, fill = false).padding(top = 2.dp), color)
                    if (group.favorite) Icon(Icons.Filled.Star, null, Modifier.size(16.dp), tint = colors.accent)
                    if (playlistTag != null) Text(
                        playlistTag, Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (logos.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    logos.forEach { ChannelLogo(it, width = 40.dp, height = 28.dp, inset = 2.dp, radius = 3.dp) }
                }
            }
            if (!group.locked && onPickFavorites != null) Icon(
                Icons.Filled.StarBorder, stringResource(Res.string.livetv_ui_pick_favorites),
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onPickFavorites).padding(11.dp), tint = colors.textMuted,
            )
        }
    }
}

/** The open group's name while its channels scroll. A tap closes it. */
@Composable
internal fun PinnedGroupTicket(group: ChannelGroup, onClose: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard).clickable(role = Role.Button, onClick = onClose).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TicketTitle(group.title, 21.sp, Modifier.weight(1f), colors.accent)
        Icon(Icons.Rounded.KeyboardArrowUp, null, Modifier.size(20.dp), tint = colors.accent)
    }
}

/** A channel and what is on. Its stub has the score of the game it shows, the time left, or its number. */
@Composable
internal fun ChannelTicket(
    channel: LiveChannel,
    nowNext: NowNext?,
    nowMs: Long,
    isFavorite: Boolean,
    game: SportsEvent?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    val settings by LiveTvPreferences.settings.collectAsStateWithLifecycle()
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val showLogo = settings.phoneChannelLogos
    val showName = settings.phoneChannelNames
    val current = nowNext?.now
    val minutes = current?.let { ((it.stopMs - nowMs + 59_999L) / 60_000L).toInt() }?.takeIf { it > 0 }
    val numberOnStub = settings.phoneChannelNumbers && minutes == null && game == null
    val sides = game?.ordered(SportsCatalog.league(game.leagueId)?.sport ?: Sport.OTHER)
    TicketFrame(
        width = Dp.Unspecified, height = (if (settings.twoLineChannelNames && showName) 98.dp else 80.dp) * scale, stubWidth = 78.dp,
        modifier = modifier.fillMaxWidth(), onClick = onClick, onLongClick = onLongClick,
        stub = {
            Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    sides != null -> {
                        TicketTitle(sides.joinToString("–") { it.score?.toString().orEmpty() }, 23.sp, color = colors.accent)
                        game.status?.let { StubLine(it, colors.accent, maxLines = 2) }
                    }
                    minutes != null -> StubNumber(ticketMinutes(minutes), stringResource(Res.string.ticket_left), if (minutes < 60) 27.sp else 21.sp)
                    else -> {
                        if (numberOnStub) TicketTitle(channel.number.toString(), 27.sp)
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(if (numberOnStub) 22.dp else 32.dp), tint = colors.accent)
                    }
                }
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (showLogo) Box(Modifier.width(if (showName) 78.dp else 104.dp).fillMaxHeight().background(colors.textPrimary.copy(alpha = 0.05f)), Alignment.Center) {
                ChannelLogo(channel, width = if (showName) 66.dp else 92.dp, height = 48.dp, inset = 0.dp, radius = 0.dp, background = Color.Transparent)
                if (isFavorite) Icon(Icons.Filled.Star, null, Modifier.align(Alignment.TopStart).padding(5.dp).size(15.dp), tint = colors.accent)
            }
            Column(Modifier.weight(1f).padding(start = if (showLogo) 12.dp else 16.dp, end = 11.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val numberInLine = settings.phoneChannelNumbers && !numberOnStub
                if (showName || numberInLine || (isFavorite && !showLogo)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (numberInLine) Text(channel.number.toString(), style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1)
                    if (showName) Text(
                        channel.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary,
                        maxLines = if (settings.twoLineChannelNames) 2 else 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (isFavorite && !showLogo) Icon(Icons.Filled.Star, null, Modifier.size(15.dp), tint = colors.accent)
                }
                if (current != null) Text(
                    (if (settings.showProgramTimes) formatClock(current.startMs) + " – " + formatClock(current.stopMs) + "  " else "") +
                        localizedGuideTitle(current.title) + (current.episode?.takeIf { settings.showEpisodeNumbers }?.let { "  ·  $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val next = nowNext?.next
                val under = when {
                    sides != null -> sides.joinToString(" – ") { it.team.abbr.ifBlank { it.team.name } }
                    current == null -> if (showName) channel.group else channel.name
                    next != null -> formatClock(next.startMs) + "  " + localizedGuideTitle(next.title)
                    else -> null
                }
                if (under != null) Text(
                    under, style = MaterialTheme.typography.bodySmall, color = if (sides != null) colors.accent else colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (current != null) TicketProgress(current.progress(nowMs), Modifier.align(Alignment.BottomStart))
    }
}

// ---- The guide ----

/** The guide's buttons. A number says how many filters are on. */
@Composable
internal fun GuideHeaderButton(icon: ImageVector, description: String, onClick: () -> Unit, on: Int = 0) {
    val colors = MaterialTheme.nuvio.colors
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, description, Modifier.size(24.dp), tint = if (on > 0) colors.accent else colors.textPrimary)
        if (on > 0) Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(17.dp).clip(CircleShape).background(colors.accent), Alignment.Center) {
            Text(on.toString(), fontSize = 11.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
        }
    }
}

/** The filters that are on, each a tap from being off, and how many channels are left. */
@Composable
internal fun GuideFiltersLine(selection: GuideFilterSelection, count: Int?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            selection.language?.let { code ->
                TicketFilterChip(languageLabelResForCode(code)?.let { stringResource(it) } ?: code) { LiveTvGuideFilters.apply(selection.copy(language = null)) }
            }
            if (!selection.includeUnknown) TicketFilterChip(stringResource(Res.string.ticket_known_language)) { LiveTvGuideFilters.apply(selection.copy(includeUnknown = true)) }
            if (selection.coverage != GuideCoverageFilter.ALL) TicketFilterChip(stringResource(selection.coverage.label)) {
                LiveTvGuideFilters.apply(selection.copy(coverage = GuideCoverageFilter.ALL))
            }
        }
        if (count != null) Text(
            pluralStringResource(Res.plurals.ticket_channels, count, count), Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textMuted, maxLines = 1,
        )
    }
}

private val GuideCoverageFilter.label: StringResource
    get() = when (this) {
        GuideCoverageFilter.ALL -> Res.string.livetv_guide_filter_all_listings
        GuideCoverageFilter.HAS_LISTINGS -> Res.string.livetv_guide_filter_has_listings
        GuideCoverageFilter.NO_LISTINGS -> Res.string.livetv_guide_filter_no_listings
        GuideCoverageFilter.PLACEHOLDER_ONLY -> Res.string.livetv_guide_filter_placeholder
    }

/** The guide's filters. A choice counts right away, so the button can say how many channels it leaves. */
@Composable
internal fun GuideFilterSheet(languagesByKey: Map<String, Set<String>>?, count: Int?, onDismiss: () -> Unit) {
    val selection by LiveTvGuideFilters.selection.collectAsStateWithLifecycle()
    val codes = remember(languagesByKey, selection.language) { languagesByKey.orEmpty().values.flatten().toSet() + setOfNotNull(selection.language) }
    val languages = codes.map { code -> NuvioDropdownOption(code, languageLabelResForCode(code)?.let { stringResource(it) } ?: code) }.sortedBy { it.label.lowercase() }
    TicketFilterSheet(
        filters = listOf(
            TicketFilter(
                name = stringResource(Res.string.livetv_guide_filter_language),
                options = listOf(NuvioDropdownOption("", stringResource(Res.string.livetv_guide_filter_all_languages))) + languages,
                selectedKey = selection.language.orEmpty(),
                onSelected = { LiveTvGuideFilters.apply(selection.copy(language = it.ifBlank { null })) },
            ),
            TicketFilter(
                name = stringResource(Res.string.livetv_guide_filter_coverage),
                options = GuideCoverageFilter.entries.map { NuvioDropdownOption(it.name, stringResource(it.label)) },
                selectedKey = selection.coverage.name,
                onSelected = { LiveTvGuideFilters.apply(selection.copy(coverage = GuideCoverageFilter.valueOf(it))) },
            ),
        ),
        button = if (count != null) pluralStringResource(Res.plurals.ticket_show_channels, count, count) else stringResource(Res.string.action_done),
        onClear = if (selection != GuideFilterSelection()) ({ LiveTvGuideFilters.apply(GuideFilterSelection()) }) else null,
        onDismiss = onDismiss,
        after = { index ->
            if (index == 0) {
                if (languagesByKey == null) Text(
                    stringResource(Res.string.livetv_guide_filter_loading_languages), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textMuted,
                )
                Row(
                    Modifier.fillMaxWidth().toggleable(selection.includeUnknown, role = Role.Switch) { LiveTvGuideFilters.apply(selection.copy(includeUnknown = it)) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(Res.string.livetv_guide_filter_include_unknown), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.nuvio.colors.textPrimary)
                    Switch(checked = selection.includeUnknown, onCheckedChange = null)
                }
            }
        },
    )
}

/** The time that it is, over the guide's times. */
@Composable
internal fun NowTag(text: String, x: Dp) {
    val colors = MaterialTheme.nuvio.colors
    // Centered on its place, whatever its width.
    Column(
        Modifier.fillMaxHeight().layout { measurable, constraints ->
            val tag = measurable.measure(constraints.copy(minWidth = 0))
            layout(0, tag.height) { tag.placeRelative(x.roundToPx() - tag.width / 2, 0) }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TicketTitle(text, 18.sp, Modifier.clip(SlantedShape).background(colors.accent).padding(horizontal = 9.dp, vertical = 5.dp), colors.onAccent)
        Box(Modifier.width(2.dp).weight(1f).background(colors.accent))
    }
}

/**
 * Keeps the words of a show in view: when its start is scrolled off by [scrolled], they move along
 * with the edge, up to its last [keep]. [start] is where the show starts.
 */
internal fun Modifier.keepInView(scrolled: () -> Int, start: Dp, keep: Dp = 56.dp): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val shift = (scrolled() - start.roundToPx()).coerceIn(0, (width - keep.roundToPx()).coerceAtLeast(0))
    val words = measurable.measure(constraints.copy(minWidth = 0, maxWidth = width - shift))
    layout(width, words.height) { words.placeRelative(shift, 0) }
}

/** The name without the pictures some playlists put before it, which leave no room for the name in a small tile. */
internal fun plainChannelName(name: String): String =
    name.dropWhile { !it.isLetterOrDigit() && it !in "([+&'\"#" }.ifBlank { name }

/** A channel at the left of the guide: the end of the ticket that the shows hang on. */
@Composable
internal fun GuideChannelStub(channel: LiveChannel, settings: LiveTvSettings, quality: String?, isFavorite: Boolean, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 6.dp, cut = (-1).dp, horizontal = false)
    val showLogo = settings.phoneChannelLogos
    Box(modifier.clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent.copy(alpha = 0.75f)).clickable(onClick = onPlay)) {
        Column(
            Modifier.fillMaxSize().padding(start = 4.dp, end = 6.dp, top = 5.dp, bottom = 3.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showLogo) Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                LogoFill(channel, Modifier.fillMaxSize())
            }
            if (settings.phoneChannelNumbers || settings.phoneChannelNames) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (settings.phoneChannelNumbers) TicketTitle(channel.number.toString(), 16.sp, Modifier.padding(top = 2.dp), colors.accent)
                if (settings.phoneChannelNames) Text(
                    plainChannelName(channel.name), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary,
                    maxLines = if (settings.twoLineChannelNames || !showLogo) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (quality != null) Text(
            quality, Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp),
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
        )
        if (isFavorite) Icon(Icons.Filled.Star, null, Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 9.dp).size(13.dp), tint = colors.accent)
    }
}

// ---- Multiview ----

/** An empty place in Multiview. */
@Composable
internal fun AddChannel() {
    val colors = MaterialTheme.nuvio.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(
            Modifier.size(50.dp).drawBehind {
                drawRoundRect(
                    colors.accent, cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))),
                )
            },
            Alignment.Center,
        ) { Icon(Icons.Filled.Add, null, Modifier.size(26.dp), tint = colors.accent) }
        TicketTitle(stringResource(Res.string.livetv_ui_mv_add_channel), 25.sp)
    }
}

/** The name of a channel in Multiview. The one you hear stands out. */
@Composable
internal fun PaneName(name: String, about: String?, heard: Boolean, empty: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val color = when { heard -> colors.onAccent; empty -> colors.textMuted; else -> colors.textPrimary }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f, fill = false).clip(SlantedShape).background(when { heard -> colors.accent; empty -> Color.Transparent; else -> Color.Black.copy(alpha = 0.7f) })
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (heard) Icon(Icons.Filled.VolumeUp, stringResource(Res.string.livetv_ui_mv_audio_selected), Modifier.size(16.dp), tint = color)
            TicketTitle(name, 19.sp, Modifier.padding(top = 2.dp), color)
        }
        if (about != null) Text(about, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A channel to put in Multiview, with its group or the place it is in on the stub. */
@Composable
internal fun PickerChannelTicket(channel: LiveChannel, playing: String?, pane: Int?, isPicked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 52.dp * scale, stubWidth = 96.dp, modifier = modifier.fillMaxWidth().semantics { selected = isPicked }, onClick = onClick,
        stub = {
            Box(Modifier.padding(horizontal = 9.dp)) {
                TicketTitle(if (pane != null) stringResource(Res.string.livetv_ui_mv_pane_n, pane + 1) else channel.group, 17.sp, color = if (pane != null) colors.accent else colors.textMuted)
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(66.dp).fillMaxHeight().background(colors.textPrimary.copy(alpha = 0.05f)), Alignment.Center) {
                ChannelLogo(channel, width = 54.dp, height = 36.dp, inset = 0.dp, radius = 0.dp, background = Color.Transparent)
            }
            Row(Modifier.weight(1f).padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(channel.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (isPicked) colors.accent else colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (playing != null) Text(playing, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
