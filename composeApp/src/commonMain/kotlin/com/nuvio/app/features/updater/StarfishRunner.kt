package com.nuvio.app.features.updater

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.themePalette
import kotlinx.coroutines.currentCoroutineContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.starfish_runner
import org.jetbrains.compose.resources.imageResource
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** How long the install window waits at most, so the starfish has fallen before it covers the app. */
internal const val StarfishFallMillis = 2_200L

/**
 * The starfish running along a road while an update downloads: where it is shows how far the download is.
 * When [done], it runs to the end, trips and falls flat on its face, and stays there.
 */
@Composable
internal fun StarfishRunner(progress: Float, done: Boolean, modifier: Modifier = Modifier) {
    val finished by rememberUpdatedState(done)
    val along = remember { Animatable(0f) }
    var step by remember { mutableIntStateOf(RestingStep) }
    var fallen by remember { mutableFloatStateOf(-1f) }
    var still by remember { mutableStateOf(false) }
    val target = if (done) 1f else progress.coerceIn(0f, 1f)
    LaunchedEffect(target) {
        along.animateTo(target, tween((abs(target - along.value) * 1_200).toInt().coerceIn(150, 700), easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        // With the phone's animations switched off it only moves along, and lies there at the end.
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) {
            still = true
            return@LaunchedEffect
        }
        var start = -1L
        while (!(finished && along.value >= 1f && step % RunFrames in TripStep..TripStep + 1)) {
            withInfiniteAnimationFrameNanos { now ->
                if (start < 0) start = now
                step = ((now - start) * 30 / 1_000_000_000L).toInt()
            }
        }
        start = -1L
        while (fallen < FallSeconds) {
            withInfiniteAnimationFrameNanos { now ->
                if (start < 0) start = now
                fallen = (now - start) / 1_000_000_000f
            }
        }
    }
    StarfishRoad(along = { along.value }, step = { step }, fallen = { if (still && done) FallSeconds else fallen }, modifier = modifier)
}

/** One moment of it: [along] the road from 0 to 1, the running [step], and how many seconds ago it tripped (below 0: not yet). */
@Composable
internal fun StarfishRoad(along: () -> Float, step: () -> Int, fallen: () -> Float, modifier: Modifier = Modifier) {
    val frames = imageResource(Res.drawable.starfish_runner)
    val road = MaterialTheme.nuvio.colors.background
    val line = MaterialTheme.nuvio.colors.textSecondary.copy(alpha = 0.45f)
    val passed = MaterialTheme.themePalette.accentBrush()
    Canvas(modifier.fillMaxWidth().height(83.dp)) {
        val dp = density
        val fell = fallen()
        val ground = size.height - 11f * dp
        val feet = (34f + (size.width / dp - 124f - 34f).coerceAtLeast(0f) * along()) * dp
        val star = feet + slide(fell) * dp

        drawRect(road, Offset(0f, ground - 5f * dp), Size(size.width, size.height - ground + 5f * dp))
        dashes(line, null, ground, size.width)
        dashes(line, passed, ground, if (fell >= 0f) size.width else feet - 12f * dp)

        val lying = ((fell - 0.16f) / 0.36f).coerceIn(0f, 1f)
        val shade = Size((38f + 34f * lying) * dp, 5f * dp)
        drawOval(Color.Black.copy(alpha = 0.35f), Offset(star + 23f * lying * dp - shade.width / 2, ground - 1f * dp), shade)
        dust(step(), fell, feet, ground)

        val cell = if (fell < 0f) step() % RunFrames else RunFrames + fallFrame(fell)
        val scale = dp / CellScale
        drawImage(
            frames,
            srcOffset = IntOffset(cell % CellColumns * CellWidth, cell / CellColumns * CellHeight),
            srcSize = IntSize(CellWidth, CellHeight),
            dstOffset = IntOffset((star - CellFeet * scale).roundToInt(), (ground + 1.3f * dp - CellGround * scale).roundToInt()),
            dstSize = IntSize((CellWidth * scale).roundToInt(), (CellHeight * scale).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** The starfish asleep on its belly, for a page with nothing on it. */
@Composable
internal fun StarfishNap(modifier: Modifier = Modifier) {
    val frames = imageResource(Res.drawable.starfish_runner)
    val sleep = rememberInfiniteTransition(label = "nap")
    val breath by sleep.animateFloat(0f, 1f, infiniteRepeatable(tween(1_900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val text = rememberTextMeasurer()
    val ink = MaterialTheme.nuvio.colors.textSecondary
    val letters = remember(text) { listOf(11, 15, 19).map { text.measure("z", TextStyle(fontSize = it.sp, fontWeight = FontWeight.Bold)) } }
    Canvas(modifier.size(width = 132.dp, height = 74.dp)) {
        val dp = density
        val ground = size.height - 6f * dp
        val scale = dp / CellScale
        val cell = RunFrames + FallFrames + LyingFrames - 1
        drawOval(Color.Black.copy(alpha = 0.3f), Offset(14f * dp, ground - 2f * dp), Size(84f * dp, 6f * dp))
        // Breathing in lifts its back a little.
        scale(scaleX = 1f, scaleY = 1f + 0.045f * breath, pivot = Offset(size.width / 2, ground)) {
            drawImage(
                frames,
                srcOffset = IntOffset(cell % CellColumns * CellWidth, cell / CellColumns * CellHeight),
                srcSize = IntSize(CellWidth, CellHeight),
                dstOffset = IntOffset((8f * dp).roundToInt(), (ground + 1.3f * dp - CellGround * scale).roundToInt()),
                dstSize = IntSize((CellWidth * scale).roundToInt(), (CellHeight * scale).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
        letters.forEachIndexed { i, letter ->
            drawText(letter, ink.copy(alpha = 0.85f - 0.18f * i), Offset((96f + 10f * i) * dp, (30f - 13f * i - 3f * breath) * dp))
        }
    }
}

/** How the pictures sit in starfish_runner.webp: a stride of 14, then the fall, both at 30 a second, then 14 slower ones. */
private const val CellColumns = 9
private const val CellWidth = 297
private const val CellHeight = 251
private const val CellFeet = 60
private const val CellGround = 241
private const val CellScale = 3f
private const val RunFrames = 14
private const val FallFrames = 26
private const val LyingFrames = 14
/** The fall begins from this step of the stride. */
private const val TripStep = 2
private const val RestingStep = 3
internal const val FallSeconds = FallFrames / 30f + LyingFrames / 10f

/** Which picture of the fall shows [seconds] after it tripped. */
internal fun fallFrame(seconds: Float): Int {
    val quick = (seconds * 30f).toInt()
    return if (quick < FallFrames) quick.coerceAtLeast(0) else (FallFrames + ((seconds - FallFrames / 30f) * 10f).toInt()).coerceAtMost(FallFrames + LyingFrames - 1)
}

/** How far it flies and slides on while falling, in dp. */
private fun slide(fell: Float): Float {
    if (fell < 0f) return 0f
    val flying = (fell / 0.52f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    return 23f * flying + 15f * (1f - exp(-5f * (fell - 0.52f).coerceAtLeast(0f)))
}

private fun DrawScope.dashes(color: Color, brush: Brush?, ground: Float, until: Float) {
    if (until <= 0f) return
    val gap = 24f * density
    val dash = Size(14.5f * density, 2.3f * density)
    clipRect(right = until) {
        var x = 4.7f * density
        while (x < until) {
            val at = Offset(x, ground + 3f * density)
            if (brush == null) drawRoundRect(color, at, dash, CornerRadius(density)) else drawRoundRect(brush, at, dash, CornerRadius(density))
            x += gap
        }
    }
}

private val Dust = Color(0xFFDBCCB0)

/** Little clouds: behind the feet with every step, and all around where it lands. */
private fun DrawScope.dust(step: Int, fell: Float, feet: Float, ground: Float) {
    val dp = density
    if (fell < 0f) {
        for (k in 0..1) {
            val age = (step % 7 + k * 7) / 30f
            if (step < 7 * (k + 1)) continue
            drawCircle(Dust.copy(alpha = 0.5f * (1f - age * 2f).coerceAtLeast(0f)), (1.7f + 7f * age) * dp, Offset(feet - (12f + 42f * age) * dp, ground - (1.3f + 15f * age) * dp))
        }
    } else if (fell > 0.5f) {
        val age = fell - 0.5f
        val alpha = 0.62f * (1f - age / 0.85f)
        if (alpha <= 0f) return
        val out = 1f - exp(-3.4f * age)
        for ((x, y, size) in Landing) {
            drawCircle(Dust.copy(alpha = alpha), size * (0.6f + out) * dp, Offset(feet + (43f + x * out) * dp, ground - (0.7f + y * out) * dp))
        }
    }
}

private val Landing = listOf(
    Triple(-50f, 20f, 4.3f), Triple(-35f, 37f, 3.3f), Triple(-18f, 15f, 5f), Triple(63f, 23f, 4.3f),
    Triple(50f, 40f, 3f), Triple(78f, 12f, 3.7f), Triple(20f, 43f, 2.7f),
)
