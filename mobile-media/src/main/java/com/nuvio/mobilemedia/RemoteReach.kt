package com.nuvio.mobilemedia

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import kotlinx.coroutines.delay

/** What lies fully behind something else: kept as it is, but a TV's remote can't get to its buttons. */
internal fun Modifier.behind(hidden: Boolean) = layout { measurable, constraints ->
    val page = measurable.measure(constraints)
    layout(page.width, page.height) { if (!hidden) page.place(0, 0) }
}

/** Something opened over the page: a TV's remote goes to its first button and stays inside until it is closed. */
@Composable
internal fun Modifier.keepsRemote(): Modifier {
    val input = LocalInputModeManager.current
    val inside = remember { FocusRequester() }
    LaunchedEffect(inside) {
        repeat(6) {
            delay(120)
            if (input.inputMode != InputMode.Keyboard || runCatching { inside.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    return focusRequester(inside).focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
}
