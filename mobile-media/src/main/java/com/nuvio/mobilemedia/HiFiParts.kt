package com.nuvio.mobilemedia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.mobilemedia.music.MusicArtwork

// The amplifier's parts: metal panels, sunken displays with blue letters, keys, rocker switches and knobs.

private val PanelTop = Color(0xFF2B2D31)
private val PanelBottom = Color(0xFF1B1C1F)
private val KeyColor = Color(0xFF33353A)
private val KeyInk = Color(0xFFC9CCD2)
internal val DisplayGround = Color(0xFF07090B)

/** A metal panel with light along its top edge. */
internal fun Modifier.ampPanel(radius: Dp = 8.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return shadow(5.dp, shape).clip(shape).background(Brush.verticalGradient(listOf(PanelTop, PanelBottom)))
        .drawWithContent {
            drawContent()
            drawRect(Color.White.copy(alpha = .2f), size = Size(size.width, 1.dp.toPx()))
        }
}

/** A display sunk into the panel. */
internal fun Modifier.lcdPanel(radius: Dp = 6.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(DisplayGround).border(1.dp, Color.White.copy(alpha = .07f), shape)
}

/** One line of a list on the display: lines under each other make up the display. */
internal fun Modifier.lcdLine(first: Boolean = false, last: Boolean = false): Modifier {
    val shape = RoundedCornerShape(if (first) 6.dp else 0.dp, if (first) 6.dp else 0.dp, if (last) 6.dp else 0.dp, if (last) 6.dp else 0.dp)
    return clip(shape).background(DisplayGround).drawWithContent {
        drawContent()
        if (!first) drawRect(Color.White.copy(alpha = .07f), Offset(10.dp.toPx(), 0f), Size(size.width - 20.dp.toPx(), 1.dp.toPx()))
    }
}

