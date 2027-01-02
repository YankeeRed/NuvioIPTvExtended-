package com.nuvio.app.tv

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/** Marks what a list is dragged by. OK picks it up, the arrows move it and OK puts it down; the TV's remote looks for the name. */
val TvHandle = SemanticsPropertyKey<Unit>("TvHandle")

/** [own]: the handle is no button itself, so the remote needs to be let onto it. */
fun Modifier.tvHandle(own: Boolean = false): Modifier =
    semantics { set(TvHandle, Unit) }.then(if (own && TvMode.on) Modifier.focusable() else Modifier)

/** The arrows over a picture whose buttons are gone: left and right jump, anything else brings the buttons back. [takes]: nothing else is on the screen. */
@Composable
fun TvPicture(takes: Boolean, onSkip: (forward: Boolean) -> Unit, onShow: () -> Unit) {
    if (!TvMode.on) return
    val here = remember { FocusRequester() }
    LaunchedEffect(takes) { if (takes) { delay(60); runCatching { here.requestFocus() } } }
    Box(Modifier.fillMaxSize().focusRequester(here).onKeyEvent { event ->
        val down = event.type == KeyEventType.KeyDown
        when (event.key) {
            Key.DirectionLeft, Key.DirectionRight -> { if (down) onSkip(event.key == Key.DirectionRight); true }
            Key.DirectionCenter, Key.Enter -> { if (!down) onShow(); true }
            Key.DirectionUp, Key.DirectionDown -> if (takes) { if (down) onShow(); true } else false
            else -> false
        }
    }.focusable())
}
