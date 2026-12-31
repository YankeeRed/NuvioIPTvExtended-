package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The switch of the ticket look: tall names in a row, the picked one on a slanted chip. [modifier] gives it its height. */
@Composable
internal fun <T> SlantedTabs(tabs: List<T>, picked: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    val colors = MaterialTheme.nuvio.colors
    val scroll = rememberScrollState()
    // Where each tab is, so that the picked one is never half out of view.
    val places = remember { mutableStateMapOf<T, IntRange>() }
    val place = places[picked]
    LaunchedEffect(place, scroll.viewportSize, scroll.maxValue) {
        if (place == null || scroll.viewportSize == 0) return@LaunchedEffect
        if (place.first < scroll.value) scroll.animateScrollTo(place.first)
        else if (place.last > scroll.value + scroll.viewportSize) scroll.animateScrollTo(place.last - scroll.viewportSize)
    }
    Row(modifier.horizontalScroll(scroll)) {
        tabs.forEach { tab ->
            val on = tab == picked
            Box(
                Modifier.onPlaced { val at = it.positionInParent().x.toInt(); places[tab] = at..at + it.size.width }.fillMaxHeight().selectable(on, interactionSource = null, indication = null, role = Role.Tab) { onPick(tab) }.padding(horizontal = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                TicketTitle(
                    label(tab).uppercase(), 21.sp,
                    Modifier.clip(SlantedShape).then(if (on) Modifier.background(colors.accent) else Modifier).padding(horizontal = 11.dp, vertical = 6.dp),
                    color = if (on) colors.onAccent else colors.textMuted,
                )
            }
        }
    }
}
