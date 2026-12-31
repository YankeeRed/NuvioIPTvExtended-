/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.nuvio.mobilemedia.HiFiBlue

private val Steel = Color(0xFFDFE3E8)
private val SteelEdge = Color(0xFF4A4E54)
private val chrome = arrayOf(0f to Color(0xFF6B7077), .3f to Color.White, .55f to Color(0xFFC3C8CE), 1f to Color(0xFF565B61))
private val brushed = arrayOf(0f to Color(0xFFF3F5F7), .45f to Color(0xFF9AA0A7), .6f to Color(0xFFD5D9DD), 1f to Color(0xFF7A8087))
private val rubber = arrayOf(0f to Color(0xFF0D0E10), .3f to Color(0xFF70767E), .6f to Color(0xFF2B2E33), 1f to Color(0xFF0A0B0C))
private val black = arrayOf(0f to Color(0xFF3A3E44), .5f to Color(0xFF202327), 1f to Color(0xFF0E0F11))

// All of it is drawn around the pivot at 0, 0 with the arm hanging down; one unit is a dp on a 411 dp wide phone.
private val tube = Path().apply { moveTo(0f, 0f); lineTo(0f, 92f); cubicTo(0f, 142f, 25f, 148f, 25f, 194f); cubicTo(25f, 224f, 15f, 238f, 9f, 252f) }
private val shell = Path().apply {
    moveTo(-5f, 4f); lineTo(5f, 4f); lineTo(10.5f, 13f); lineTo(10.5f, 42f); quadraticTo(10.5f, 45f, 7.5f, 45f); lineTo(-7.5f, 45f); quadraticTo(-10.5f, 45f, -10.5f, 42f)
    lineTo(-10.5f, 13f); close()
}
private val fingerLift = Path().apply { moveTo(10f, 34f); quadraticTo(20f, 34f, 23f, 40f) }

/** Where the head sits at the end of the tube, and how it is turned to follow the groove. */
private val headAt = Offset(8f, 256f)
private const val HEAD_TURN = 27f
// The arm on the first groove, on the last one beside the label, and lifted clear of the record.
private const val FIRST_GROOVE = 13.2f
private const val LAST_GROOVE = 29f
private const val CLEAR = -2.7f

/** How the arm is turned: over the record as far as the song is ([along] 0 to 1), or up and out of the way. */
internal fun armAngle(along: Float, lift: Float): Float = (FIRST_GROOVE + (LAST_GROOVE - FIRST_GROOVE) * along.coerceIn(0f, 1f)).let { it + (CLEAR - it) * lift }

/** A chrome arm on its bearing, with the weight behind it and the needle on the record. [lift] 1 is clear of the record. */
internal fun DrawScope.toneArm(pivot: Offset, lift: Float, along: Float) = translate(pivot.x, pivot.y) {
    soft(3f) { grow, alpha -> drawCircle(Color.Black.copy(alpha = alpha * .5f), 36f + grow, Offset(0f, 3f)) }
    drawCircle(Brush.radialGradient(listOf(Color(0xFF4B4F56), Color(0xFF17181B)), Offset(-11f, -15f), 50f), 37f, Offset.Zero)
    drawCircle(Color(0xFF55595F), 37f, Offset.Zero, style = Stroke(1f))
    drawCircle(Color.Black.copy(alpha = .6f), 30f, Offset.Zero, style = Stroke(1f))
    for (x in floatArrayOf(-23.6f, 23.6f)) for (y in floatArrayOf(-23.6f, 23.6f)) drawCircle(Color(0xFF8D939B), 2.2f, Offset(x, y))
    disc(23f)

    val angle = armAngle(along, lift)
    // Further from its shadow while it is up.
    translate(9f + 7f * lift, 8f + 7f * lift) { rotate(angle, Offset.Zero) { shadow() } }
    rotate(angle, Offset.Zero) {
        weight()
        listOf(Color(0xFF5D6269) to 9.5f, Color(0xFFA9AFB6) to 7.6f, Steel to 5f, Color.White to 1.6f).forEachIndexed { i, (color, wide) ->
            translate(floatArrayOf(0f, -.2f, -.8f, -1.6f)[i], 0f) { drawPath(tube, color, style = Stroke(wide)) }
        }
        plate(Offset(-7f, 24f), Size(14f, 13f), 2f, chrome)
        translate(headAt.x, headAt.y) { rotate(HEAD_TURN, Offset.Zero) { head() } }
        drawRoundRect(Brush.verticalGradient(0f to Color(0xFFEEF0F3), .5f to Color(0xFFA4AAB1), 1f to Color(0xFF5D6269), startY = -9f, endY = 9f), Offset(-19f, -9f), Size(38f, 18f), CornerRadius(4f))
        drawRoundRect(SteelEdge, Offset(-19f, -9f), Size(38f, 18f), CornerRadius(4f), style = Stroke(.8f))
        disc(10.5f)
        drawCircle(Color(0xFF2B2D31), 3.2f, Offset.Zero)
        drawLine(Color(0xFFAAAAAA), Offset(-2.2f, 0f), Offset(2.2f, 0f), .7f)
    }
}

