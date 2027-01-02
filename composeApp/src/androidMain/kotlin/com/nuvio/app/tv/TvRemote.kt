package com.nuvio.app.tv

import android.app.Activity
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.inspector.WindowInspector
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.DialogWindowProvider
import com.nuvio.app.R
import com.nuvio.app.features.player.MiniPlayer
import java.util.WeakHashMap

/**
 * Makes the phone's pages work from the couch. Every button can be reached with the remote already; what a TV needs on
 * top is to show where the remote is, and a way to the few things that only know a finger.
 */
object TvRemote {
    private val watched = WeakHashMap<View, FocusRing>()
    private val pointers = WeakHashMap<View, TvPointer>()
    /** The app's own windows, as opposed to what opens on top of them. */
    private val pages: MutableSet<View> = java.util.Collections.newSetFromMap(WeakHashMap())
    private var front: ViewGroup? = null
    /** Where OK was pressed, page after page. */
    private val trail = ArrayDeque<Offset>()
    private var presses = 0

    internal fun isFront(root: View) = root === front

    fun isTv(context: Context): Boolean {
        val mode = context.getSystemService(UiModeManager::class.java)?.currentModeType
        return mode == Configuration.UI_MODE_TYPE_TELEVISION || context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    fun install(app: Application) {
        if (!isTv(app)) return
        TvMode.on = true
        TvQr.maker = ::qrSquares
        com.nuvio.app.tv.link.TvLinkHost.hands = TvHands(app) { front }
        TvMode.inMenu = { front?.let { root -> TvFocus.here(root).let { it == null || it.inMenu } } == true }
        TvMode.focusAt = { x, y -> front?.let { TvFocus.at(it, x, y) } == true }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                front = activity.window.decorView as ViewGroup
                watch(activity.window.decorView)
            }
            override fun onActivityDestroyed(activity: Activity) {
                if (front === activity.window.decorView) front = null
                pointers.remove(activity.window.decorView)?.stop()
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) { pages.add(activity.window.decorView) }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        })
    }

    /** Called with every button; [page] gives it to the page. */
    fun onKey(activity: Activity, event: KeyEvent, page: () -> Boolean): Boolean =
        if (TvMode.on) onKey(activity.window.decorView as ViewGroup, event, page) else page()

    private fun onKey(root: ViewGroup, event: KeyEvent, page: () -> Boolean): Boolean {
        // The frame moves when something is drawn, and not every button looks different with the remote on it.
        if (event.action == KeyEvent.ACTION_DOWN) watched[root]?.let { ring -> listOf(0L, 60L, 250L, 700L).forEach { root.postDelayed(ring.follow, it) } }
        val seen = TvFocus.Seen(root)
        if (onKey(root, event, seen)) return true
        if (closesSmallVideo(root, event)) return true
        if (event.action != KeyEvent.ACTION_DOWN) return page()
        presses++
        val way = way(event)
        // Left behind on a page that is covered now: the first arrow fetches the remote.
        if (way != null && !root.isInTouchMode && seen.lost) {
            val middle = root.width * 0.4f
            TvFocus.intoPage(root, androidx.compose.ui.geometry.Rect(middle, 0f, middle + 1f, 1f), null)
            if (!TvFocus.lost(root)) return true
        }
        val upright = way == TvFocus.Way.UP || way == TvFocus.Way.DOWN
        val opens = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        val leaves = event.keyCode == KeyEvent.KEYCODE_BACK
        if (way != null) TvMode.opening = false else if (opens || leaves) TvMode.opening = true
        val from = if (root.isInTouchMode || !(upright || opens || leaves)) null else seen.here
        TvMode.refused = false
        TvMode.onPage = upright && from?.inMenu == false
        val done = try { page() } finally { TvMode.onPage = false }
        if (from == null || from.inMenu) return done
        if (upright) {
            if (TvMode.refused) TvFocus.move(root, way!!) else if (done && event.repeatCount == 0) TvFocus.stopBetween(root, from, way!!)
        } else if (root in pages && event.repeatCount == 0) {
            if (opens) trail.addLast(from.at.center).also { if (trail.size > 20) trail.removeFirst() }
            val known = if (leaves) trail.removeLastOrNull() else null
            val press = presses
            // What was pressed can be gone with its page, and the remote then ends up in the menu.
            listOf(350L, 800L).forEach { wait ->
                root.postDelayed({
                    if (TvMode.settled && press == presses && root.isAttachedToWindow && !root.isInTouchMode && (TvFocus.here(root)?.inMenu == true || TvFocus.lost(root))) TvFocus.intoPage(root, from.at, known)
                }, wait)
            }
        }
        return done
    }

    /** A video playing small goes first with Back, like anything else that is on top of the page. Holding Back is the pointer's. */
    private fun closesSmallVideo(root: ViewGroup, event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK || root !in pages || MiniPlayer.session == null) return false
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) MiniPlayer.close()
        return true
    }

    private fun onKey(root: ViewGroup, event: KeyEvent, seen: TvFocus.Seen): Boolean {
        if (pointers.getOrPut(root) { TvPointer(root) }.onKey(event)) return true
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) keyboard(root)
            // With the keyboard up, the arrows are its own and don't get here.
            else if (way(event) != null) TvMode.typing = false
        }
        return leavesTextField(root, event, seen)
    }

    /** OK on a text field brings up the keyboard; until then the field waits, see [TvScreen]. */
    private fun keyboard(root: ViewGroup) {
        if (!TvFocus.onField(root)) return
        TvMode.typing = true
        listOf(150L, 450L).forEach { wait ->
            root.postDelayed({
                val field = root.findFocus()
                if (field != null && field.onCheckIsTextEditor()) field.context.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0)
            }, wait)
        }
    }

    /**
     * A text field keeps the arrows for its cursor. It lets go of those of a real remote, but not of those a phone used
     * as the remote sends.
     */
    private fun leavesTextField(root: ViewGroup, event: KeyEvent, seen: TvFocus.Seen): Boolean {
        val way = way(event) ?: return false
        if (event.device?.isVirtual == false || !seen.onField) return false
        return event.action == KeyEvent.ACTION_UP || TvFocus.move(root, way)
    }

    private fun way(event: KeyEvent): TvFocus.Way? = when (event.keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> TvFocus.Way.UP
        KeyEvent.KEYCODE_DPAD_DOWN -> TvFocus.Way.DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> TvFocus.Way.LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> TvFocus.Way.RIGHT
        else -> null
    }

    /** A window that opens on top gets its keys without the page knowing, so they are looked at before it does. */
    private fun first(root: ViewGroup) {
        fun window(view: View): Window? = (view as? DialogWindowProvider)?.window
            ?: (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { window(group.getChildAt(it)) } }
        val window = window(root) ?: return
        val callback = window.callback ?: return
        if (callback is KeysFirst) return
        window.callback = KeysFirst(callback, root)
        root.setTag(R.id.tv_listened, true)
    }

    private class KeysFirst(private val callback: Window.Callback, private val root: ViewGroup) : Window.Callback by callback {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean = onKey(root, event) { callback.dispatchKeyEvent(event) }
    }

    /** Small menus have no window of their own to ask, so what holds the remote in them is listened to. */
    internal fun listen(root: ViewGroup, focused: View) {
        if (root in pages || root.getTag(R.id.tv_listened) != null || focused === root || focused.getTag(R.id.tv_listened) != null) return
        focused.setTag(R.id.tv_listened, true)
        focused.setOnKeyListener { _, _, event -> onKey(root, event, TvFocus.Seen(root)) }
    }

    private fun watch(root: View) {
        if (root !is ViewGroup || watched.containsKey(root)) return
        val ring = FocusRing(root)
        watched[root] = ring
        if (root !in pages) first(root)
        root.overlay.add(ring)
        root.viewTreeObserver.addOnPreDrawListener(ring)
        // An arrow nothing on the page had a use for.
        if (Build.VERSION.SDK_INT >= 28) root.addOnUnhandledKeyEventListener { _, event ->
            event.action == KeyEvent.ACTION_DOWN && way(event)?.let { TvFocus.move(root, it) } == true
        }
        // A window opened with the remote starts on its first button.
        if (root !in pages) listOf(250L, 700L).forEach { root.postDelayed({ if (root.isAttachedToWindow && !root.isInTouchMode) TvFocus.first(root) }, it) }
        // A window or a menu opened on top: it gets a ring of its own.
        root.viewTreeObserver.addOnWindowFocusChangeListener { listOf(0L, 120L, 400L, 1_000L).forEach { root.postDelayed(::lookForWindows, it) } }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                watched.remove(view)
                if (root !in pages) pointers.remove(view)?.stop()
            }
        })
    }

    private fun lookForWindows() {
        if (Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews().forEach(::watch)
    }
}

