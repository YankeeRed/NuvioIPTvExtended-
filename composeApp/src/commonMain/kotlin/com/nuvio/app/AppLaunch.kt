package com.nuvio.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/** Tells the app being started from the app coming back, as after turning the phone. */
internal object AppLaunch {
    private var started = false

    /** True once, for the first screen since the app's process started. */
    fun takeFirst(): Boolean = !started.also { started = true }
}

/**
 * The open pages. The system hands back those of an app it closed in the background too: on a
 * [freshLaunch] they are left behind, so the app opens at [start] and not at an old page.
 */
@Composable
internal fun rememberLaunchBackStack(freshLaunch: Boolean, start: NavKey): NavBackStack<NavKey> {
    val backStack = rememberNavBackStack(navigationSavedStateConfiguration, start)
    remember {
        if (freshLaunch) {
            backStack.clear()
            backStack.add(start)
        }
    }
    return backStack
}
