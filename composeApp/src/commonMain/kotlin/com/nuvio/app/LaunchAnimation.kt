package com.nuvio.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.app_brand_name
import nuvio.composeapp.generated.resources.starfish_blades
import nuvio.composeapp.generated.resources.starfish_body
import nuvio.composeapp.generated.resources.starfish_letters
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** How long the starfish takes to fly in, land and show its name, in seconds. */
internal const val LaunchIntroSeconds = 2.4f

/**
 * The start-up picture: the starfish flies in on its propeller, lands, and its name appears. After that only the
 * propeller turns, until this leaves the screen; it stands in for a loading circle.
 */
@Composable
internal fun LaunchAnimation(playIntro: Boolean, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val intro = remember { Animatable(if (playIntro) 0f else LaunchIntroSeconds) }
    var spinning by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        if (playIntro) {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            withFrameNanos { }
            intro.animateTo(LaunchIntroSeconds, tween((LaunchIntroSeconds * 1_000).toInt(), easing = LinearEasing))
        }
        currentOnFinished()
        // With the phone's animations switched off, the propeller stands still too.
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        var start = -1L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (start < 0) start = now
                spinning = (now - start) / 1_000_000_000f
            }
        }
    }
    StarfishPicture(seconds = { intro.value + spinning }, modifier = modifier)
}

/** One moment of the start-up picture, [seconds] after it began. */
@Composable
internal fun StarfishPicture(seconds: () -> Float, modifier: Modifier = Modifier) {
    val body = imageResource(Res.drawable.starfish_body)
    val blades = imageResource(Res.drawable.starfish_blades)
    val letters = imageResource(Res.drawable.starfish_letters)
    val title = stringResource(Res.string.app_brand_name)
    val measurer = rememberTextMeasurer()
    val by = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.nuvio.colors.textSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Canvas(modifier.semantics { contentDescription = title }) {
        val t = seconds()
        // Drawn in units of a 412 wide phone, smaller when the screen is low (sideways), a little bigger on a tablet.
        val unit = min(size.width / 412f, size.height / 470f).coerceAtMost(density * 1.35f)
        val left = size.width / 2 - StarWidth / 2 * unit
        val top = size.height / 2 - 210f * unit

        val arrived = 1f - (1f - part(t, 0f, 1.05f)).pow(3)
        val away = (1f - arrived) * (top + StarHeight * unit)
        val sway = (1f - arrived) * 9f * sin(t * 7f)
        val landed = t - 1f
        val squash = if (landed > 0f) 1f - 0.13f * exp(-5.5f * landed) * sin(landed * 15f) else 1f
        withTransform({
            translate(left + sway * 3f * unit, top - away)
            val feet = Offset(StarWidth / 2 * unit, StarHeight * 0.98f * unit)
            rotate(sway, feet)
            scale(2f - squash, squash, feet)
        }) {
            val star = Size(StarWidth * unit, StarHeight * unit)
            propeller(blades, star, unit, t)
            picture(body, star)
            glassesGlint(star, part(t, 1.35f, 1.9f))
        }

        name(letters, unit, top + 316f * unit, t)
        val shown = part(t, 1.7f, 2.1f)
        if (shown > 0f) {
            // Sized with the picture, so it never runs into the name.
            val line = measurer.measure("by YankeeRed", by, density = Density(unit, 1f))
            drawText(line, topLeft = Offset((size.width - line.size.width) / 2f, top + 402f * unit), alpha = shown)
        }
    }
}

private const val StarWidth = 280f
private const val StarHeight = 290.6f

/** How far [t] is between [from] and [to], 0 to 1. */
private fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun DrawScope.picture(image: ImageBitmap, to: Size) = drawImage(
    image,
    dstSize = IntSize(to.width.toInt(), to.height.toInt()),
    filterQuality = FilterQuality.Medium,
)

/** The propeller seen from the side: turning makes it look narrower and wider. Fast while flying, easy afterwards. */
private fun DrawScope.propeller(blades: ImageBitmap, star: Size, unit: Float, t: Float) {
    val hub = Offset(star.width * 0.469f, star.height * 0.121f)
    val turn = if (t < 1.1f) t * 30f else 33f + (t - 1.1f) * 11f
    val blur = if (t < 1.1f) 1f else (1f - (t - 1.1f) * 1.2f).coerceAtLeast(0.35f)
    withTransform({ rotate(-12f, hub); scale(1f, 0.271f, hub) }) {
        val radius = 118f * unit
        val steel = Color(0xFFDFE6EC)
        drawCircle(
            Brush.radialGradient(0.3f to steel.copy(alpha = 0f), 0.75f to steel.copy(alpha = 0.33f * blur), 1f to steel.copy(alpha = 0f), center = hub, radius = radius),
            radius, hub,
        )
    }
    val width = cos(turn).let { if (abs(it) < 0.08f) 0.08f else it }
    withTransform({
        rotate(-12f, hub)
        scale(width, 1f, hub)
        rotate(12f, hub)
    }) { picture(blades, star) }
}

/** Light sliding over the sunglasses. */
private fun DrawScope.glassesGlint(star: Size, moved: Float) {
    if (moved <= 0f || moved >= 1f) return
    fun lens(vararg points: Float) = Path().apply {
        points.toList().chunked(2).forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(star.width * x, star.height * y) else lineTo(star.width * x, star.height * y)
        }
        close()
    }
    val lenses = lens(0.313f, 0.506f, 0.321f, 0.486f, 0.412f, 0.482f, 0.452f, 0.485f, 0.466f, 0.497f, 0.462f, 0.541f, 0.449f, 0.571f, 0.423f, 0.589f, 0.364f, 0.589f, 0.335f, 0.575f, 0.319f, 0.548f)
    lenses.addPath(lens(0.540f, 0.499f, 0.552f, 0.485f, 0.595f, 0.482f, 0.682f, 0.486f, 0.693f, 0.499f, 0.688f, 0.541f, 0.671f, 0.571f, 0.642f, 0.589f, 0.587f, 0.589f, 0.558f, 0.573f, 0.544f, 0.541f))
    val x = star.width * (moved * 1.1f - 0.12f)
    val half = star.width * 0.1f
    clipPath(lenses) {
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.8f), 1f to Color.Transparent,
                start = Offset(x - half, 0f), end = Offset(x + half, half * 0.54f),
            ),
            size = star,
        )
    }
}

/** The name, uncovered from left to right, with a golden light passing over it once. */
private fun DrawScope.name(letters: ImageBitmap, unit: Float, top: Float, t: Float) {
    val uncovered = 1f - (1f - part(t, 1.15f, 1.75f)).pow(3)
    if (uncovered <= 0f) return
    val wide = Size(310f * unit, 71.4f * unit)
    val left = (size.width - wide.width) / 2
    val light = part(t, 1.7f, 2.35f)
    withTransform({ translate(left, top) }) {
        clipRect(right = wide.width * uncovered, bottom = wide.height) {
            val glowing = light > 0f && light < 1f
            // Its own layer, so the light only falls on the letters.
            if (glowing) drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, wide), Paint()) }
            picture(letters, wide)
            if (glowing) {
                val x = wide.width * (light * 1.5f - 0.18f)
                val half = wide.width * 0.17f
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent, 0.45f to Color(0xFFFFB52E), 0.62f to Color.White, 1f to Color.Transparent,
                        start = Offset(x - half, 0f), end = Offset(x + half, half * 0.54f),
                    ),
                    size = wide, blendMode = BlendMode.SrcAtop,
                )
                drawIntoCanvas { it.restore() }
            }
        }
    }
}
