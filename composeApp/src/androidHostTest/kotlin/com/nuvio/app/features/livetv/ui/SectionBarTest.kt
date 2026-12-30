package com.nuvio.app.features.livetv.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.FloatingNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.rememberNuvioNavBarScrollState
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The app's own bar with the places of a section in it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SectionBarTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theBarShowsTheSectionsOwnPlaces() {
        val icons = listOf("Home" to Icons.Filled.Home, "Shorts" to Icons.Filled.Bolt, "Search" to Icons.Filled.Search,
            "Subscriptions" to Icons.Filled.Subscriptions, "Library" to Icons.Filled.VideoLibrary)
        fun places(now: String) = icons.map { (name, icon) -> MediaSectionTab(name, name, icon, name == now) }
        MediaPages.section = places("Home")
        MediaPages.pickSection = { MediaPages.section = places(it) }
        compose.setContent {
            NuvioTheme {
                Box(Modifier.fillMaxWidth().height(160.dp).background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.BottomCenter) {
                    FloatingNavigationBar(
                        items = MediaPages.section.map { FloatingNavigationItem(it.label, it.selected, { MediaPages.pickSection(it.id) }, it.icon) },
                        scrollState = rememberNuvioNavBarScrollState(),
                    )
                }
            }
        }
        icons.forEach { (name, _) -> compose.onNodeWithContentDescription(name).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Subscriptions").performTouchInput { click() }
        compose.runOnIdle { assertEquals("Subscriptions", MediaPages.section.single { it.selected }.id) }
        picture("section-bar")
        compose.runOnIdle { MediaPages.section = emptyList(); MediaPages.pickSection = {} }
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
