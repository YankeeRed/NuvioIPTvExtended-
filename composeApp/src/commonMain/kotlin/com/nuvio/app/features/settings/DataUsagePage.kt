package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedByteUnit
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.calendar.rememberDateText
import com.nuvio.app.features.curio.SplitBar
import com.nuvio.app.features.datause.DataBar
import com.nuvio.app.features.datause.DataKind
import com.nuvio.app.features.datause.DataRange
import com.nuvio.app.features.datause.DataUsage
import com.nuvio.app.features.datause.DataUse
import com.nuvio.app.features.datause.NetBytes
import com.nuvio.app.features.datause.summary
import com.nuvio.app.features.insights.GenreColors
import com.nuvio.app.features.insights.dayText
import com.nuvio.app.features.insights.localEpochDay
import com.nuvio.app.features.livetv.model.LiveTvClock
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val WifiColor = GenreColors[0]
private val MobileColor = GenreColors[1]
private val BAR_ROOM = 96.dp
private const val PHONE_CHECK_MS = 30_000L

/** How much data the app used and for what, over Wi-Fi and over mobile data. */
internal fun LazyListScope.dataUsageContent(isTablet: Boolean) {
    item {
        val use by DataUsage.state.collectAsStateWithLifecycle()
        var confirming by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                DataUsage.refresh()
                delay(PHONE_CHECK_MS)
            }
        }
        DataUsagePage(use, localEpochDay(LiveTvClock.nowMs()), isTablet, onReset = { confirming = true })
        if (confirming) DialogSurface(
            onDismissRequest = { confirming = false },
            title = stringResource(Res.string.data_use_reset),
            message = stringResource(Res.string.data_use_reset_text),
        ) {
            DialogButtons {
                DialogButton(text = stringResource(Res.string.action_cancel), onClick = { confirming = false }, style = DialogButtonStyle.Secondary)
                DialogButton(
                    text = stringResource(Res.string.data_use_reset),
                    onClick = { DataUsage.reset(); confirming = false },
                    style = DialogButtonStyle.Destructive,
                )
            }
        }
    }
}

@Composable
internal fun DataUsagePage(use: DataUse, today: Long, isTablet: Boolean, onReset: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    var range by rememberSaveable { mutableStateOf(DataRange.MONTH) }
    val shown = remember(use, today, range) { use.summary(range, today) }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DataRange.entries.forEach { FilterChip(selected = range == it, onClick = { range = it }, label = { Text(stringResource(rangeName(it))) }) }
        }
        SettingsGroup(isTablet = isTablet) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var picked by remember(range) { mutableStateOf<Long?>(null) }
                val bar = shown.bars.firstOrNull { it.day == picked }
                val bytes = bar?.bytes ?: shown.total
                Column {
                    Text(
                        if (bar == null) stringResource(Res.string.data_use_total) else rememberDateText(bar.day, "EEEEdMMM"),
                        style = MaterialTheme.typography.titleSmall, color = colors.textMuted,
                    )
                    Text(dataAmount(bytes.total), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                NetworkBar(bytes)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NetworkPart(Icons.Rounded.Wifi, stringResource(Res.string.data_use_wifi), bytes.wifi, WifiColor, Modifier.weight(1f))
                    NetworkPart(Icons.Rounded.SignalCellularAlt, stringResource(Res.string.data_use_mobile), bytes.mobile, MobileColor, Modifier.weight(1f))
                }
                if (shown.bars.any { it.bytes.total > 0 }) DayBars(shown.bars, picked) { picked = it.takeIf { day -> day != picked } }
            }
        }
        SettingsGroup(isTablet = isTablet) {
            DataKind.entries.forEach { kind ->
                UseRow(kindIcon(kind), stringResource(kindName(kind)), stringResource(kindText(kind)), shown.kinds[kind] ?: NetBytes())
                SettingsGroupDivider(isTablet = isTablet)
            }
            UseRow(Icons.Rounded.MoreHoriz, stringResource(Res.string.data_use_other), stringResource(Res.string.data_use_other_text), shown.other)
        }
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (use.since > 0) Text(stringResource(Res.string.data_use_since, dayText(use.since)), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            Text(stringResource(Res.string.data_use_note), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
        SettingsGroup(isTablet = isTablet) {
            SettingsNavigationRow(
                title = stringResource(Res.string.data_use_reset),
                description = stringResource(Res.string.data_use_reset_desc),
                isTablet = isTablet,
                onClick = onReset,
            )
        }
    }
}

