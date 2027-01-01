package com.nuvio.app.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource

/** The same app on a television: everything it has, used with a remote. */
object TvMode {
    /** Set once when the app starts on a TV or a TV box. */
    var on by mutableStateOf(false)
}

/** The player's Play button, which the remote lands on when the controls come up. */
internal val LocalTvPlayFocus = staticCompositionLocalOf<FocusRequester?> { null }

internal fun Modifier.tvFocus(requester: FocusRequester?): Modifier = if (requester == null) this else focusRequester(requester)

/** On a TV, takes the remote to this page's main button once it is there. */
@Composable
internal fun rememberTvFirstFocus(key: Any? = Unit): FocusRequester? {
    if (!TvMode.on) return null
    val requester = remember(key) { FocusRequester() }
    LaunchedEffect(requester) {
        // The page may still be sliding in, or be waiting for its details.
        repeat(8) {
            delay(250)
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    return requester
}

internal val TvRailWidth = 88.dp

/** The menu at the left edge, one press of Left away from everything. [section] are the places of Music, Free-Tube or Sports while one is open. */
@Composable
internal fun TvRail(items: List<FloatingNavigationItem>, section: List<FloatingNavigationItem>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val first = rememberTvFirstFocus()
    Column(
        modifier.width(TvRailWidth).fillMaxHeight().background(colors.surfaceCard).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 12.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        section.forEach { RailItem(it) }
        if (section.isNotEmpty()) Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(colors.textMuted.copy(alpha = 0.4f)))
        val lit = items.indexOfFirst { it.selected }.coerceAtLeast(0)
        items.forEachIndexed { i, item -> RailItem(item, if (i == lit && section.isEmpty()) Modifier.tvFocus(first) else Modifier) }
    }
}

@Composable
private fun RailItem(item: FloatingNavigationItem, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val ink = if (item.selected) colors.accent else colors.textSecondary
    Column(
        modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(8.dp)).selectable(item.selected, role = Role.Tab, onClick = item.onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        val icon = item.icon
        val drawable = item.drawable
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
        else if (drawable != null) Icon(painterResource(drawable), null, tint = ink, modifier = Modifier.size(22.dp))
        Text(
            item.label, fontSize = 11.sp, lineHeight = 13.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
