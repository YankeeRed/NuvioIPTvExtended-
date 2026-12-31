package com.nuvio.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.settings.AppBrandWordmark
import com.nuvio.app.features.settings.settingsFooterContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class StarfishBrandTest {
    @get:Rule val compose = createComposeRule()

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun theStarfishFliesInAndItsNameAppears() {
        var seconds by mutableFloatStateOf(0f)
        compose.setContent {
            NuvioTheme { StarfishPicture({ seconds }, Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) }
        }
        listOf(0.4f, 1.15f, 1.6f, 2f, 3f).forEachIndexed { i, moment ->
            compose.runOnIdle { seconds = moment }
            save("starfish-start-${i + 1}")
        }
        compose.onNodeWithContentDescription("Starfish Entertainment").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w891dp-h411dp-land-xhdpi")
    fun itFitsSidewaysToo() {
        compose.setContent {
            NuvioTheme { StarfishPicture({ 3f }, Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) }
        }
        save("starfish-start-sideways")
    }

    @Test fun theIntroEndsOnceAndOnlyOnAColdStart() {
        var ended = 0
        compose.setContent { NuvioTheme { LaunchAnimation(playIntro = true, onFinished = { ended++ }, Modifier.fillMaxSize()) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy((LaunchIntroSeconds * 1_000).toLong() + 500)
        compose.runOnIdle { assertEquals(1, ended) }
    }

    @Test fun logoAndIconsInTheApp() {
        compose.setContent {
            NuvioTheme {
                val context = LocalContext.current
                LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            AppBrandWordmark(Modifier.height(62.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                val icon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)!!.toBitmap(288, 288).asImageBitmap()
                                val round = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)!!.toBitmap(288, 288).asImageBitmap()
                                val small = ContextCompat.getDrawable(context, R.drawable.ic_notification_small)!!.toBitmap(96, 96).asImageBitmap()
                                Image(icon, null, Modifier.size(96.dp))
                                Image(round, null, Modifier.size(96.dp).clip(CircleShape))
                                Image(small, null, Modifier.size(24.dp))
                            }
                        }
                    }
                    settingsFooterContent(isTablet = false)
                }
            }
        }
        save("starfish-logo")
        compose.onNodeWithText("Based on Nuvio").assertIsDisplayed()
    }
}
