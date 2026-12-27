package com.nuvio.app.features.curio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.curio.engine.CurioPick
import kotlin.math.abs

/** Where the dots of a side are, as parts of its width and height. */
internal fun dieDots(side: Int): List<Pair<Float, Float>> {
    val low = 0.26f
    val mid = 0.5f
    val high = 0.74f
    val middle = listOf(mid to mid)
    val two = listOf(low to high, high to low)
    val four = two + listOf(low to low, high to high)
    return when (side) {
        1 -> middle
        2 -> two
        3 -> two + middle
        4 -> four
        5 -> four + middle
        else -> four + listOf(low to mid, high to mid)
    }
}

@Composable
internal fun Die(side: Int, color: Color, rolling: Boolean, modifier: Modifier = Modifier) {
    // Only turns while it rolls, so nothing is drawn for a die that lies still.
    val angle = if (rolling) {
        val turn by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Restart))
        turn
    } else {
        -12f
    }
    Canvas(modifier.size(76.dp).graphicsLayer { rotationZ = angle }) {
        val corner = CornerRadius(size.width * 0.22f)
        drawRoundRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(0f, size.height * 0.05f), size = size, cornerRadius = corner)
        drawRoundRect(Brush.linearGradient(listOf(lerp(color, Color.White, 0.25f), lerp(color, Color.Black, 0.25f))), cornerRadius = corner)
        dieDots(side).forEach { (x, y) -> drawCircle(color.inkOn, radius = size.width * 0.085f, center = Offset(size.width * x, size.height * y)) }
    }
}

/** A hand of covers with the die in front of it. */
@Composable
internal fun DiceHand(covers: List<CurioPick>, side: Int, color: Color, rolling: Boolean) {
    Box(Modifier.fillMaxWidth().height(224.dp), contentAlignment = Alignment.TopCenter) {
        val middle = (covers.size - 1) / 2f
        covers.forEachIndexed { index, pick ->
            val off = index - middle
            Cover(
                pick,
                Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    translationX = off * 44.dp.toPx()
                    translationY = 14.dp.toPx() + abs(off) * 7.dp.toPx()
                    rotationZ = off * 9f
                }.size(width = 104.dp, height = 156.dp),
            )
        }
        Die(side, color, rolling, Modifier.align(Alignment.BottomCenter))
    }
}
