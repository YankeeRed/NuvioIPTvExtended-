package com.nuvio.app.features.streams.useful

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.settings.AddonReports
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test

/** The page drawn with made-up numbers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1300dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddonUsefulnessLooksTest {
    @get:Rule val compose = createComposeRule()

    private fun report(
        name: String, advice: AddonAdvice, reason: AddonReason, found: Int, kept: Int, wrong: Int = 0, ms: Long? = null,
        examples: List<DoubtfulSource> = emptyList(), error: String? = null,
    ) = AddonReport(name, 12, found, kept, wrong, 0, 7, 2, 4, ms, error, examples, advice, reason)

    @Test fun adviceIsGroupedAndWrongFilesCanBeOpened() {
        val opening = DoubtfulSource(SourceProblem.EXTRA, "Show S1 NCOP 01.mkv", "Show S1 E1")
        compose.setContent {
            NuvioTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    AddonReports(
                        listOf(
                            report("Torrentio TB", AddonAdvice.KEEP, AddonReason.PICKED, 640, 118, ms = 900),
                            report("SeaDex TB", AddonAdvice.KEEP, AddonReason.ONLY_ONE, 9, 6),
                            report("Comet TB", AddonAdvice.EXTRA, AddonReason.REPEATS, 410, 7, ms = 1_400),
                            report("Zilean TB", AddonAdvice.TURN_OFF, AddonReason.WRONG, 40, 12, wrong = 8, examples = listOf(opening)),
                            report("Meteor TB", AddonAdvice.TURN_OFF, AddonReason.ERRORS, 0, 0, error = "Request timed out"),
                        ),
                        searches = 12, namesMissing = false, isTablet = false, onClear = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Often the wrong video: 8 of 12 sources.").assertIsDisplayed().performClick()
        compose.onNodeWithText("Show S1 NCOP 01.mkv").assertIsDisplayed()
        picture("addon-usefulness")
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
