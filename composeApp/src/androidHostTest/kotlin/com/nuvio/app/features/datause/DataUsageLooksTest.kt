package com.nuvio.app.features.datause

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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import androidx.test.core.app.ApplicationProvider
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.settings.DataUsagePage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The page drawn with made-up numbers, and what the counter takes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1500dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DataUsageLooksTest {
    @get:Rule val compose = createComposeRule()

    /** It was only in memory: every save and every read failed, and what things were used for was gone with the next start. */
    @Test fun whatItWasUsedForIsKeptForTheNextStart() {
        LiveTvFiles.initialize(ApplicationProvider.getApplicationContext<Application>())
        val bytes = mapOf(DataKind.VIDEOS to NetBytes(wifi = 700, mobile = 30), DataKind.YOUTUBE to NetBytes(mobile = 5))
        runBlocking { DataUsage.add(bytes) }
        assertEquals(bytes, assertNotNull(DataUsage.saved()).days.values.single { it.kinds.isNotEmpty() }.kinds)
    }

    @Test fun everyKindShowsWifiAndMobile() {
        val today = 20817L
        val mb = 1_000_000L
        var use = DataUse(since = 1_796_000_000_000)
        repeat(26) { i ->
            val size = (i * 37 % 11 + 1) * mb
            use = use.add(
                today - i,
                mapOf(
                    DataKind.DOWNLOADS to NetBytes(wifi = size * 260),
                    DataKind.VIDEOS to NetBytes(wifi = size * 330, mobile = size * 45),
                    DataKind.MUSIC to NetBytes(wifi = size * 6, mobile = size * 11),
                    DataKind.YOUTUBE to NetBytes(wifi = size * 70, mobile = size * 24),
                ),
            ).withPhone(today - i, NetBytes(wifi = size * 690, mobile = size * 84), closed = true)
        }
        compose.setContent {
            NuvioTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    DataUsagePage(use, today, isTablet = false, onReset = {})
                }
            }
        }
        listOf("Downloads", "Videos", "Music", "Free-Tube", "Everything else").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("data-usage")
        compose.onNodeWithContentDescription("Dec 30", substring = true).performClick()
        compose.onNodeWithText("Used by the app").assertDoesNotExist()
        compose.onNodeWithText("Wednesday", substring = true).assertIsDisplayed()
    }

    @Test fun onlyWhatComesFromOutsideThePhoneIsCounted() {
        DataUseMeter.take()
        val listener = DataUseListener(DataKind.MUSIC)
        val source = ByteArrayDataSource(ByteArray(1))
        listener.onBytesTransferred(source, DataSpec(android.net.Uri.parse("https://music.example/a")), true, 40)
        listener.onBytesTransferred(source, DataSpec(android.net.Uri.parse("http://127.0.0.1:8080/a")), true, 400)
        listener.onBytesTransferred(source, DataSpec(android.net.Uri.parse("https://music.example/a")), false, 4_000)
        assertEquals(mapOf(DataKind.MUSIC to 40L), DataUseMeter.take().mapValues { it.value.total })
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