/** A bright frame around what OK would press, in every window of the app. */
internal class FocusRing(private val root: ViewGroup) : Drawable(), ViewTreeObserver.OnPreDrawListener {
    private val density = root.resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFFC65C.toInt(); strokeWidth = 3f * density }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xB3000000.toInt(); strokeWidth = 6f * density }
    private val spot = Rect()
    private val frame = RectF()

    /** Moves the frame to where the remote is now. Nothing is drawn when it is there already. */
    val follow = Runnable { if (root.isAttachedToWindow) onPreDraw() }

    override fun onPreDraw(): Boolean {
        root.findFocus()?.let { TvRemote.listen(root, it) }
        val now = focusedSpot(root)
        if (now != spot) {
            spot.set(now)
            if (!now.isEmpty && TvRemote.isFront(root)) TvMode.spot = now.exactCenterX() to now.exactCenterY()
            setBounds(0, 0, root.width, root.height)
            invalidateSelf()
            root.invalidate()
        }
        return true
    }

    override fun draw(canvas: Canvas) {
        if (spot.isEmpty) return
        val inset = 3f * density
        frame.set(spot)
        frame.inset(-inset, -inset)
        // At the edge of the screen the frame stays in sight.
        frame.intersect(inset, inset, root.width - inset, root.height - inset)
        val round = minOf(10f * density, frame.height() / 2, frame.width() / 2)
        canvas.drawRoundRect(frame, round, round, edge)
        canvas.drawRoundRect(frame, round, round, line)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        private val NONE = Rect()

        /** Where the remote is in [root], or an empty place: nowhere, or on something as large as the screen. */
        fun focusedSpot(root: ViewGroup): Rect {
            if (root.isInTouchMode) return NONE
            val view = root.findFocus()?.takeIf { it !== root } ?: return NONE
            val at = Rect()
            view.getFocusedRect(at)
            if (at.isEmpty || at.left == Int.MIN_VALUE) return NONE
            runCatching { root.offsetDescendantRectToMyCoords(view, at) }.onFailure { return NONE }
            if (!at.intersect(0, 0, root.width, root.height)) return NONE
            if (at.width() >= root.width * 0.96f && at.height() >= root.height * 0.9f) return NONE
            return at
        }
    }
}

