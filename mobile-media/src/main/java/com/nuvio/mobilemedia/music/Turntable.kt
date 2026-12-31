package com.nuvio.mobilemedia.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.mobilemedia.HiFiBlue
import com.nuvio.mobilemedia.SkinGround
import kotlin.math.abs

/** How long one record makes room for the next. */
internal const val FLIP_MS = 1_300
private const val DEGREES_A_SECOND = 200f

/** Where in a flip the record moves: the arm is out of the way before, and comes back after. */
internal fun flipMove(at: Float): Float = FastOutSlowInEasing.transform(((at - .14f) / .7f).coerceIn(0f, 1f))

/** How far the arm is lifted (0 on the record, 1 clear of it) during a flip. */
internal fun armLift(at: Float): Float = FastOutSlowInEasing.transform((if (at < .2f) at / .2f else (1f - at) / .2f).coerceIn(0f, 1f))

/** Which way the records go from one place of the queue to another: 1 is on to the next, -1 back. Past the end the queue starts over, which is on. */
internal fun flipWay(from: Int, to: Int, last: Int): Int = when {
    from == last && to == 0 && last > 1 -> 1
    from == 0 && to == last && last > 1 -> -1
    to < from -> -1
    else -> 1
}

/** The turn of a record in degrees: it spins up when a song plays and runs out when it is paused. */
@Composable
internal fun rememberSpin(playing: Boolean): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    val speed = remember { FloatArray(1) }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing || speed[0] > .01f) withInfiniteAnimationFrameNanos { now ->
            val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.1f)
            last = now
            speed[0] += ((if (playing) 1f else 0f) - speed[0]) * (seconds * 3.2f).coerceAtMost(1f)
            angle.floatValue = (angle.floatValue + seconds * DEGREES_A_SECOND * speed[0]) % 360f
        }
        speed[0] = 0f
    }
    return angle
}

/** A record with the album's picture on its label. Only the label turns: the grooves are round and the light on them stays where the lamp is. */
@Composable
internal fun VinylRecord(cover: String?, modifier: Modifier = Modifier, label: Float = .36f, hole: Color = SkinGround, artworkPx: Int = 360, turn: () -> Float = { 0f }) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Color(0xFF151515), r)
            val gap = 3.dp.toPx().coerceAtMost(r / 9f)
            var ring = r - gap
            while (ring > r * label) {
                drawCircle(Color.Black.copy(alpha = .42f), ring, style = Stroke(gap * .33f))
                ring -= gap
            }
            // Two bands of light, across from each other.
            drawCircle(Brush.sweepGradient(0f to Color.White.copy(alpha = .05f), .1f to Color.Transparent, .3f to Color.Transparent, .38f to Color.White.copy(alpha = .17f),
                .48f to Color.Transparent, .78f to Color.Transparent, .86f to Color.White.copy(alpha = .2f), .95f to Color.Transparent, 1f to Color.White.copy(alpha = .05f), center = center), r)
        }
        Box(Modifier.fillMaxSize(label).graphicsLayer { rotationZ = turn() }.clip(CircleShape)) {
            MusicArtwork(cover, Modifier.fillMaxSize(), cornerRadius = 0.dp, artworkPx = artworkPx)
        }
        Box(Modifier.fillMaxSize(.035f).clip(CircleShape).background(hole))
    }
}

/** An album: its sleeve with the record a piece out of it. [size] is the sleeve's. */
@Composable
internal fun SleeveAndRecord(cover: String?, size: Dp, modifier: Modifier = Modifier, out: Float = .28f, playing: Boolean = false, artworkPx: Int = 480) {
    val turn = rememberSpin(playing)
    Box(modifier.width(size * (1f + out)).height(size)) {
        VinylRecord(cover, Modifier.align(Alignment.CenterEnd).size(size * .94f)) { turn.value }
        Box(Modifier.align(Alignment.CenterStart).size(size).shadow(6.dp)) { MusicArtwork(cover, Modifier.fillMaxSize(), cornerRadius = 3.dp, artworkPx = artworkPx) }
    }
}

private data class Disc(val id: String?, val cover: String?)

/**
 * The turntable of Now Playing: the song's record under the arm. On to the next song the arm lifts, the record flips off to the left while the next one
 * flips in from the right, and the arm comes back down; back to the one before goes the other way. The song itself doesn't wait for it.
 * Swipe the record sideways for the next or previous song, down to close. [cut] lets the record run off the left edge.
 */
