package com.nuvio.app.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import kotlinx.coroutines.flow.first

/**
 * What every page does differently on a TV. Moving onto a text field doesn't bring up the keyboard, which would take
 * the arrows with it; OK does. And a page only scrolls once the remote gets near its edge.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun TvScreen(content: @Composable () -> Unit) {
    if (!TvMode.on) return content()
    val input = LocalInputModeManager.current
    val keyboardOnOk = remember(input) {
        PlatformTextInputInterceptor { request, next ->
            snapshotFlow { TvMode.typing || input.inputMode == InputMode.Touch }.first { it }
            next.startInputMethod(request)
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides NearTheEdge) {
        InterceptPlatformTextInput(keyboardOnOk, content)
    }
}

/** Keeps what the remote is on a fifth of the page away from its edges, so what comes next shows too. */
@OptIn(ExperimentalFoundationApi::class)
internal object NearTheEdge : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val end = offset + size
        // Larger than the page: as long as it fills it, it is fine where it is.
        if (size >= containerSize) return if (offset > 0f) offset else if (end < containerSize) end - containerSize else 0f
        val room = minOf(containerSize * 0.2f, (containerSize - size) / 2)
        return when {
            offset < room -> offset - room
            end > containerSize - room -> end - (containerSize - room)
            else -> 0f
        }
    }
}