/**
 * A pointer moved with the arrows, for what has no button: dragging a list into another order, a slider, a drawing.
 * Holding Back turns it on and off. OK is the finger; at the edge of the screen it scrolls.
 */
internal class TvPointer(private val root: ViewGroup) : Choreographer.FrameCallback {
    private val density = root.resources.displayMetrics.density
    private val arrow = PointerArrow(density)
    private val held = mutableSetOf<Int>()
    private var on = false
    private var swallowBack = false
    private var x = 0f
    private var y = 0f
    private var speed = 0f
    private var lastFrame = 0L
    private var pressedAt = 0L

    fun onKey(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (carrying) return carry(event, down)
        if (!on && down && event.repeatCount == 0 && (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)) {
            TvFocus.handles(root).here?.let { pickUp(it); return true }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (down && event.isLongPress) {
                swallowBack = true
                toggle()
            }
            if (!swallowBack) return false
            if (!down) swallowBack = false
            return true
        }
        if (!on) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down && held.add(event.keyCode) && held.size == 1) {
                    // A short press is over before the next frame, so it moves a little at once.
                    move(NUDGE * density)
                    speed = START_SPEED
                    lastFrame = 0L
                    Choreographer.getInstance().postFrameCallback(this)
                } else if (!down) held.remove(event.keyCode)
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (event.repeatCount == 0) {
                if (down) {
                    pressedAt = SystemClock.uptimeMillis()
                    // A finger on a text field brings up the keyboard.
                    TvMode.typing = true
                    touch(MotionEvent.ACTION_DOWN)
                } else if (pressedAt != 0L) {
                    touch(MotionEvent.ACTION_UP)
                    pressedAt = 0L
                }
            }
            else -> return false
        }
        return true
    }

    /** What a list is dragged by was picked up: a finger that stays down and goes from row to row. */
    private var carrying = false
    private var puttingDown = false
    private var moving = false

    private fun pickUp(at: Offset) {
        carrying = true
        puttingDown = false
        moving = false
        x = at.x
        y = at.y
        pressedAt = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN)
        // A drag begins after a little way, which would be missing from the first row.
        val slop = android.view.ViewConfiguration.get(root.context).scaledTouchSlop + 1f
        y += slop
        touch(MotionEvent.ACTION_MOVE)
        android.widget.Toast.makeText(root.context, R.string.tv_picked_up, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun carry(event: KeyEvent, down: Boolean): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) toNextRow(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) toNextRow(1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK ->
                if (down) { if (event.repeatCount == 0) puttingDown = true } else if (puttingDown) putDown()
            // Leaving the app or the volume still work.
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Unit
            else -> return false
        }
        return true
    }

    private fun toNextRow(way: Int) {
        if (moving) return
        moving = true
        val near = 12f * density
        val next = TvFocus.handles(root).all.map { (it.y - y) * way }.filter { it > near * 2 }.minOrNull()
        val step = (next ?: (ROW * density)).coerceAtMost(ROW * 2 * density) * way
        fun go(left: Int) {
            if (!carrying) return
            if (left == 0) { root.postDelayed({ moving = false }, 90); return }
            y = (y + step / STEPS).coerceIn(1f, root.height - 1f)
            touch(MotionEvent.ACTION_MOVE)
            root.postDelayed({ go(left - 1) }, 16)
        }
        go(STEPS)
    }

    private fun putDown() {
        touch(MotionEvent.ACTION_UP)
        pressedAt = 0L
        carrying = false
    }

    private fun toggle() {
        on = !on
        if (on) {
            x = root.width / 2f
            y = root.height / 2f
            place()
            root.overlay.add(arrow)
            android.widget.Toast.makeText(root.context, R.string.tv_pointer_on, android.widget.Toast.LENGTH_LONG).show()
        } else stop()
    }

    fun stop() {
        on = false
        carrying = false
        held.clear()
        if (pressedAt != 0L) {
            touch(MotionEvent.ACTION_CANCEL)
            pressedAt = 0L
        }
        root.overlay.remove(arrow)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (held.isEmpty() || !on) return
        val seconds = if (lastFrame == 0L) 0.016f else ((frameTimeNanos - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrame = frameTimeNanos
        speed = (speed + ACCELERATION * seconds).coerceAtMost(TOP_SPEED)
        move(speed * seconds * density)
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun move(step: Float) {
        val dx = (if (KeyEvent.KEYCODE_DPAD_RIGHT in held) step else 0f) - (if (KeyEvent.KEYCODE_DPAD_LEFT in held) step else 0f)
        val dy = (if (KeyEvent.KEYCODE_DPAD_DOWN in held) step else 0f) - (if (KeyEvent.KEYCODE_DPAD_UP in held) step else 0f)
        val edge = 2f * density
        // Already at the edge: the page moves instead.
        if (pressedAt == 0L) {
            if (dy < 0 && y <= edge) scroll(0f, 1f)
            if (dy > 0 && y >= root.height - edge) scroll(0f, -1f)
            if (dx < 0 && x <= edge) scroll(-1f, 0f)
            if (dx > 0 && x >= root.width - edge) scroll(1f, 0f)
        }
        x = (x + dx).coerceIn(0f, root.width.toFloat())
        y = (y + dy).coerceIn(0f, root.height.toFloat())
        place()
        if (pressedAt != 0L) touch(MotionEvent.ACTION_MOVE)
    }

    private fun place() = arrow.moveTo(x, y)

    private fun touch(action: Int) {
        val event = MotionEvent.obtain(pressedAt, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        root.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun scroll(sideways: Float, up: Float) {
        val now = SystemClock.uptimeMillis()
        val finger = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val at = MotionEvent.PointerCoords().apply {
            x = this@TvPointer.x.coerceIn(1f, root.width - 1f)
            y = this@TvPointer.y.coerceIn(1f, root.height - 1f)
            setAxisValue(MotionEvent.AXIS_HSCROLL, sideways * SCROLL)
            setAxisValue(MotionEvent.AXIS_VSCROLL, up * SCROLL)
        }
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1, arrayOf(finger), arrayOf(at), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        root.dispatchGenericMotionEvent(event)
        event.recycle()
    }

    private companion object {
        const val NUDGE = 10f
        const val ROW = 64f
        const val STEPS = 6
        const val START_SPEED = 90f
        const val TOP_SPEED = 620f
        const val ACCELERATION = 700f
        const val SCROLL = 0.25f
    }
}

private class PointerArrow(private val density: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC65C.toInt() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14110A.toInt(); style = Paint.Style.STROKE; strokeWidth = 1.5f * density; strokeJoin = Paint.Join.ROUND }
    private val shape = Path().apply {
        moveTo(0f, 0f); lineTo(0f, 22f); lineTo(5.5f, 17f); lineTo(9.5f, 26f); lineTo(13.5f, 24f); lineTo(9.5f, 15.5f); lineTo(17f, 15.5f); close()
    }

    fun moveTo(x: Float, y: Float) {
        setBounds(x.toInt(), y.toInt(), (x + 20 * density).toInt(), (y + 30 * density).toInt())
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(density, density)
        line.strokeWidth = 1.5f
        canvas.drawPath(shape, fill)
        canvas.drawPath(shape, line)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
