package com.nuvio.app.features.updater

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.nuvio.app.core.ui.nuvio
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class StarfishRunnerTest {
    @get:Rule val compose = createComposeRule()

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun itRunsAlongTheRoadAndFallsAtTheEnd() {
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.surface), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0f to 0, 0.3f to 18, 0.7f to 24).forEach { (along, step) -> StarfishRoad({ along }, { step }, { -1f }) }
                    listOf(0f, 0.3f, 0.45f, 0.6f, FallSeconds).forEach { fallen -> StarfishRoad({ 1f }, { 2 }, { fallen }) }
                }
            }
        }
        save("starfish-runner")
    }

    @Test fun everyMomentOfTheFallHasItsPicture() {
        val shown = (0..400).map { fallFrame(it / 100f) }
        assertEquals((0..39).toList(), shown.distinct())
        assertTrue(FallSeconds > 2f)
    }

    @Test fun theBarOpensForTheRunAndOffersToInstallAfterwards() {
        val update = AppUpdate("1.1.0-test.526597+beta.10", "", "Notes", null, "app.apk", "https://example.com/app.apk", 185_000_000)
        var state by mutableStateOf(AppUpdaterUiState(update = update, isUpdateAvailable = true, showDialog = true))
        var installs = 0
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) {
                    AppUpdateBanner(state, update, onDownload = { state = state.copy(isDownloading = true, downloadProgress = 0f) }, onInstall = { installs++ }, onShowReleaseNotes = {}, onDismiss = {})
                }
            }
        }
        save("starfish-bar-before")
        compose.onNodeWithText("Update").performClick()
        compose.runOnIdle { state = state.copy(downloadProgress = 0.43f) }
        compose.onNodeWithText("Downloading 43%").assertIsDisplayed()
        save("starfish-bar-running")
        compose.runOnIdle { state = state.copy(isDownloading = false, downloadProgress = null, downloadedApkPath = "app.apk") }
        save("starfish-bar-done")
        compose.onNodeWithText("Install").performClick()
        assertEquals(1, installs)
    }
}
