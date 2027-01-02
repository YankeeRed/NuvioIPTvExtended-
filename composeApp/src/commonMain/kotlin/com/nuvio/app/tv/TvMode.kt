package com.nuvio.app.tv

import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.painterResource

/** The same app on a television: everything it has, used with a remote. */
object TvMode {
    /** Set once when the app starts on a TV or a TV box. */
    var on by mutableStateOf(false)

    /** OK was pressed on a text field: the keyboard may come up. Off again with the next arrow. */
    var typing by mutableStateOf(false)

    /** An arrow up or down found nothing but the menu, which only Left leads into. */
    var refused = false

    /** An arrow up or down is being pressed with the remote on something of the page. */
    var onPage = false

    /** The middle of what the remote is on, in the app's main window. */
    var spot: Pair<Float, Float>? by mutableStateOf(null)

    /** OK or Back was pressed and no arrow since: where the remote goes now is the pages' doing, not a place to return to. */
    var opening = false

    /** The page beside the menu is in front, and the remote has its place on it. */
    var settled = false

    /** The remote is in the menu, or nowhere. */
    var inMenu: () -> Boolean = { false }

    /** Takes the remote to what is at that place. */
    var focusAt: (Float, Float) -> Boolean = { _, _ -> false }
}

/** The player's Play button, which the remote lands on when the controls come up. */
internal val LocalTvPlayFocus = staticCompositionLocalOf<FocusRequester?> { null }

internal fun Modifier.tvFocus(requester: FocusRequester?): Modifier = if (requester == null) this else focusRequester(requester)

/** On a TV, takes the remote to this page's main button once it is there. */
@Composable
internal fun rememberTvFirstFocus(key: Any? = Unit): FocusRequester? {
    if (!TvMode.on) return null
    val requester = remember(key) { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(requester) {
        lifecycle.untilInFront()
        // The page may still be waiting for its details.
        repeat(8) {
            delay(250)
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    return requester
}

/** Until the page has slid in and the one before it is gone; what is picked sooner can be lost again. */
private suspend fun Lifecycle.untilInFront() {
    withTimeoutOrNull(3_000) { currentStateFlow.first { it == Lifecycle.State.RESUMED } }
}

internal val TvRailWidth = 88.dp

/** The menu at the left edge, one press of Left away from everything. [section] are the places of Music, Free-Tube or Sports while one is open. */
@Composable
internal fun TvRail(items: List<FloatingNavigationItem>, section: List<FloatingNavigationItem>, modifier: Modifier = Modifier, playing: List<FloatingNavigationItem> = emptyList()) {
    val colors = MaterialTheme.nuvio.colors
    val first = remember { FocusRequester() }
    RememberedSpot(first)
    Column(
        modifier.focusProperties {
            // Into the menu means to the page that is open; up and down stay in it.
            onEnter = {
                when (requestedFocusDirection) {
                    FocusDirection.Left -> runCatching { first.requestFocus() }
                    // With nothing further down on the page, it doesn't go on in the menu.
                    // With nothing picked at all, this is where the remote starts.
                    FocusDirection.Up, FocusDirection.Down ->
                        if (TvMode.onPage) { TvMode.refused = true; cancelFocusChange() } else runCatching { first.requestFocus() }
                }
            }
            onExit = { if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange() }
        }.focusGroup().width(TvRailWidth).fillMaxHeight().background(colors.surfaceCard).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 12.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // What plays small, to be closed from any page. The remote stays in the menu when its button goes.
        playing.forEach { item -> RailItem(item) { runCatching { first.requestFocus() }; item.onClick() } }
        val here = section.indexOfFirst { it.selected }
        section.forEachIndexed { i, item -> RailItem(item, if (i == here) Modifier.tvFocus(first) else Modifier) }
        if (section.isNotEmpty()) Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(colors.textMuted.copy(alpha = 0.4f)))
        val lit = items.indexOfFirst { it.selected }.coerceAtLeast(0)
        // Another page opened, from the menu or not: the remote waits at its name.
        val opened = remember { intArrayOf(-1, -1) }
        LaunchedEffect(lit, here) {
            val changed = opened[0] >= 0
            opened[0] = lit; opened[1] = here
            if (!changed) return@LaunchedEffect
            delay(150)
            runCatching { first.requestFocus() }
        }
        items.forEachIndexed { i, item -> RailItem(item, if (i == lit && here < 0) Modifier.tvFocus(first) else Modifier) }
    }
}

/** Back from a title, the remote returns to where it was; the first time it starts in the menu. */
@Composable
private fun RememberedSpot(start: FocusRequester) {
    var x by rememberSaveable { mutableStateOf(-1f) }
    var y by rememberSaveable { mutableStateOf(-1f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val railWidth = with(LocalDensity.current) { TvRailWidth.toPx() }
    LaunchedEffect(lifecycle) {
        lifecycle.untilInFront()
        var back = false
        for (attempt in 1..8) {
            delay(250)
            back = if (x >= 0f) TvMode.focusAt(x, y) else runCatching { start.requestFocus() }.getOrDefault(false)
            // What was there can still be the page that is leaving, and go with it.
            if (back && x > railWidth) { delay(450); back = !TvMode.inMenu() }
            if (back) break
        }
        if (!back) runCatching { start.requestFocus() }
        // Only while this page is in front: what opens on top of it has places of its own.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            TvMode.settled = true
            try {
                snapshotFlow { TvMode.spot }.collect { spot -> if (spot != null && !TvMode.opening) { x = spot.first; y = spot.second } }
            } finally {
                TvMode.settled = false
            }
        }
    }
}

@Composable
private fun RailItem(item: FloatingNavigationItem, modifier: Modifier = Modifier, onClick: () -> Unit = item.onClick) {
    val colors = MaterialTheme.nuvio.colors
    val ink = if (item.selected) colors.accent else colors.textSecondary
    Column(
        modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(8.dp)).selectable(item.selected, role = Role.Tab, onClick = onClick),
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
