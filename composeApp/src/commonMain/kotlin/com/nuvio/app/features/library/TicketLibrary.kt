package com.nuvio.app.features.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.NuvioDropdownOption
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.PartsTicket
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketPart
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.ticketChip
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_done
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.cloud_library_no_playable_files
import nuvio.composeapp.generated.resources.downloads_section_downloaded
import nuvio.composeapp.generated.resources.library_source_cloud
import nuvio.composeapp.generated.resources.library_source_saved
import nuvio.composeapp.generated.resources.library_source_servers
import nuvio.composeapp.generated.resources.ticket_episodes
import nuvio.composeapp.generated.resources.ticket_files
import nuvio.composeapp.generated.resources.ticket_filter_remove
import nuvio.composeapp.generated.resources.ticket_filters
import nuvio.composeapp.generated.resources.ticket_filters_clear
import nuvio.composeapp.generated.resources.ticket_filters_none
import nuvio.composeapp.generated.resources.ticket_filters_on
import nuvio.composeapp.generated.resources.ticket_more
import nuvio.composeapp.generated.resources.ticket_show_titles
import nuvio.composeapp.generated.resources.ticket_titles
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// ---- The top ----

/** Saved, Downloaded, Cloud and the servers, with the buttons beside them. */
@Composable
internal fun TicketLibraryBar(mode: LibraryViewMode, showServers: Boolean, onMode: (LibraryViewMode) -> Unit, scrolled: Boolean, actions: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = statusBar, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SlantedTabs(LibraryViewMode.entries.filter { it != LibraryViewMode.Servers || showServers }, mode, onMode, Modifier.weight(1f).padding(start = 6.dp).height(48.dp)) { tab ->
                stringResource(
                    when (tab) {
                        LibraryViewMode.Saved -> Res.string.library_source_saved
                        LibraryViewMode.Downloaded -> Res.string.downloads_section_downloaded
                        LibraryViewMode.Cloud -> Res.string.library_source_cloud
                        LibraryViewMode.Servers -> Res.string.library_source_servers
                    },
                )
            }
            // The buttons stand a little closer, so the names fit beside them.
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) { actions() }
        }
        Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(3.dp).then(if (scrolled) Modifier.background(colors.accent) else Modifier))
    }
}

// ---- What is shown ----

/** One thing to filter by. The first of [options] stands for no filter. */
internal class TicketFilter(val name: String, val options: List<NuvioDropdownOption>, val selectedKey: String, val onSelected: (String) -> Unit) {
    val isOn: Boolean get() = selectedKey != options.firstOrNull()?.key
    fun clear() {
        options.firstOrNull()?.let { onSelected(it.key) }
    }
}

/** Type, order and filters on one ticket, and under it the filters that are on. */
@Composable
internal fun TicketLibraryControls(
    type: TicketPart?,
    sort: TicketPart,
    filters: List<TicketFilter>,
    /** How it's shown; not a filter, but in the same window. */
    view: TicketFilter?,
    count: Int?,
    /** Whose list this is, when it isn't the phone's own. */
    source: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    var open by rememberSaveable { mutableStateOf(false) }
    val on = filters.filter { it.isOn }
    val filterPart = TicketPart(
        title = stringResource(Res.string.ticket_filters),
        name = stringResource(Res.string.ticket_filters),
        label = if (on.isEmpty()) stringResource(Res.string.ticket_filters_none) else stringResource(Res.string.ticket_filters_on, on.size),
        lit = on.isNotEmpty(),
        enabled = filters.isNotEmpty() || view != null,
        onOpen = { open = true },
    )
    Column(modifier.fillMaxWidth()) {
        if (type != null) PartsTicket(listOf(type, sort, filterPart), ThreeParts) else PartsTicket(listOf(sort, filterPart), TwoParts)
        if (on.isNotEmpty() || source != null) Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (source != null) Text(source, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, maxLines = 1)
                on.forEach { filter ->
                    val label = filter.options.firstOrNull { it.key == filter.selectedKey }?.label ?: filter.selectedKey
                    Box(Modifier.height(48.dp).clickable(role = Role.Button, onClick = filter::clear), Alignment.Center) {
                        Row(
                            Modifier.ticketChip(on = true, outlined = true).padding(start = 13.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.accent, maxLines = 1)
                            Icon(Icons.Rounded.Close, stringResource(Res.string.ticket_filter_remove), Modifier.size(15.dp), tint = colors.accent)
                        }
                    }
                }
            }
            if (count != null) Text(
                pluralStringResource(Res.plurals.ticket_titles, count, count), Modifier.padding(start = 10.dp, end = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1,
            )
        }
    }
    if (open) TicketFilterSheet(filters, view, count) { open = false }
}

