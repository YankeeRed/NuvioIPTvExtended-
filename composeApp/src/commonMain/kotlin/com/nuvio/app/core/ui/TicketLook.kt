package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.Image
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.bebas_neue_regular
import org.jetbrains.compose.resources.Font

/** True while the app wears the ticket look: Home as tickets, tall titles and the joined bottom bar. */
val LocalTicketLook = staticCompositionLocalOf { false }

/** The five colors of the ticket look. */
data class TicketPalette(val background: Color, val card: Color, val accent: Color, val text: Color, val muted: Color) {
    /** What stands on [accent]. */
    val onAccent: Color get() = background

    companion object {
        /** Everything outside Home, and Home while no picture has given its colors yet. */
        val Amber = TicketPalette(Color(0xFF14110C), Color(0xFF241F15), Color(0xFFFFB52E), Color(0xFFF3EAD8), Color(0xFFA89F8C))
        val Live = TicketPalette(Color(0xFF0B0F1C), Color(0xFF171E36), Color(0xFFFF8F3F), Color(0xFFF3F1FF), Color(0xFF9AA2BD))
    }
}

internal fun TicketPalette.toThemePalette(): ThemeColorPalette = ThemeColorPalette(
    secondary = accent,
    secondaryVariant = accent,
    nativeAccentHex = "#" + (accent.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0').uppercase(),
    onSecondary = onAccent,
    onSecondaryVariant = onAccent,
    focusRing = accent,
    focusBackground = between(card, accent, 0.18f),
    background = background,
    backgroundElevated = between(background, card, 0.5f),
    backgroundCard = card,
    text = text,
    textMuted = muted,
)

private fun between(a: Color, b: Color, share: Float) = Color(
    red = a.red + (b.red - a.red) * share, green = a.green + (b.green - a.green) * share, blue = a.blue + (b.blue - a.blue) * share,
)

/** Shows [content] in the colors of [palette]. */
@Composable
internal fun TicketThemed(palette: TicketPalette, content: @Composable () -> Unit) {
    val theme = themeFor(palette)
    CompositionLocalProvider(LocalNuvioThemeTokens provides theme.tokens, LocalThemePalette provides theme.palette) {
        MaterialTheme(colorScheme = theme.scheme, typography = MaterialTheme.typography, content = content)
    }
}

/** The tall poster letters of titles in the ticket look. */
internal val TicketFont: FontFamily
    @Composable
    get() = FontFamily(Font(Res.font.bebas_neue_regular))

@Composable
internal fun TicketTitle(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = MaterialTheme.nuvio.colors.textPrimary, maxLines: Int = 1) = Text(
    text = text,
    modifier = modifier,
    color = color,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = TextStyle(fontFamily = TicketFont, fontSize = size, lineHeight = size, letterSpacing = size * 0.02f),
)

// ---- Colors out of a picture ----

/** The colors Home wears now. The bottom bar takes them too. */
internal object HomeTicketColors {
    var palette by mutableStateOf(TicketPalette.Amber)

    private val byPicture = mutableStateMapOf<String, TicketPalette>()

    fun of(url: String?): TicketPalette? = url?.let { byPicture[it] }

    /** Reads the colors of a loaded picture, once for each address. */
    suspend fun learn(url: String, image: Image) {
        if (url in byPicture) return
        val read = withContext(Dispatchers.Default) { runCatching { sampleBackdropPixels(image, 64) }.getOrNull()?.let { ticketPalette(it.pixels) } } ?: return
        if (byPicture.size > 200) byPicture.clear()
        byPicture[url] = read
    }
}

private const val HUES = 24
private const val ENOUGH_COLOR = 0.012f

/** The colors that go with a picture: its strongest hue, dark for the page and bright for what stands out. */
internal fun ticketPalette(pixels: IntArray): TicketPalette {
    if (pixels.isEmpty()) return TicketPalette.Amber
    val weights = FloatArray(HUES)
    val hues = FloatArray(HUES)
    for (argb in pixels) {
        val r = (argb shr 16 and 0xFF) / 255f
        val g = (argb shr 8 and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val value = max(r, max(g, b))
        val spread = value - min(r, min(g, b))
        val saturation = if (value <= 0f) 0f else spread / value
        if (saturation < 0.25f || value < 0.2f) continue
        val sector = when (value) {
            r -> ((g - b) / spread).let { if (it < 0f) it + 6f else it }
            g -> (b - r) / spread + 2f
            else -> (r - g) / spread + 4f
        }
        val hue = (sector * 60f) % 360f
        // Faces and wood are on nearly every picture; they say little about it.
        val weight = saturation * value * if (hue in 15f..40f) 0.6f else 1f
        val at = (hue / 360f * HUES).toInt().coerceIn(0, HUES - 1)
        weights[at] += weight
        hues[at] += weight * hue
    }
    // A hue on the border of two groups counts with its neighbours.
    val best = weights.indices.maxByOrNull { weights[it] + (weights[(it + 1) % HUES] + weights[(it + HUES - 1) % HUES]) / 2f } ?: return TicketPalette.Amber
    if (weights.sum() / pixels.size < ENOUGH_COLOR || weights[best] <= 0f) return TicketPalette.Amber
    return ticketPalette(hues[best] / weights[best])
}

internal fun ticketPalette(hue: Float): TicketPalette {
    val h = ((hue % 360f) + 360f) % 360f
    val card = Color.hsl(h, 0.33f, 0.125f)
    var light = 0.55f
    // Blue and red need to be lighter than yellow to be read as easily.
    while (light < 0.85f && contrast(Color.hsl(h, 0.85f, light), card) < 6.5f) light += 0.02f
    return TicketPalette(
        background = Color.hsl(h, 0.35f, 0.06f),
        card = card,
        accent = Color.hsl(h, 0.85f, light),
        text = Color.hsl(h, 0.6f, 0.95f),
        muted = Color.hsl(h, 0.15f, 0.65f),
    )
}

internal fun contrast(a: Color, b: Color): Float {
    val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
    return (high + 0.05f) / (low + 0.05f)
}

// ---- Shapes ----

/**
 * A ticket: a rounded card with a half circle bitten out of both edges where it tears.
 * [cut] is where the tear line is, from the top of a [horizontal] line or from the start of a vertical one; a negative
 * [cut] counts from the other side.
 */
internal data class TicketShape(val corner: Dp, val notch: Dp, val cut: Dp, val horizontal: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val r = notch.toPx()
        val at = tearAt(size, layoutDirection, cut.toPx(), horizontal)
        val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner.toPx()))) }
        val bites = Path().apply {
            if (horizontal) {
                addOval(Rect(Offset(0f, at), r))
                addOval(Rect(Offset(size.width, at), r))
            } else {
                addOval(Rect(Offset(at, 0f), r))
                addOval(Rect(Offset(at, size.height), r))
            }
        }
        Outline.Generic(Path().apply { op(card, bites, PathOperation.Difference) })
    }
}