@Composable
private fun UseRow(icon: ImageVector, name: String, text: String, bytes: NetBytes) {
    val colors = MaterialTheme.nuvio.colors
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
                Text(dataAmount(bytes.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
            if (bytes.total > 0) {
                NetworkBar(bytes)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SmallPart(stringResource(Res.string.data_use_wifi), bytes.wifi, WifiColor)
                    SmallPart(stringResource(Res.string.data_use_mobile), bytes.mobile, MobileColor)
                }
            }
        }
    }
}

@Composable
private fun NetworkBar(bytes: NetBytes) {
    if (bytes.total > 0) SplitBar(listOf(bytes.wifi.toFloat() to WifiColor, bytes.mobile.toFloat() to MobileColor))
    else Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)))
}

@Composable
private fun NetworkPart(icon: ImageVector, name: String, bytes: Long, color: Color, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Column {
            Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textMuted)
            Text(dataAmount(bytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.nuvio.colors.textPrimary)
        }
    }
}

@Composable
private fun SmallPart(name: String, bytes: Long, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text("$name ${dataAmount(bytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textMuted)
    }
}

/** One bar per day; a tap shows that day above. */
@Composable
private fun DayBars(bars: List<DataBar>, picked: Long?, onPick: (Long) -> Unit) {
    val most = bars.maxOf { it.bytes.total }.coerceAtLeast(1)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(if (bars.size <= 7) 8.dp else 2.dp)) {
            bars.forEach { bar ->
                val name = rememberDateText(bar.day, "EEEEdMMM") + ": " + dataAmount(bar.bytes.total)
                Column(
                    Modifier.weight(1f).height(BAR_ROOM + 8.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (bar.day == picked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { onPick(bar.day) }.semantics { contentDescription = name },
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (bar.bytes.total <= 0) Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    else Column(
                        Modifier.fillMaxWidth().height((BAR_ROOM * (bar.bytes.total.toFloat() / most)).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        if (bar.bytes.mobile > 0) Box(Modifier.weight(bar.bytes.mobile.toFloat()).fillMaxWidth().background(MobileColor))
                        if (bar.bytes.wifi > 0) Box(Modifier.weight(bar.bytes.wifi.toFloat()).fillMaxWidth().background(WifiColor))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(bars.first(), bars.last()).forEach {
                Text(rememberDateText(it.day, "dMMM"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.nuvio.colors.textMuted)
            }
        }
    }
}

/** In thousands, the way Android's own data page and mobile plans count. */
internal fun dataAmount(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB")
    var unit = 0
    var size = 1L
    while (unit < units.lastIndex && bytes >= size * 1000) { size *= 1000; unit++ }
    val whole = bytes / size
    val number = if (unit < 2 || whole >= 100) "$whole" else "$whole.${bytes % size * 10 / size}"
    return "$number ${localizedByteUnit(units[unit])}"
}

private fun rangeName(range: DataRange): StringResource = when (range) {
    DataRange.TODAY -> Res.string.watch_stats_today
    DataRange.WEEK -> Res.string.data_use_week
    DataRange.MONTH -> Res.string.data_use_month
    DataRange.LAST_MONTH -> Res.string.data_use_last_month
    DataRange.ALL -> Res.string.watch_stats_all_time
}

private fun kindIcon(kind: DataKind): ImageVector = when (kind) {
    DataKind.DOWNLOADS -> Icons.Rounded.Download
    DataKind.VIDEOS -> Icons.Rounded.Movie
    DataKind.MUSIC -> Icons.Rounded.MusicNote
    DataKind.YOUTUBE -> Icons.Rounded.SmartDisplay
}

private fun kindName(kind: DataKind): StringResource = when (kind) {
    DataKind.DOWNLOADS -> Res.string.data_use_downloads
    DataKind.VIDEOS -> Res.string.data_use_videos
    DataKind.MUSIC -> Res.string.data_use_music
    DataKind.YOUTUBE -> Res.string.data_use_youtube
}

private fun kindText(kind: DataKind): StringResource = when (kind) {
    DataKind.DOWNLOADS -> Res.string.data_use_downloads_text
    DataKind.VIDEOS -> Res.string.data_use_videos_text
    DataKind.MUSIC -> Res.string.data_use_music_text
    DataKind.YOUTUBE -> Res.string.data_use_youtube_text
}
