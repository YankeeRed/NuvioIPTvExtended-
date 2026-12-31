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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The switch of the ticket look: tall names in a row, the picked one on a slanted chip. [modifier] gives it its height. */
@Composable
internal fun <T> SlantedTabs(tabs: List<T>, picked: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    val colors = MaterialTheme.nuvio.colors
    Row(modifier.horizontalScroll(rememberScrollState())) {
        tabs.forEach { tab ->
            val on = tab == picked
            Box(
                Modifier.fillMaxHeight().selectable(on, interactionSource = null, indication = null, role = Role.Tab) { onPick(tab) }.padding(horizontal = 1.dp),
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
