package com.nuvio.app.features.home.sagas

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
// Width qualifiers make Robolectric loop on text-field dialogs: robolectric/robolectric#8460.
@Config(sdk = [34], application = Application::class, qualifiers = "h891dp")
class SagaEpisodesDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theEpisodesOfASeriesAreTypedIn() {
        val stop = parseSagaStop("Black Clover (2017) show")
        val done = mutableListOf<IntRange?>()
        compose.setContent { NuvioTheme { EpisodesDialog(stop, onDone = { done += it }, onDismiss = {}) } }
        val fields = compose.onAllNodes(hasSetTextAction())
        // The last episode can't come before the first.
        fields[0].performTextReplacement("9")
        fields[1].performTextReplacement("3")
        compose.onNodeWithText("Save").performClick()
        assertEquals(emptyList(), done)
        fields[0].performTextReplacement("1")
        fields[1].performTextReplacement("157")
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf<IntRange?>(1..157), done)
    }
}
