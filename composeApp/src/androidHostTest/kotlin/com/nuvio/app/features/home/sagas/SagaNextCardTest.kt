package com.nuvio.app.features.home.sagas

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SagaNextCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun offersTheFilmAndTheNextEpisode() {
        val item = ContinueWatchingItem(
            parentMetaId = "tt2", parentMetaType = "movie", videoId = "tt2", title = "Sword of the Wizard King", subtitle = "",
            imageUrl = null, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0f,
        )
        val done = mutableListOf<String>()
        compose.setContent {
            NuvioTheme {
                SagaNextCard(
                    SagaNext("my-1", "Black Clover", item, auto = true), countdown = 7, nextEpisode = "S4 E6",
                    onPlay = { done += "play" }, onNextEpisode = { done += "skip" }, onDismiss = { done += "close" },
                )
            }
        }
        compose.onNodeWithText("Next in Black Clover").assertExists()
        compose.onNodeWithText("Sword of the Wizard King").assertExists()
        compose.onNodeWithText("Starts in 7 s").assertExists()
        compose.onNodeWithText("Play").performClick()
        compose.onNodeWithText("Skip to S4 E6").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("play", "skip", "close"), done)
    }
}
