package com.nuvio.app

import android.app.Application
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation3.runtime.NavKey
import com.nuvio.app.navigation.DownloadsRoute
import com.nuvio.app.navigation.TabsRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppLaunchTest {
    @get:Rule
    val compose = createComposeRule()

    /** The pages open after Downloads was, and the system then rebuilt the screen. */
    private fun pagesAfterRebuild(freshLaunch: Boolean): List<NavKey> {
        val restoration = StateRestorationTester(compose)
        var fresh = false
        lateinit var pages: MutableList<NavKey>
        restoration.setContent { pages = rememberLaunchBackStack(fresh, TabsRoute) }
        compose.runOnIdle { pages.add(DownloadsRoute("Downloads")) }
        fresh = freshLaunch
        restoration.emulateSavedInstanceStateRestore()
        return compose.runOnIdle { pages.toList() }
    }

    @Test
    fun `a fresh launch opens at the start and not at the last page`() {
        assertEquals(listOf<NavKey>(TabsRoute), pagesAfterRebuild(freshLaunch = true))
    }

    @Test
    fun `turning the phone keeps the open page`() {
        assertEquals(listOf(TabsRoute, DownloadsRoute("Downloads")), pagesAfterRebuild(freshLaunch = false))
    }
}
