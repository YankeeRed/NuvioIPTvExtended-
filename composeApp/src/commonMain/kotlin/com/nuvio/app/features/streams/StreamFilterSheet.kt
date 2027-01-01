package com.nuvio.app.features.streams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_clear
import nuvio.composeapp.generated.resources.action_done
import nuvio.composeapp.generated.resources.smart_downloads_prefer
import nuvio.composeapp.generated.resources.smart_downloads_prefer_help
import nuvio.composeapp.generated.resources.stream_filter_dub
import nuvio.composeapp.generated.resources.stream_filter_dual_audio
import nuvio.composeapp.generated.resources.stream_filter_english_dub
import nuvio.composeapp.generated.resources.stream_filter_subbed
import nuvio.composeapp.generated.resources.stream_filter_audio
import nuvio.composeapp.generated.resources.stream_filter_codec
import nuvio.composeapp.generated.resources.stream_filter_language
import nuvio.composeapp.generated.resources.stream_filter_none
import nuvio.composeapp.generated.resources.stream_filter_not_stated
import nuvio.composeapp.generated.resources.stream_filter_pack
import nuvio.composeapp.generated.resources.stream_filter_resolution
import nuvio.composeapp.generated.resources.stream_filter_season_pack
import nuvio.composeapp.generated.resources.stream_filter_single_episode
import nuvio.composeapp.generated.resources.stream_filter_shown
import nuvio.composeapp.generated.resources.stream_filter_size
import nuvio.composeapp.generated.resources.stream_filter_size_over
import nuvio.composeapp.generated.resources.stream_filter_size_range
import nuvio.composeapp.generated.resources.stream_filter_size_under
import nuvio.composeapp.generated.resources.stream_filter_source
import nuvio.composeapp.generated.resources.stream_filter_title
import nuvio.composeapp.generated.resources.stream_filter_video
import org.jetbrains.compose.resources.stringResource

/** Quality, language, video type and the rest, for the sources in [streams]. Changes apply at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StreamFilterSheet(streams: List<StreamItem>, onDismiss: () -> Unit) =
    SourceFilterSheet(remember(streams) { streams.filterNot { it.isNotice } }, onDismiss)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceFilterSheet(streams: List<StreamItem>, onDismiss: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val picked = StreamFilters.picked
    val options = remember(streams, picked) { streamFilterOptions(streams.map(StreamFilters::tags), picked) }
    val shown = remember(streams, picked) { StreamFilters.apply(streams, picked).size }
    fun close() {
        scope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) }
    }

    NuvioModalBottomSheet(onDismissRequest = ::close, sheetState = sheetState) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (LocalTicketLook.current) TicketTitle(stringResource(Res.string.stream_filter_title), 29.sp)
                else Text(stringResource(Res.string.stream_filter_title), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    stringResource(Res.string.stream_filter_shown, shown, streams.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (picked.isNotEmpty()) TextButton(onClick = StreamFilters::clear) { Text(stringResource(Res.string.action_clear)) }
            TextButton(onClick = ::close) { Text(stringResource(Res.string.action_done)) }
        }
        Column(
            modifier = Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = nuvioSafeBottomPadding(16.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (options.isEmpty()) {
                Text(stringResource(Res.string.stream_filter_none), color = colors.textSecondary)
            }
            StreamFilterChips(options, picked, StreamFilters::toggle)
        }
    }
}

/** Every option Smart downloads can prefer, whatever sources there are right now. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StreamPreferenceSheet(
    picked: StreamTags,
    onToggle: (StreamFilterGroup, String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close() {
        scope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) }
    }

    NuvioModalBottomSheet(onDismissRequest = ::close, sheetState = sheetState) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.smart_downloads_prefer),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            if (picked.isNotEmpty()) TextButton(onClick = onClear) { Text(stringResource(Res.string.action_clear)) }
            TextButton(onClick = ::close) { Text(stringResource(Res.string.action_done)) }
        }
        Column(
            modifier = Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = nuvioSafeBottomPadding(16.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.smart_downloads_prefer_help),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            StreamFilterChips(remember { streamPreferenceOptions() }, picked, onToggle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamFilterChips(
    options: Map<StreamFilterGroup, List<String>>,
    picked: StreamTags,
    onToggle: (StreamFilterGroup, String) -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val ticket = LocalTicketLook.current
    options.forEach { (group, values) ->
        Column {
            if (ticket) {
                TicketTitle(group.label(), 21.sp, Modifier.padding(top = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    values.forEach { value -> TicketChip(streamFilterLabel(group, value), value in picked[group].orEmpty()) { onToggle(group, value) } }
                }
            } else Text(group.label(), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            if (!ticket) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                values.forEach { value ->
                    FilterChip(
                        selected = value in picked[group].orEmpty(),
                        onClick = { onToggle(group, value) },
                        label = { Text(streamFilterLabel(group, value)) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = colors.textPrimary,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamFilterGroup.label(): String = stringResource(
    when (this) {
        StreamFilterGroup.RESOLUTION -> Res.string.stream_filter_resolution
        StreamFilterGroup.DUB -> Res.string.stream_filter_dub
        StreamFilterGroup.LANGUAGE -> Res.string.stream_filter_language
        StreamFilterGroup.SOURCE -> Res.string.stream_filter_source
        StreamFilterGroup.PACK -> Res.string.stream_filter_pack
        StreamFilterGroup.VIDEO -> Res.string.stream_filter_video
        StreamFilterGroup.AUDIO -> Res.string.stream_filter_audio
        StreamFilterGroup.CODEC -> Res.string.stream_filter_codec
        StreamFilterGroup.SIZE -> Res.string.stream_filter_size
    },
)

@Composable
internal fun streamFilterLabel(group: StreamFilterGroup, value: String): String {
    if (value == STREAM_FILTER_UNKNOWN) return stringResource(Res.string.stream_filter_not_stated)
    if (group == StreamFilterGroup.DUB) return stringResource(
        when (value) {
            STREAM_FILTER_ENGLISH_DUB -> Res.string.stream_filter_english_dub
            STREAM_FILTER_DUAL_AUDIO -> Res.string.stream_filter_dual_audio
            else -> Res.string.stream_filter_subbed
        },
    )
    if (group == StreamFilterGroup.PACK) return stringResource(
        if (value == STREAM_FILTER_SEASON_PACK) Res.string.stream_filter_season_pack else Res.string.stream_filter_single_episode,
    )
    if (group != StreamFilterGroup.SIZE) return value
    val from = value.toInt()
    val to = STREAM_FILTER_SIZES_GB.firstOrNull { it > from }
    return when {
        from == 0 -> stringResource(Res.string.stream_filter_size_under, to ?: 0)
        to == null -> stringResource(Res.string.stream_filter_size_over, from)
        else -> stringResource(Res.string.stream_filter_size_range, from, to)
    }
}
