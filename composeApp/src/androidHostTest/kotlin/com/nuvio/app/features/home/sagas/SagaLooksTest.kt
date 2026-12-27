package com.nuvio.app.features.home.sagas

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The top of a saga's page with made-up titles, for one to five posters. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SagaLooksTest {
    @get:Rule val compose = createComposeRule()

    @Before fun fakeCovers() {
        val covers = Interceptor { chain ->
            val hue = (chain.request.data.toString().hashCode() * 47 and 0xffff) % 360f
            SuccessResult(ColorImage(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.6f)), 200, 300), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(covers) }.build())
    }

    @After fun realCovers() = SingletonImageLoader.reset()

    @Test fun thePostersFanOutAndOpenTheirTitle() {
        val order = sagaOrder("Release order", (1..5).joinToString("\n", prefix = "# All\n") { "Film $it (200$it)" })
        val saga = Saga("test", "A saga", "AS", 0xFFE05AA0, listOf(order))
        val progress = SagaProgress(emptyMap(), done = 2, total = 5, next = order.stops.first())
        val opened = mutableListOf<String>()
        compose.setContent {
            NuvioTheme {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    listOf(5, 3, 2, 1).forEach { count ->
                        val covers = order.stops.take(count).map { it to SagaTitle(it.name, "movie", it.name, "poster ${it.name}", "banner ${it.name}") }
                        Overview(saga, order, progress, looking = false, covers = covers, onOpen = { opened += "$count: ${it.name}" }) { Text("A saga", color = Color.White) }
                    }
                }
            }
        }
        picture("saga-top")
        compose.onAllNodesWithContentDescription("Film 1")[0].performClick()
        compose.onAllNodesWithContentDescription("Film 2")[2].performClick()
        assertEquals(listOf("5: Film 1", "2: Film 2"), opened)
    }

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

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