private fun DrawScope.disc(radius: Float) {
    drawCircle(Brush.linearGradient(*brushed, start = Offset(-radius, -radius), end = Offset(radius, radius)), radius, Offset.Zero)
    drawCircle(SteelEdge, radius, Offset.Zero, style = Stroke(.8f))
}

private fun DrawScope.plate(at: Offset, size: Size, corner: Float, colors: Array<Pair<Float, Color>>, edge: Color = SteelEdge) {
    drawRoundRect(Brush.horizontalGradient(*colors, startX = at.x, endX = at.x + size.width), at, size, CornerRadius(corner))
    drawRoundRect(edge, at, size, CornerRadius(corner), style = Stroke(.7f))
}

private fun DrawScope.weight() {
    plate(Offset(-4f, -52f), Size(8f, 40f), 0f, chrome)
    plate(Offset(-15f, -56f), Size(30f, 27f), 3f, rubber, Color(0xFF0A0A0B))
    for (i in 0..8) drawLine(Color.Black.copy(alpha = .5f), Offset(-12f + 3f * i, -54f), Offset(-12f + 3f * i, -36f), .7f)
    drawLine(Color(0xB3C9CDD2), Offset(-15f, -34f), Offset(15f, -34f), .7f)
    drawLine(Color(0xB3C9CDD2), Offset(-15f, -31.6f), Offset(15f, -31.6f), .7f)
}

/** The head: its collar, the black shell with two screws, the blue cartridge with the needle, and the lift for a finger. */
private fun DrawScope.head() {
    drawPath(fingerLift, SteelEdge, style = Stroke(3f, cap = StrokeCap.Round))
    drawPath(fingerLift, Steel, style = Stroke(1.6f, cap = StrokeCap.Round))
    plate(Offset(-6.5f, -7f), Size(13f, 11f), 2f, chrome)
    drawPath(shell, Brush.horizontalGradient(*black, startX = -10.5f, endX = 10.5f), style = Fill)
    drawPath(shell, Color(0xFF070708), style = Stroke(.8f))
    drawLine(Color(0xB38D939B), Offset(-9f, 14f), Offset(-9f, 42f), .8f)
    for (x in floatArrayOf(-5f, 5f)) {
        drawCircle(Color(0xFFC9CDD2), 2f, Offset(x, 20f))
        drawLine(Color(0xFF444444), Offset(x - 1.2f, 20f), Offset(x + 1.2f, 20f), .5f)
    }
    drawRoundRect(HiFiBlue, Offset(-7.5f, 27f), Size(15f, 20f), CornerRadius(1.6f))
    drawRoundRect(Color.White.copy(alpha = .28f), Offset(-7.5f, 27f), Size(4f, 20f), CornerRadius(1.6f))
    drawRect(Steel, Offset(-2f, 45f), Size(4f, 5f))
}

private fun DrawScope.shadow() = soft(3f) { grow, alpha ->
    val dark = Color.Black.copy(alpha = alpha * .5f)
    drawPath(tube, dark, style = Stroke(9f + 2f * grow))
    drawRoundRect(dark, Offset(-15f - grow, -56f - grow), Size(30f + 2f * grow, 27f + 2f * grow), CornerRadius(4f + grow))
    translate(headAt.x, headAt.y) { rotate(HEAD_TURN, Offset.Zero) { drawRoundRect(dark, Offset(-10f - grow, -grow), Size(20f + 2f * grow, 46f + 2f * grow), CornerRadius(4f + grow)) } }
}

/** A soft edge without blurring: the same shape a few times, wider and fainter. */
private inline fun soft(reach: Float, draw: (grow: Float, alpha: Float) -> Unit) {
    for (i in -2..2) draw(reach * i / 2f, .3f)
}