private fun tearAt(size: Size, direction: LayoutDirection, cut: Float, horizontal: Boolean): Float {
    val length = if (horizontal) size.height else size.width
    val at = if (cut < 0f) length + cut else cut
    return if (!horizontal && direction == LayoutDirection.Rtl) length - at else at
}

/** The dashed line between the bites of [shape]. */
internal fun Modifier.tearLine(shape: TicketShape, color: Color): Modifier = drawWithContent {
    drawContent()
    val at = tearAt(size, layoutDirection, shape.cut.toPx(), shape.horizontal)
    val gap = shape.notch.toPx() + 4.dp.toPx()
    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
    val (from, to) = if (shape.horizontal) Offset(gap, at) to Offset(size.width - gap, at) else Offset(at, gap) to Offset(at, size.height - gap)
    drawLine(color, from, to, strokeWidth = 1.5.dp.toPx(), pathEffect = dashes)
}

/** The slanted chip of the picked page. */
internal object SlantedShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val lean = min(size.height * 0.22f, size.width / 4f)
        return Outline.Generic(Path().apply {
            moveTo(lean, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - lean, size.height)
            lineTo(0f, size.height)
            close()
        })
    }
}

/** A small label in the accent color, such as Live. */
@Composable
internal fun TicketTag(text: String, modifier: Modifier = Modifier, size: TextUnit) {
    val colors = MaterialTheme.nuvio.colors
    Box(modifier.then(Modifier.drawWithContent {
        drawRoundRect(colors.accent, cornerRadius = CornerRadius(3.dp.toPx()))
        drawContent()
    }).padding(horizontal = 7.dp, vertical = 3.dp)) { TicketTitle(text, size, color = colors.onAccent) }
}
