package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_search_clear
import nuvio.composeapp.generated.resources.ticket_filter_remove
import org.jetbrains.compose.resources.stringResource

internal val TicketFieldHeight = 54.dp

/** A box to type in, lit while it is used. */
@Composable
internal fun TicketSearchField(
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.nuvio.colors
    val focus = LocalFocusManager.current
    val lit = focused || query.isNotEmpty()
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { text ->
            Row(
                Modifier.fillMaxWidth().height(TicketFieldHeight).clip(RoundedCornerShape(5.dp)).background(colors.surfaceCard).drawWithContent {
                    drawContent()
                    val line = 3.dp.toPx()
                    drawRect(if (lit) colors.accent else colors.textPrimary.copy(alpha = 0.13f), Offset(0f, size.height - line), Size(size.width, line))
                }.padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = if (lit) colors.accent else colors.textMuted)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    text()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.compose_search_clear), tint = colors.textMuted)
                }
                trailing()
            }
        },
    )
}

@Composable
internal fun Modifier.ticketChip(on: Boolean, outlined: Boolean): Modifier {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(4.dp)
    return clip(shape).then(
        when {
            on -> Modifier.background(colors.accent.copy(alpha = 0.15f)).border(1.5.dp, colors.accent, shape)
            outlined -> Modifier.border(1.dp, colors.textPrimary.copy(alpha = 0.16f), shape)
            else -> Modifier
        },
    )
}

@Composable
internal fun TicketChip(label: String, selected: Boolean, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val tap = if (onLongClick == null) Modifier.selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
        else Modifier.semantics { this.selected = selected }.combinedClickable(interactionSource = null, indication = null, role = Role.Tab, onLongClick = onLongClick, onClick = onClick)
    Box(Modifier.height(48.dp).then(tap), Alignment.Center) {
        Text(
            label, Modifier.ticketChip(selected, outlined = true).padding(horizontal = 13.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge, color = if (selected) colors.accent else colors.textMuted, maxLines = 1,
        )
    }
}

/** A filter that is on. A tap takes it away. */
@Composable
internal fun TicketFilterChip(label: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Box(Modifier.height(48.dp).clickable(role = Role.Button, onClick = onRemove), Alignment.Center) {
        Row(
            Modifier.ticketChip(on = true, outlined = true).padding(start = 13.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.accent, maxLines = 1)
            Icon(Icons.Rounded.Close, stringResource(Res.string.ticket_filter_remove), Modifier.size(15.dp), tint = colors.accent)
        }
    }
}

/** A ticket that tears in several places; [cuts] say where, as parts of the width. */
private data class PartsShape(val cuts: List<Float>, val notch: Dp) : Shape {
    fun places(width: Float, direction: LayoutDirection) = cuts.map { if (direction == LayoutDirection.Rtl) width * (1f - it) else width * it }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(4.dp.toPx()))) }
        val bites = Path().apply {
            places(size.width, layoutDirection).forEach { at ->
                addOval(Rect(Offset(at, 0f), notch.toPx()))
                addOval(Rect(Offset(at, size.height), notch.toPx()))
            }
        }
        Outline.Generic(Path().apply { op(card, bites, PathOperation.Difference) })
    }
}

/** One part of a [PartsTicket]: what it is about, and what is picked. A tap offers [options], or does [onOpen]. */
internal class TicketPart(
    /** Above the choices. */
    val title: String,
    val name: String,
    val label: String,
    val selectedKey: String? = null,
    val options: List<NuvioDropdownOption> = emptyList(),
    val enabled: Boolean = true,
    val lit: Boolean = false,
    val onOpen: (() -> Unit)? = null,
    val onSelected: (NuvioDropdownOption) -> Unit = {},
)

