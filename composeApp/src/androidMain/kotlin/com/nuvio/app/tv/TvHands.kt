package com.nuvio.app.tv

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import com.nuvio.app.tv.link.Field
import com.nuvio.app.tv.link.TvKey
import com.nuvio.app.tv.link.TvLinkHands

/** Presses the buttons of this TV for a paired phone, and types for it. */
internal class TvHands(context: Context, private val main: () -> ViewGroup?) : TvLinkHands {
    private val audio = context.getSystemService(AudioManager::class.java)

    /** The window on top: a menu or a question rather than the page below it. */
    private fun front(): ViewGroup? =
        (if (Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews().lastOrNull { it.hasWindowFocus() } as? ViewGroup else null) ?: main()

    override fun press(key: TvKey) {
        val way = when (key) {
            TvKey.UP -> TvFocus.Way.UP
            TvKey.DOWN -> TvFocus.Way.DOWN
            TvKey.LEFT -> TvFocus.Way.LEFT
            TvKey.RIGHT -> TvFocus.Way.RIGHT
            else -> null
        }
        when (key) {
            TvKey.LOUDER -> volume(AudioManager.ADJUST_RAISE)
            TvKey.QUIETER -> volume(AudioManager.ADJUST_LOWER)
            TvKey.MUTE -> volume(AudioManager.ADJUST_TOGGLE_MUTE)
            else -> {
                val code = when (key) {
                    TvKey.UP -> KeyEvent.KEYCODE_DPAD_UP
                    TvKey.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                    TvKey.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                    TvKey.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                    TvKey.OK -> KeyEvent.KEYCODE_DPAD_CENTER
                    TvKey.BACK -> KeyEvent.KEYCODE_BACK
                    TvKey.BACK_10 -> KeyEvent.KEYCODE_MEDIA_REWIND
                    TvKey.FORWARD_10 -> KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                val root = front() ?: return
                // In a text field the arrows would only move its cursor.
                if (way != null && TvFocus.onField(root) && TvFocus.move(root, way)) return
                val at = SystemClock.uptimeMillis()
                val down = KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0)
                val up = KeyEvent(at, at + 40, KeyEvent.ACTION_UP, code, 0)
                val done = root.dispatchKeyEvent(down)
                root.dispatchKeyEvent(up)
                if (done) return
                if (way != null) TvFocus.move(root, way)
                // Music in the background, which has no page in front to listen.
                else if (key == TvKey.PLAY_PAUSE) { audio?.dispatchMediaKeyEvent(down); audio?.dispatchMediaKeyEvent(up) }
            }
        }
    }

    private fun volume(direction: Int) {
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI) }
    }

    override fun field(): Field? = front()?.let(TvFocus::field)

    override fun type(text: String, done: Boolean) { front()?.let { TvFocus.type(it, text, done) } }
}
