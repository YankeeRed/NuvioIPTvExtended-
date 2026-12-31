package com.nuvio.app.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource

/** How round the top of the bar is. Pages go on under its corners. */
internal val DockedBarCorner = 22.dp

/** The bar at the very bottom in the ticket look: the music player and the buttons with their names, as one piece. */
@Composable
internal fun NuvioDockedBar(items: List<FloatingNavigationItem>, modifier: Modifier = Modifier, player: @Composable ColumnScope.() -> Unit = {}) {
    val colors = MaterialTheme.nuvio.colors
    val ground by animateColorAsState(colors.surfaceCard, tween(600), label = "DockedBarGround")
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = DockedBarCorner, topEnd = DockedBarCorner)).background(ground).pointerInput(Unit) {}) {
        player()
        Row(
            Modifier.fillMaxWidth().padding(nuvioBottomNavigationBarInsets().asPaddingValues()).height(60.dp).padding(horizontal = 6.dp).selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item -> DockedItem(item, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun DockedItem(item: FloatingNavigationItem, modifier: Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val ink by animateColorAsState(if (item.selected) colors.accent else colors.textMuted, label = "DockedItemInk")
    Column(
        modifier.fillMaxHeight().selectable(item.selected, interactionSource = null, indication = null, role = Role.Tab, onClick = item.onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(28.dp), Alignment.Center) {
            val icon = item.icon
            val drawable = item.drawable
            val content = item.content
            when {
                content != null -> Box(Modifier.wrapContentSize(unbounded = true)) { content(item.onClick) }
                icon != null -> Icon(icon, null, tint = ink, modifier = Modifier.size(24.dp))
                drawable != null -> Icon(painterResource(drawable), null, tint = ink, modifier = Modifier.size(24.dp))
            }
        }
        Text(
            item.label, style = MaterialTheme.typography.labelSmall, fontSize = 10.5.sp, lineHeight = 13.sp, color = ink, maxLines = 1, softWrap = false,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium, overflow = TextOverflow.Ellipsis,
        )
    }
}