/** A card as a ticket in parts, that tears between them. [shares] are their parts of the width, and add up to 1. */
@Composable
internal fun Modifier.partsTicket(shares: List<Float>): Modifier {
    val colors = MaterialTheme.nuvio.colors
    val line = colors.accent.copy(alpha = 0.75f)
    val shape = remember(shares) { PartsShape(if (shares.size < 2) emptyList() else shares.dropLast(1).runningReduce(Float::plus), 8.dp) }
    return clip(shape).background(colors.surfaceCard).drawWithContent {
        drawContent()
        val gap = shape.notch.toPx() + 4.dp.toPx()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
        shape.places(size.width, layoutDirection).forEach { at ->
            drawLine(line, Offset(at, gap), Offset(at, size.height - gap), strokeWidth = 1.5.dp.toPx(), pathEffect = dashes)
        }
    }
}

/** Several choices on one ticket. [shares] are their parts of the width, and add up to 1. */
@Composable
internal fun PartsTicket(parts: List<TicketPart>, shares: List<Float>, modifier: Modifier = Modifier, thin: Boolean = false) {
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(modifier.fillMaxWidth().height((if (thin) 48.dp else 70.dp) * scale).partsTicket(shares)) {
        parts.forEachIndexed { index, part -> PartOfTicket(part, shares[index], thin) }
    }
}

@Composable
internal fun RowScope.PartOfTicket(part: TicketPart, share: Float, thin: Boolean) {
    val colors = MaterialTheme.nuvio.colors
    NuvioDropdown(part.title, part.selectedKey, part.options, part.onSelected) { open ->
        Column(
            Modifier.weight(share).fillMaxHeight().clickable(enabled = part.enabled, onClickLabel = part.title, role = Role.DropdownList, onClick = part.onOpen ?: open).padding(start = 12.dp, end = 7.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (!thin) Text(part.name, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(part.label, if (thin) 19.sp else 21.sp, Modifier.weight(1f).padding(top = 2.dp), when { !part.enabled -> colors.textMuted; part.lit -> colors.accent; else -> colors.textPrimary })
                if (part.enabled) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(17.dp), tint = colors.textMuted)
            }
        }
    }
}

/** A poster that is a ticket: under the tear line [left] and [right] say what there is of it. */
@Composable
internal fun PosterTicket(left: String, right: String, modifier: Modifier = Modifier, onClick: (() -> Unit)?, onLongClick: (() -> Unit)?, picture: @Composable () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val stub = 32.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val shape = TicketShape(corner = 4.dp, notch = 7.dp, cut = -stub, horizontal = true)
    Column(
        modifier.fillMaxWidth().clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent.copy(alpha = 0.75f))
            .posterCardClickable(onClick = onClick, onLongClick = onLongClick, zoomCornerRadius = 4.dp),
    ) {
        picture()
        Row(Modifier.fillMaxWidth().height(stub).padding(start = 9.dp, end = 9.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TicketTitle(left, 17.sp)
            Box(Modifier.weight(1f).padding(start = 6.dp), Alignment.CenterEnd) { TicketTitle(right, 17.sp, color = colors.accent) }
        }
    }
}

/** A mark on a picture in the ticket look, such as the lock of what stays after watching. */
@Composable
internal fun TicketMark(icon: ImageVector, description: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Box(modifier.size(24.dp).clip(RoundedCornerShape(3.dp)).background(colors.accent), Alignment.Center) {
        Icon(icon, description, Modifier.size(16.dp), tint = colors.onAccent)
    }
}

/** How far something is, along the bottom of a ticket. */
@Composable
internal fun TicketProgress(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.55f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight().background(MaterialTheme.nuvio.colors.accent))
    }
}

/** A number, year or word with what it is. */
internal class TicketFact(val number: String, val about: String)

/** Facts beside each other on one ticket. */
@Composable
internal fun FactsTicket(facts: List<TicketFact>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    val colors = MaterialTheme.nuvio.colors
    Row(modifier.fillMaxWidth().height(64.dp).partsTicket(facts.map { 1f / facts.size })) {
        facts.forEach { fact ->
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(horizontal = 9.dp).semantics(mergeDescendants = true) { },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.height(29.dp), Alignment.Center) {
                    BasicText(
                        fact.number, style = TextStyle(color = colors.textPrimary, fontFamily = TicketFont, letterSpacing = 0.02.em), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 26.sp, stepSize = 1.sp),
                    )
                }
                Text(fact.about, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
