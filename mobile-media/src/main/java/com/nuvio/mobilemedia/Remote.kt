/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
private val TvHandle = SemanticsPropertyKey<Unit>("TvHandle")

/** [own]: the handle is no button itself, so the remote needs to be let onto it. */
internal fun Modifier.tvHandle(own: Boolean = false): Modifier =
    semantics { set(TvHandle, Unit) }.then(if (own && MobileMedia.onTv) Modifier.focusable() else Modifier)

/** The arrows over a picture whose buttons are gone: left and right jump, anything else brings the buttons back. [takes]: nothing else is on the screen. */
@Composable
internal fun TvPicture(takes: Boolean, onSkip: (forward: Boolean) -> Unit, onShow: () -> Unit) {
    if (!MobileMedia.onTv) return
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

/** Left and right on a time bar. [onLook] shows where it would go, and it goes there once the remote rests. */
@Composable
internal fun Modifier.tvSeek(positionMs: Long, durationMs: Long, onLook: (Float?) -> Unit, onSeek: (Long) -> Unit): Modifier {
    if (!MobileMedia.onTv || durationMs <= 0L) return this
    var goal by remember(durationMs) { mutableStateOf<Long?>(null) }
    val now by rememberUpdatedState(positionMs)
    val look by rememberUpdatedState(onLook)
    val seek by rememberUpdatedState(onSeek)
    LaunchedEffect(goal) {
        val to = goal ?: return@LaunchedEffect
        delay(500)
        // Pressed once more in this very moment: that one counts.
        if (goal != to) return@LaunchedEffect
        seek(to)
        look(null)
        goal = null
    }
    return onKeyEvent { event ->
        val way = when (event.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
        if (way != 0 && event.type == KeyEventType.KeyDown) {
            val to = ((goal ?: now) + way * 10_000L).coerceIn(0L, durationMs)
            goal = to
            look(to.toFloat() / durationMs)
        }
        way != 0
    }.focusable()
}
