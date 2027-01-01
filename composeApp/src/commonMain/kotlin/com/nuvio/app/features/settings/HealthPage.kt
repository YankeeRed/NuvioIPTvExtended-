package com.nuvio.app.features.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.health.HealthChecks
import com.nuvio.app.features.health.HealthItem
import com.nuvio.app.features.health.HealthKind
import com.nuvio.app.features.health.HealthLight
import com.nuvio.app.features.health.HealthResult
import com.nuvio.app.features.health.HealthState
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Whether the server, the add-ons, TorBox, the VPN and the rest work, each with its own light. */
internal fun LazyListScope.healthContent(isTablet: Boolean) {
    item {
        val addons by AddonRepository.uiState.collectAsStateWithLifecycle()
        val items = remember(addons.addons.map { it.manifestUrl to it.enabled }) { HealthChecks.items() }
        val state by HealthChecks.state.collectAsStateWithLifecycle()
        // The first look tests it all; coming back shows what was found.
        LaunchedEffect(Unit) { HealthChecks.testAll(items.filter { it.id !in HealthChecks.state.value.results }) }
        HealthPage(items, state, isTablet, onTest = HealthChecks::test, onTestAll = { HealthChecks.testAll(items) })
    }
}

@Composable
internal fun HealthPage(items: List<HealthItem>, state: HealthState, isTablet: Boolean, onTest: (HealthItem) -> Unit, onTestAll: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val testing = items.any { it.id in state.testing }
    val bad = state.count(items, HealthLight.BAD)
    val look = state.count(items, HealthLight.LOOK)
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsGroup(isTablet = isTablet) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Light(state.worst(items), testing, 44)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when {
                            testing -> stringResource(Res.string.health_testing)
                            bad > 0 -> stringResource(Res.string.health_bad, bad)
                            look > 0 -> stringResource(Res.string.health_look, look)
                            else -> stringResource(Res.string.health_good)
                        },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary,
                    )
                    Text(stringResource(Res.string.health_intro), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            }
            Button(onClick = onTestAll, enabled = !testing, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                Text(stringResource(Res.string.health_test_all))
            }
        }
        listOf(
            Res.string.health_group_basics to listOf(HealthKind.INTERNET, HealthKind.SERVER, HealthKind.VPN, HealthKind.SPACE),
            Res.string.health_group_sources to listOf(HealthKind.ADDON, HealthKind.TORBOX, HealthKind.TORRENT_SEARCH),
            Res.string.health_group_rest to listOf(HealthKind.PLAYLISTS, HealthKind.GUIDES, HealthKind.GEMINI),
        ).forEach { (title, kinds) ->
            val shown = items.filter { it.kind in kinds }
            if (shown.isNotEmpty()) SettingsSection(title = stringResource(title), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    shown.forEachIndexed { i, item ->
                        if (i > 0) SettingsGroupDivider(isTablet = isTablet)
                        HealthRow(item, state.results[item.id], item.id in state.testing) { onTest(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(item: HealthItem, result: HealthResult?, testing: Boolean, onTest: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Light(result?.light, testing, 26)
        Column(Modifier.weight(1f)) {
            Text(item.name ?: stringResource(item.kind.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(
                if (testing) stringResource(Res.string.health_testing) else result?.text ?: stringResource(Res.string.health_untested),
                style = MaterialTheme.typography.bodySmall, color = colors.textMuted,
            )
        }
        TextButton(onClick = onTest, enabled = !testing) { Text(stringResource(Res.string.health_test)) }
    }
}

/** A light with a sign in it, so it doesn't take telling colours apart. */
@Composable
private fun Light(light: HealthLight?, testing: Boolean, size: Int) {
    val color by animateColorAsState(
        when (light) {
            HealthLight.GOOD -> Color(0xFF5CC98B)
            HealthLight.LOOK -> Color(0xFFE0B252)
            HealthLight.BAD -> Color(0xFFF07A72)
            HealthLight.OFF, null -> MaterialTheme.nuvio.colors.textMuted
        },
    )
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        if (testing) {
            CircularProgressIndicator(Modifier.size(size.dp), color = color, strokeWidth = 2.dp)
            return@Box
        }
        val none = light == null || light == HealthLight.OFF
        Box(
            Modifier.size(size.dp).then(if (none) Modifier.border(2.dp, color, CircleShape) else Modifier.background(color, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            val sign = when (light) {
                HealthLight.GOOD -> Icons.Rounded.Check
                HealthLight.LOOK -> Icons.Rounded.PriorityHigh
                HealthLight.BAD -> Icons.Rounded.Close
                HealthLight.OFF -> Icons.Rounded.Remove
                null -> null
            }
            if (sign != null) Icon(sign, contentDescription = light?.name, tint = if (none) color else Color(0xFF14181B), modifier = Modifier.size((size * 0.62f).dp))
        }
    }
}
