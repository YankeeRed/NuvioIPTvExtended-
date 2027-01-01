package com.nuvio.app.features.curio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.TicketFont
import com.nuvio.app.features.curio.engine.CurioMoodId

/** Every mood has its own colour, and the page takes on the one that is chosen. */
internal val CurioMoodId.color: Color
    get() = when (this) {
        CurioMoodId.ForYou -> Color(0xFF26B5CE)
        CurioMoodId.FeelGood -> Color(0xFFF2B134)
        CurioMoodId.Cozy -> Color(0xFFE8804A)
        CurioMoodId.Funny -> Color(0xFFA7C534)
        CurioMoodId.Romantic -> Color(0xFFEC5F8A)
        CurioMoodId.Moving -> Color(0xFF5B8DEF)
        CurioMoodId.Scary -> Color(0xFFD8433B)
        CurioMoodId.Thriller -> Color(0xFFE3A008)
        CurioMoodId.Gritty -> Color(0xFF9A8F86)
        CurioMoodId.MindBending -> Color(0xFF9B6CF0)
        CurioMoodId.Strange -> Color(0xFF2FBF8F)
        CurioMoodId.HiddenGems -> Color(0xFF4CC3E8)
        CurioMoodId.Family -> Color(0xFF62B957)
        CurioMoodId.International -> Color(0xFF3F9C9C)
        CurioMoodId.Quick -> Color(0xFFF0744F)
    }

internal val CurioMoodId.icon: ImageVector
    get() = when (this) {
        CurioMoodId.ForYou -> Icons.Default.AutoAwesome
        CurioMoodId.FeelGood -> Icons.Default.SentimentVerySatisfied
        CurioMoodId.Cozy -> Icons.Default.LocalFireDepartment
        CurioMoodId.Funny -> Icons.Default.TheaterComedy
        CurioMoodId.Romantic -> Icons.Default.Favorite
        CurioMoodId.Moving -> Icons.Default.WaterDrop
        CurioMoodId.Scary -> Icons.Default.NightsStay
        CurioMoodId.Thriller -> Icons.Default.Bolt
        CurioMoodId.Gritty -> Icons.Default.LocationCity
        CurioMoodId.MindBending -> Icons.Default.Psychology
        CurioMoodId.Strange -> Icons.Default.BlurOn
        CurioMoodId.HiddenGems -> Icons.Default.Diamond
        CurioMoodId.Family -> Icons.Default.FamilyRestroom
        CurioMoodId.International -> Icons.Default.Public
        CurioMoodId.Quick -> Icons.Default.Timer
    }

/** Black or white, whichever reads best on this colour. */
internal val Color.inkOn: Color
    get() = if (0.299f * red + 0.587f * green + 0.114f * blue > 0.55f) Color(0xFF14161A) else Color.White

/** A tile in its own colour: a mood, or an answer for the dice. */
@Composable
internal fun ColorTile(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    detail: String? = null,
) {
    val ticket = LocalTicketLook.current
    val shape = RoundedCornerShape(if (ticket) 4.dp else 18.dp)
    val strong = if (selected) 0.62f else 0.30f
    Column(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .background(Brush.linearGradient(listOf(color.copy(alpha = strong), color.copy(alpha = strong / 3))))
            .border(BorderStroke(if (selected) 2.dp else 1.dp, color.copy(alpha = if (selected) 1f else 0.35f)), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.onSurface else color, modifier = Modifier.size(22.dp))
        Text(
            label, fontFamily = if (ticket) TicketFont else null, style = MaterialTheme.typography.labelLarge, fontWeight = if (ticket) FontWeight.Normal else FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
            // A longer mood gets smaller letters instead of losing its end.
            maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = if (ticket) 20.sp else MaterialTheme.typography.labelLarge.fontSize, stepSize = 0.5.sp),
        )
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** [items] in rows of [columns] tiles of the same width. */
@Composable
internal fun <T> TileGrid(items: List<T>, columns: Int, tile: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** A small word in a coloured pill. */
@Composable
internal fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.widthIn(max = 260.dp).clip(if (LocalTicketLook.current) RoundedCornerShape(3.dp) else RoundedCornerShape(50)).background(color.copy(alpha = 0.28f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Parts of a whole side by side, with a small gap between them. */
@Composable
internal fun SplitBar(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(if (LocalTicketLook.current) 2.dp else 6.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.filter { it.first > 0f }.forEach { (share, color) -> Box(Modifier.weight(share).height(12.dp).background(color)) }
    }
}
