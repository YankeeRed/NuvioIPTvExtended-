package com.nuvio.app.tv

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay

/** Something opened over the page: on a TV the remote goes to its first button and stays inside until it is closed. */
@Composable
internal fun Modifier.tvInFront(): Modifier {
    if (!TvMode.on) return this
    val inside = remember { FocusRequester() }
    LaunchedEffect(inside) {
        repeat(8) {
            delay(120)
            if (runCatching { inside.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    return focusRequester(inside).focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
}

/** Right before a clickable that only takes stray taps, such as what lies around a panel: no stop for the remote. */
internal fun Modifier.tvNoStop(): Modifier = if (TvMode.on) focusProperties { canFocus = false } else this