private val ThreeParts = listOf(0.31f, 0.37f, 0.32f)
private val TwoParts = listOf(0.5f, 0.5f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicketFilterSheet(filters: List<TicketFilter>, view: TicketFilter?, count: Int?, onDismiss: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) } }
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = nuvioSafeBottomPadding(16.dp))) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(stringResource(Res.string.ticket_filters), 29.sp, Modifier.weight(1f))
                if (filters.any { it.isOn }) TextButton(onClick = { filters.forEach(TicketFilter::clear) }) {
                    Text(stringResource(Res.string.ticket_filters_clear), color = colors.accent, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                (filters + listOfNotNull(view)).forEach { TicketFilterChoices(it) }
            }
            Box(
                Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(4.dp)).background(colors.accent).clickable(role = Role.Button, onClick = close),
                Alignment.Center,
            ) {
                Text(
                    if (count != null) pluralStringResource(Res.plurals.ticket_show_titles, count, count) else stringResource(Res.string.action_done),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onAccent,
                )
            }
        }
    }
}

/** How many choices show before More; a library can have dozens of years. */
private const val FirstChoices = 9

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TicketFilterChoices(filter: TicketFilter) {
    var all by rememberSaveable(filter.name) { mutableStateOf(false) }
    val shown = if (all || filter.options.size <= FirstChoices + 1) filter.options
        else filter.options.filterIndexed { index, option -> index < FirstChoices || option.key == filter.selectedKey }
    Text(
        filter.name, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.nuvio.colors.textMuted,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { option -> TicketChip(option.label, option.key == filter.selectedKey) { filter.onSelected(option.key) } }
        if (shown.size < filter.options.size) TicketChip(stringResource(Res.string.ticket_more), selected = false) { all = true }
    }
}

// ---- Cloud ----

/** A torrent or download in the cloud: how many files on the stub, or how far it is while there is nothing to play yet. */
@Composable
internal fun CloudTicket(name: String, about: String, files: Int, isShow: Boolean, progress: Float?, status: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val going = progress?.takeIf { it in 0f..0.999f }
    TicketFrame(
        width = Dp.Unspecified, height = 90.dp * scale, stubWidth = 88.dp, modifier = modifier.fillMaxWidth(),
        onClick = onClick.takeIf { files > 0 }, onLongClick = onLongClick.takeIf { files > 0 },
        stub = {
            Column(Modifier.padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    going != null || files == 0 -> {
                        TicketTitle(going?.let { "${(it * 100f).toInt()}%" } ?: "–", 27.sp, color = colors.textMuted)
                        StubLine(status ?: stringResource(Res.string.cloud_library_no_playable_files), colors.textMuted, maxLines = 2)
                    }
                    files > 1 -> StubNumber(files.toString(), stringResource(if (isShow) Res.string.ticket_episodes else Res.string.ticket_files), 29.sp)
                }
                if (files > 0) Icon(Icons.Rounded.PlayArrow, stringResource(Res.string.action_play), Modifier.size(if (files == 1) 32.dp else 22.dp), tint = colors.accent)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(about, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (going != null) TicketProgress(going, Modifier.align(Alignment.BottomStart))
    }
}

/** An episode in the cloud, with its number on the stub. */
@Composable
internal fun CloudEpisodeTicket(number: Int, name: String, about: String, icon: ImageVector, iconLabel: String?, editLabel: String, isUnknown: Boolean, onEdit: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 74.dp * scale, stubWidth = 74.dp, onClick = onClick, onLongClick = onEdit,
        modifier = Modifier.fillMaxWidth().semantics { onLongClick(editLabel) { onEdit(); true } },
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TicketTitle(localizedSeasonEpisodeCode(null, number) ?: number.toString(), 26.sp)
                Icon(icon, iconLabel, Modifier.size(22.dp), tint = colors.accent)
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(about, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (isUnknown) EditEpisodeButton(onEdit)
        }
    }
}