/** A key: raised, or lit and pressed in when [on]. */
internal fun Modifier.hifiKey(on: Boolean = false, radius: Dp = 5.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return if (on) clip(shape).background(DisplayGround).border(1.dp, HiFiBlue.copy(alpha = .4f), shape)
    else clip(shape).background(KeyColor).drawWithContent {
        drawContent()
        drawRect(Color.White.copy(alpha = .16f), size = Size(size.width, 1.dp.toPx()))
        drawRect(Color.Black, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
    }
}

/** Letters on a display, with their glow. */
@Composable
internal fun LcdText(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 21.sp, color: Color = HiFiBlue, maxLines: Int = 1, upper: Boolean = true, align: TextAlign? = null,
) = Text(
    if (upper) text.uppercase() else text, modifier, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align,
    style = TextStyle(fontFamily = DisplayFont, fontSize = size, lineHeight = size * 1.05f, shadow = Shadow(color.copy(alpha = .55f), Offset.Zero, 10f)),
)

/** A key of the amplifier with its label and picture. */
@Composable
internal fun HiFiKey(
    label: String?, modifier: Modifier = Modifier, on: Boolean = false, icon: ImageVector? = null, description: String? = null, height: Dp = 40.dp,
    tint: Color? = null, onClick: () -> Unit,
) {
    val ink = tint ?: if (on) HiFiBlue else KeyInk
    Row(
        modifier.heightIn(min = height).hifiKey(on).clickable(role = Role.Button, onClick = onClick).semantics { selected = on }
            .padding(horizontal = if (label == null) 11.dp else 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, description, Modifier.size(20.dp), tint = ink)
        if (label != null) Text(label, color = ink, fontFamily = BarlowFont, fontSize = 17.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A square on/off switch that rocks to the lit side. */
@Composable
internal fun Rocker(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val lit = MaterialTheme.colorScheme.primary
    Box(
        modifier.alpha(if (enabled) 1f else .4f)
            .then(if (onChange != null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange) else Modifier)
            .size(52.dp, 26.dp).clip(RoundedCornerShape(4.dp)).background(DisplayGround)
            .border(1.dp, if (checked) lit.copy(alpha = .55f) else Color.White.copy(alpha = .12f), RoundedCornerShape(4.dp)).padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.width(23.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (checked) lit else Color(0xFF4B4E55))) }
}

/** The on/off switch of Music and Free-Tube: a rocker in their looks, Android's own otherwise. */
@Composable
internal fun MediaSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    if (LocalMediaSkin.current == MediaSkin.PLAIN) Switch(checked, onChange, enabled = enabled) else Rocker(checked, onChange, enabled = enabled)
}

/** The main button of a page: lit in the section's color. */
@Composable
internal fun MediaButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (LocalMediaSkin.current == MediaSkin.PLAIN) Button(onClick, modifier, enabled, content = content)
    else Button(onClick, modifier, enabled, shape = RoundedCornerShape(5.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp), content = content)
}

/** A knob whose pointer shows where [place] (0 to 1) is. */
@Composable
internal fun HiFiKnob(place: Float, modifier: Modifier = Modifier, size: Dp = 36.dp) = Canvas(modifier.size(size)) {
    val metal = listOf(0xFF55585F, 0xFFA5A9B0, 0xFF55585F, 0xFF33353A, 0xFF55585F, 0xFFA5A9B0, 0xFF55585F, 0xFF33353A, 0xFF55585F).map { Color(it) }
    drawCircle(Brush.sweepGradient(metal, center))
    drawCircle(Color.Black.copy(alpha = .4f), this.size.minDimension / 2f - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    rotate(-135f + 270f * place.coerceIn(0f, 1f)) {
        drawLine(HiFiBlue, center, Offset(center.x, 3.dp.toPx()), 3.dp.toPx())
    }
}

/** The scale of a radio dial: small lines, every fifth one long. */
internal fun DrawScope.dialScale(top: Float, long: Float, color: Color, steps: Int = 40) {
    for (i in 0..steps) {
        val x = 1.dp.toPx() + (size.width - 2.dp.toPx()) * i / steps
        drawLine(color.copy(alpha = if (i % 5 == 0) .75f else .45f), Offset(x, top), Offset(x, top + if (i % 5 == 0) long else long * .55f), (if (i % 5 == 0) 2.dp else 1.5.dp).toPx())
    }
}

/** The red needle over the dial, with its glow. */
internal fun DrawScope.dialNeedle(x: Float, top: Float, bottom: Float, wide: Boolean = false) {
    val at = x.coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
    drawLine(HiFiRed.copy(alpha = .3f), Offset(at, top), Offset(at, bottom), (if (wide) 13.dp else 9.dp).toPx())
    drawLine(HiFiRed, Offset(at, top), Offset(at, bottom), (if (wide) 5.dp else 3.5.dp).toPx())
}

/** The three bars that say a song of the list is playing. */
@Composable
internal fun PlayingBars(modifier: Modifier = Modifier, color: Color = HiFiBlue) = Canvas(modifier.size(22.dp, 18.dp)) {
    listOf(.42f, .85f, .6f).forEachIndexed { i, h ->
        drawRect(color, Offset(1.dp.toPx() + i * 7.dp.toPx(), size.height * (1f - h)), Size(5.dp.toPx(), size.height * h))
    }
}

/** A piece of the hi-fi with a cover: the name on its display, a line under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HiFiModule(
    cover: String?, title: String, sub: String, modifier: Modifier = Modifier, width: Dp? = 146.dp, ratio: Float = 1f, onHold: (() -> Unit)? = null, picture: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Column(modifier.then(if (width != null) Modifier.width(width) else Modifier).ampPanel(6.dp).combinedClickable(onClick = onClick, onLongClick = onHold).padding(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
            if (picture != null) picture() else MusicArtwork(cover, Modifier.fillMaxSize(), cornerRadius = 3.dp, artworkPx = 360)
        }
        LcdText(title, Modifier.padding(top = 7.dp).fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(DisplayGround).padding(horizontal = 7.dp, vertical = 2.dp), size = 20.sp)
        Text(sub, Modifier.padding(start = 2.dp, end = 2.dp, top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The heading of a row in Music: tall letters, and what can be done with the row at the end. */
@Composable
internal fun HiFiHeading(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, fontFamily = AntonFont, fontSize = 22.sp, lineHeight = 29.sp, letterSpacing = .3.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (action != null) Text(action, Modifier.clip(RoundedCornerShape(5.dp)).clickable(onClick = onAction).padding(horizontal = 6.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.primary, fontFamily = BarlowFont, fontSize = 17.sp)
    }
}

/** A song of a list on the display: its number, cover, name and length. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LcdSongLine(
    number: Int, title: String, sub: String?, cover: String?, length: String?, modifier: Modifier = Modifier, playing: Boolean = false, showCover: Boolean = true,
    onHold: (() -> Unit)? = null, onClick: () -> Unit, end: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).combinedClickable(onClick = onClick, onLongClick = onHold).padding(start = 11.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(Modifier.defaultMinSize(minWidth = 25.dp)) { if (playing) PlayingBars() else LcdText("%02d".format(number), size = 23.sp) }
        if (showCover) MusicArtwork(cover, Modifier.size(42.dp), cornerRadius = 2.dp, iconSize = 18.dp, artworkPx = 200)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (playing) HiFiBlue else colors.onSurface, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, color = colors.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!length.isNullOrBlank()) LcdText(length, size = 21.sp)
        end()
    }
}

/** A group of settings: an amplifier panel, or a brown card on Free-Tube. */
@Composable
internal fun SkinCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(14.dp), content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().then(if (film) Modifier.clip(RoundedCornerShape(6.dp)).background(FilmBrown) else Modifier.ampPanel()).padding(padding), content = content)

/** The light that says something is connected or on. */
@Composable
internal fun StatusLed(on: Boolean, modifier: Modifier = Modifier) = Canvas(modifier.size(10.dp)) {
    if (on) drawCircle(HiFiLed.copy(alpha = .25f))
    drawCircle(if (on) HiFiLed else Color(0xFF4B4E55), size.minDimension * .32f)
}

/** The keys of Music's bottom row. */
@Composable
internal fun HiFiBarKey(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (on) HiFiBlue else KeyInk
    Column(
        modifier.fillMaxHeight().hifiKey(on).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Text(label, color = ink, fontFamily = BarlowFont, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal val HiFiBarGround = Brush.verticalGradient(listOf(PanelTop, PanelBottom))
