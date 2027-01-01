package com.nuvio.app.features.downloads

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Downloads in the ticket look, with made-up titles and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketDownloadsTest {
    @get:Rule val compose = createComposeRule()

    @Before fun prepare() {
        val pictures = Interceptor { chain ->
            val name = chain.request.data.toString()
            val wide = !name.startsWith("poster")
            SuccessResult(picture(name.substringAfter(' ').hashCode(), if (wide) 640 else 200, if (wide) 360 else 300).asImage(), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
    }

    @After fun restore() = SingletonImageLoader.reset()

    /** Hills in front of an evening sky, in the colors of [seed]. */
    private fun picture(seed: Int, width: Int, height: Int): Bitmap {
        val hue = (seed * 47 and 0xffff) % 360f
        fun color(shift: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + shift) % 360f, s, v))
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), color(0f, 0.75f, 0.45f), color(25f, 0.6f, 0.95f), Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
            paint.shader = null
            paint.color = color(30f, 0.2f, 1f); canvas.drawCircle(width * 0.68f, height * 0.38f, height * 0.12f, paint)
            paint.color = color(0f, 0.8f, 0.3f); canvas.drawCircle(width * 0.25f, height * 1.2f, height * 0.62f, paint)
            paint.color = color(0f, 0.85f, 0.18f); canvas.drawCircle(width * 0.8f, height * 1.35f, height * 0.72f, paint)
        }
    }

    @Composable private fun Look(content: @Composable () -> Unit) = NuvioTheme(ticketLook = true) { CompositionLocalProvider(LocalTicketLook provides true, content = content) }

    private fun show(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
        compose.setContent { Look { NuvioScreen(background = MaterialTheme.nuvio.colors.background, content = content) } }
        settle()
    }

    private fun item(show: String, episode: Int?, name: String? = null, status: DownloadStatus = DownloadStatus.Completed, done: Long = 440_000_000, error: String? = null) = DownloadItem(
        id = "$show:$episode", contentType = if (episode == null) "movie" else "series", parentMetaId = show, parentMetaType = if (episode == null) "movie" else "series",
        videoId = "$show:1:$episode", title = show, poster = "poster $show", background = "banner $show", seasonNumber = episode?.let { 1 }, episodeNumber = episode,
        episodeTitle = name, episodeThumbnail = "still $show $episode", streamTitle = "", providerName = "", sourceUrl = "", fileName = "",
        status = status, downloadedBytes = done, totalBytes = 440_000_000, errorMessage = error, createdAtEpochMs = 0, updatedAtEpochMs = 0,
    )

    private val long = "Stuck in a Game Where Nobody Knows the Rules Is Harder Than It Looks"

    @Test fun thePageOfAllDownloads() {
        val entries = listOf(
            DownloadedEntry.Show((1..12).map { item(long, it) }, 2), DownloadedEntry.Movie(item("The Long Way", null)), DownloadedEntry.Show((1..8).map { item("Gold", it) }, 0),
        )
        val opened = mutableListOf<String>()
        var toggled = 0
        show {
            item { StorageTicket(75_806_172_774, 140_230_687_129, listOf(Triple("Movies", 64_000_000_000, Color.Yellow), Triple("Music", 11_806_172_774, Color.White))) }
            item {
                ActiveDownloadsCard("Saving now", "Pause all", {}) {
                    ActiveDownloadRow(item(long, 13, "The Longest Day of the Year", DownloadStatus.Downloading, 190_000_000), 2_000_000, false, { toggled++ }, {})
                    ActiveDownloadRow(item("Lantern", null, null, DownloadStatus.Downloading, 0).copy(totalBytes = null), null, false, {}, {})
                    ActiveDownloadRow(item("Harbour", null, null, DownloadStatus.Paused, 90_000_000), null, false, {}, {})
                    ActiveDownloadRow(item("Skyline", 3, "Roofs", DownloadStatus.Failed, 0, "The source stopped answering."), null, false, {}, {})
                }
            }
            item { DownloadedPosters(entries, 3, { DownloadWatchStatus(isWatched = it.title == "Gold") }, { it !is DownloadedEntry.Movie }, { opened += it.key }, {}) }
        }
        save("downloads-tickets")
        listOf("Waiting for the source to answer", "130.6", "43%", "12 EP", "MOVIE").forEach { compose.onNodeWithText(it, ignoreCase = true).assertExists() }
        assertEquals(2, compose.onAllNodesWithContentDescription("Locked").fetchSemanticsNodes().size)
        compose.onAllNodesWithContentDescription("Pause")[0].performClick()
        assertEquals(1, toggled)
        compose.onNodeWithText("12 EP").performClick()
        assertEquals(1, opened.size)
    }

    private val names = listOf("The First Morning", "A Very Long Name That Needs a Second Line to Be Read in Full", "Duel at Noon", "The Festival")

    private fun page(locked: Boolean): Pair<List<DownloadItem>, MutableList<String>> {
        val episodes = names.mapIndexed { i, name -> item(long, i + 1, name) }
        val seen = mutableListOf<String>()
        val status = { item: DownloadItem ->
            DownloadWatchStatus(isWatched = item.episodeNumber!! < 3, progress = if (item.episodeNumber == 3) 0.4f else 0f, remainingMs = if (item.episodeNumber == 3) 840_000 else 0)
        }
        show {
            item { DownloadedShowHero(episodes, status, { seen += "hero ${it.episodeNumber}" }, locked) }
            episodes.forEach { episode ->
                item { DownloadedEpisodeRow(episode, status(episode), { seen += "play ${episode.episodeNumber}" }, { seen += "menu ${episode.episodeNumber}" }, locked = locked || episode.episodeNumber == 4) }
            }
        }
        return episodes to seen
    }

    @Test fun aShowWithEveryEpisodeLocked() {
        val (_, seen) = page(locked = true)
        save("downloads-show-locked")
        // The show and its episodes, also those that are watched as well.
        assertEquals(5, compose.onAllNodesWithContentDescription("Locked").fetchSemanticsNodes().size)
        compose.onNodeWithText("Resume", substring = true).assertIsDisplayed().performClick()
        compose.onNodeWithText("E1").performClick()
        compose.onNodeWithText("The First Morning").performClick()
        assertEquals(listOf("hero 3", "menu 1", "play 1"), seen)
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun aShowOnASmallPhone() {
        page(locked = false)
        save("downloads-show-small")
        compose.onNodeWithText("Resume", substring = true).assertIsDisplayed()
    }

    /** Pictures load and give their colors on other threads. */
    private fun settle() {
        repeat(6) {
            compose.waitForIdle()
            Thread.sleep(120)
            compose.mainClock.advanceTimeBy(200)
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
