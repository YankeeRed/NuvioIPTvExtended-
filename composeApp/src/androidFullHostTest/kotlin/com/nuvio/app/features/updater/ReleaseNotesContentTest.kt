package com.nuvio.app.features.updater

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-w400dp-h800dp-mdpi")
class ReleaseNotesContentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun advancedShowsTheInDepthLines() {
        compose.setContent {
            NuvioTheme { Column { ReleaseNotesContent("## Other\n- **Alerts.** You get a message.\n  - Checks every 3 hours.") } }
        }
        compose.onNodeWithText("Alerts. You get a message.").assertIsDisplayed()
        compose.onNodeWithText("Checks every 3 hours.").assertDoesNotExist()
        compose.onNodeWithText("Advanced").performClick()
        compose.onNodeWithText("Checks every 3 hours.").assertIsDisplayed()
        compose.onNodeWithText("Simple").performClick()
        compose.onNodeWithText("Checks every 3 hours.").assertDoesNotExist()
    }
}