@Composable
internal fun Turntable(state: MusicPlayerStore.State, actions: NowPlayingActions, modifier: Modifier, cut: Boolean = true) {
    val turn = rememberSpin(state.isPlaying)
    val now = Disc(state.song?.videoId, state.song?.thumbnailUrl)
    var shown by remember { mutableStateOf(now) }
    var leaving by remember { mutableStateOf<Disc?>(null) }
    var way by remember { mutableStateOf(1) }
    var place by remember { mutableStateOf(state.index) }
    val flip = remember { Animatable(1f) }
    LaunchedEffect(now.id) {
        if (now.id != shown.id) {
            way = flipWay(place, state.index, state.queue.lastIndex)
            flip.snapTo(0f)
            leaving = shown
            shown = now
            place = state.index
            flip.animateTo(1f, tween(FLIP_MS, easing = LinearEasing))
            leaving = null
        }
    }
    LaunchedEffect(state.index, now) { if (now.id == shown.id) { shown = now; if (leaving == null) place = state.index } }
    var drag by remember(now.id) { mutableStateOf(Offset.Zero) }
    val act by rememberUpdatedState(actions)
    BoxWithConstraints(modifier.pointerInput(Unit) {
        val far = 64.dp.toPx()
        detectDragGestures(
            onDragCancel = { drag = Offset.Zero },
            onDragEnd = {
                val moved = drag
                drag = Offset.Zero
                when {
                    abs(moved.x) > abs(moved.y) && moved.x < -far -> act.next()
                    abs(moved.x) > abs(moved.y) && moved.x > far -> act.previous()
                    moved.y > far * 1.4f && moved.y > abs(moved.x) -> act.close()
                }
            },
        ) { change, by -> change.consume(); drag += by }
    }, contentAlignment = Alignment.Center) {
        // Drawn on a 411 wide sheet, with the record starting 28 left of it, and scaled to the room there is.
        val left = if (cut) -28f else 0f
        val wide = 411f + if (cut) 0f else 28f
        val fit = minOf(maxWidth.value / wide, maxHeight.value / 396f)
        Box(Modifier.requiredSize((wide * fit).dp, (396f * fit).dp).graphicsLayer {
            translationX = if (abs(drag.x) > abs(drag.y)) drag.x * .25f else 0f
            translationY = if (drag.y > abs(drag.x)) drag.y * .5f else 0f
        }) {
            val disc = Modifier.offset(x = (left * fit).dp, y = (5f * fit).dp).size((386f * fit).dp)
            leaving?.let { old -> key(old.id) { Flipped(old, disc, out = true, way, flip::value) { turn.value } } }
            key(shown.id) { Flipped(shown, disc, out = false, way, { if (leaving == null) 1f else flip.value }) { turn.value } }
            val move = if (cut) 0f else 28f
            Canvas(Modifier.fillMaxSize()) {
                // The arm, from the drawing: the pivot top right, a bent rod and the blue head on the record's edge.
                scale(fit * density, Offset.Zero) {
                    val pivot = Offset(363f + move, 50f)
                    drawCircle(Color(0xFF2B2D31), 38f, pivot)
                    drawCircle(Color(0xFFCFD3D8), 25f, pivot)
                    rotate(-26f * (if (leaving == null) 0f else armLift(flip.value)), pivot) {
                        val rod = Path().apply { moveTo(pivot.x, pivot.y); lineTo(pivot.x + 4f, pivot.y + 198f); lineTo(pivot.x - 60f, pivot.y + 276f) }
                        drawPath(rod, Color.Black.copy(alpha = .3f), style = Stroke(13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(rod, Color(0xFFE6E9EE), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        val head = Offset(pivot.x - 73f, pivot.y + 287f)
                        rotate(38f, head) { drawRoundRect(HiFiBlue, Offset(head.x - 13f, head.y - 23f), Size(26f, 46f), CornerRadius(4f)) }
                    }
                }
            }
        }
    }
}

/** One record of a flip. Turned past its edge you see its plain back. */
@Composable
private fun Flipped(disc: Disc, modifier: Modifier, out: Boolean, way: Int, at: () -> Float, turn: () -> Float) {
    Box(modifier.graphicsLayer {
        val x = flipMove(at())
        val gone = if (out) x else 1f - x
        translationX = (if (out) -1f else 1f) * way * gone * size.width * (if (out) 1.12f else 1.22f)
        rotationY = (if (out) -165f else 165f) * way * gone
        val dip = 1f - .12f * (1f - abs(2f * x - 1f))
        scaleX = dip; scaleY = dip
        cameraDistance = 14f * density
    }) { VinylRecord(disc.cover, Modifier.fillMaxSize().shadow(12.dp, CircleShape), artworkPx = 720, turn = turn) }
}
