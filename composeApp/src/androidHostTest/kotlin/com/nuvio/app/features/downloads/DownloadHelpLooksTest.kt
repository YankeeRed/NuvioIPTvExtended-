package com.nuvio.app.features.downloads

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.health.HealthItem
import com.nuvio.app.features.health.HealthKind
import com.nuvio.app.features.health.HealthLight
import com.nuvio.app.features.health.HealthResult
import com.nuvio.app.features.health.HealthState
import com.nuvio.app.features.settings.HealthPage
import com.nuvio.app.features.updater.StarfishNap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The storage card, the sleeping starfish and the health page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadHelpLooksTest {
    @get:Rule val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme(ticketLook = true) {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun theStorageCardAsksBeforeItRemoves() {
        var removed = 0
        val items = (1..3).map {
            DownloadItem(
                id = "$it", contentType = "series", parentMetaId = "s", parentMetaType = "series", videoId = "$it", title = "Harbour Lights", seasonNumber = 1,
                episodeNumber = it, streamTitle = "", providerName = "", sourceUrl = "", fileName = "$it.mkv", status = DownloadStatus.Completed,
                downloadedBytes = 2_147_483_648L, totalBytes = 2_147_483_648L, createdAtEpochMs = 0L, updatedAtEpochMs = 0L,
            )
        }
        show {
            StorageLimitCard(40, 46_000_000_000L, items) { removed++ }
            StorageLimitCard(40, 46_000_000_000L, emptyList()) {}
            StarfishNap()
        }
        save("downloads-help")
        compose.onNodeWithText("Free", substring = true).performClick()
        assertEquals(0, removed)
        compose.onNodeWithText("Remove").performClick()
        assertEquals(1, removed)
    }

    @Test fun everyLineOfTheHealthPageHasItsOwnTest() {
        val items = listOf(
            HealthItem(HealthKind.INTERNET), HealthItem(HealthKind.SERVER), HealthItem(HealthKind.VPN), HealthItem(HealthKind.SPACE),
            HealthItem(HealthKind.ADDON, "Cinemeta", "1"), HealthItem(HealthKind.ADDON, "AIOStreams", "2"), HealthItem(HealthKind.TORBOX),
            HealthItem(HealthKind.TORRENT_SEARCH, "PROWLARR", "3"), HealthItem(HealthKind.PLAYLISTS), HealthItem(HealthKind.GUIDES), HealthItem(HealthKind.GEMINI),
        )
        fun result(light: HealthLight, text: String) = HealthResult(light, text)
        val state = HealthState(
            mapOf(
                items[0].id to result(HealthLight.GOOD, "Connected."), items[1].id to result(HealthLight.GOOD, "Your own server answers, and you are signed in."),
                items[2].id to result(HealthLight.OFF, "The app's own VPN is off."), items[3].id to result(HealthLight.GOOD, "64 GB left on the phone."),
                items[4].id to result(HealthLight.GOOD, "Answers."), items[5].id to result(HealthLight.BAD, "No answer. It may be switched off, or the connection is down."),
                items[6].id to result(HealthLight.OFF, "No TorBox key in the app. That is fine if an add-on such as AIOStreams has it."),
                items[8].id to result(HealthLight.GOOD, "All 17 were read without trouble."), items[9].id to result(HealthLight.LOOK, "Not updated for a while: US guide"),
            ),
        )
        val tested = mutableListOf<HealthItem>()
        var all = 0
        show { HealthPage(items, state, isTablet = false, onTest = { tested += it }, onTestAll = { all++ }) }
        compose.onNodeWithText("1 not working").assertExists()
        save("health-page")
        compose.onAllNodes(androidx.compose.ui.test.hasText("Test") and androidx.compose.ui.test.hasClickAction())[1].performClick()
        assertEquals(listOf(items[1]), tested)
        compose.onNodeWithText("Test everything").performClick()
        assertEquals(1, all)
    }
}
