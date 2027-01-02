package com.nuvio.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nuvio.app.core.ui.DeviceStrength
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.tv.TvMode

@Composable
internal fun RootTabHost(
    selectedTab: AppScreenTab,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    /** Another page lies over this one. On a TV it is then left out, or the remote would end up on buttons nobody sees. */
    covered: Boolean = false,
    profileId: Int? = null,
    content: @Composable (AppScreenTab) -> Unit,
) {
    val parentLifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val hostActive = active && parentLifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val focusManager = LocalFocusManager.current
    val holdsRemote = remember { booleanArrayOf(false) }
    DisposableEffect(selectedTab, hostActive, profileId) {
        // On a TV only when the remote is in the page that goes: the menu stays, and the next page has already picked its button.
        onDispose { if (!TvMode.on || holdsRemote[0]) focusManager.clearFocus(force = true) }
    }

    key(profileId) {
        val tabStateHolder = rememberSaveableStateHolder()
        val visitedTabs = remember { mutableListOf<AppScreenTab>() }
        val displayedTabs = remember(selectedTab) { keptTabs(visitedTabs, selectedTab, DeviceStrength.weak) }
        SideEffect { visitedTabs.clear(); visitedTabs += displayedTabs }

        Layout(
            modifier = modifier.fillMaxSize().onFocusChanged { holdsRemote[0] = it.hasFocus },
            content = {
                displayedTabs.forEach { tab ->
                    key(tab) {
                        RootTabPane(
                            tab = tab,
                            active = hostActive && tab == selectedTab,
                            stateHolder = tabStateHolder,
                            content = content,
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val placeable = measurables[displayedTabs.indexOf(selectedTab)].measure(constraints)
            layout(placeable.width, placeable.height) {
                if (!(covered && TvMode.on)) placeable.placeRelative(0, 0)
            }
        }
    }
}

/**
 * Pages stay as they were left. Where memory is short only Home and the one before this do, or the app gets slower with
 * every page looked at; the others still come back to the place they were scrolled to.
 */
internal fun keptTabs(visited: List<AppScreenTab>, selected: AppScreenTab, weak: Boolean): List<AppScreenTab> {
    if (!weak) return if (selected in visited) visited.toList() else visited + selected
    val all = visited - selected + selected
    return all.filter { it == AppScreenTab.Home || it in all.takeLast(2) }
}

@Composable
private fun RootTabPane(
    tab: AppScreenTab,
    active: Boolean,
    stateHolder: SaveableStateHolder,
    content: @Composable (AppScreenTab) -> Unit,
) {
    val lifecycleOwner = rememberLifecycleOwner(
        maxLifecycle = if (active) Lifecycle.State.RESUMED else Lifecycle.State.CREATED,
    )
    CompositionLocalProvider(
        LocalLifecycleOwner provides lifecycleOwner,
        LocalScreenActive provides active,
    ) {
        stateHolder.SaveableStateProvider(tab.name) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer()
                    // Only ever takes focus away: "true" would also hand it to the scrolling areas, where a remote gets stuck.
                    .focusProperties { if (!active) canFocus = false }
                    .pointerInput(active) {
                        if (!active) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .then(if (active) Modifier else Modifier.clearAndSetSemantics {}),
            ) {
                content(tab)
            }
        }
    }
}
