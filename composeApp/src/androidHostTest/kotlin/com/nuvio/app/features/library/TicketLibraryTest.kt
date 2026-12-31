package com.nuvio.app.features.library

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.SmartDownloadSettings
import com.nuvio.app.features.downloads.lockShow
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Library in the ticket look, with made-up titles and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketLibraryTest {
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

    private val names = listOf("Night Harbor", "The Glass Orchard", "Paper Lanterns", "Coldwater", "Last Train North", "Saltline")
    private val saved = names.map { LibraryItem(id = it, type = "series", name = it, poster = "poster $it", releaseInfo = "2017", savedAtEpochMs = 1L) }
    private val section = LibrarySection("series", "Series", saved)
    private var watchedFilter by mutableStateOf(LibraryWatchedFilter.UNWATCHED)
    private var genre by mutableStateOf<String?>(null)

    private fun projection(items: List<LibraryItem> = saved) = LibraryVerticalProjection(
        availableSections = listOf(section), selectedSectionKey = "series", availableTypes = listOf("movie", "series"), selectedType = null,
        entries = items.map { LibraryVerticalEntry(it, section) }, typeCounts = mapOf("movie" to 2, "series" to 4), allTypesCount = 6,
        availableGenres = listOf(LibraryFilterOption("Drama", 4), LibraryFilterOption("Comedy", 2)), selectedGenre = genre,
        availableYears = (2008..2025).map { LibraryFilterOption("$it", 1) },
    )

    @Composable private fun Top(mode: LibraryViewMode) = TicketLibraryBar(mode, false, {}, false) {
        listOf(Icons.Rounded.Insights, Icons.Rounded.CalendarMonth, Icons.Rounded.Download).forEach { icon -> IconButton({}) { Icon(icon, null) } }
    }

    private val ratings = listOf("imdb" to 8.3, "tmdb" to 82.0, "trakt" to 83.0, "mal" to 8.5).map { (source, value) -> com.nuvio.app.features.details.MetaExternalRating(source, value) }

    @Test fun savedTitlesAndTheirFilters() {
        show {
            item { Top(LibraryViewMode.Saved) }
            item {
                LibrarySavedControls(
                    LibraryLayoutMode.VERTICAL, LibrarySourceMode.LOCAL, LibrarySortOption.ADDED_DESC, projection(), watchedFilter, {}, {}, { genre = it }, {}, { watchedFilter = it }, {},
                    onLayoutSelected = {},
                )
            }
            libraryVerticalContent(projection(), 3, emptySet(), emptySet(), "", {}, null, badge = { if (it.name == "Coldwater") "3/12" else null }, ratings = saved.associate { it.ratingsKey to ratings })
        }
        save("library-saved")
        assertTrue(compose.onAllNodesWithText("8.3").fetchSemanticsNodes().isNotEmpty())
        listOf("SAVED", "DOWNLOADED", "CLOUD", "NEWEST", "1 ON", "6 titles", "3/12").forEach { compose.onNodeWithText(it, ignoreCase = true).assertIsDisplayed() }

        compose.onNodeWithText("1 on", ignoreCase = true).performClick()
        settle()
        saveScreen("library-filters")
        compose.onNodeWithText("Drama", substring = true).performClick()
        assertEquals("Drama", genre)
        compose.onNodeWithText("Clear all").performClick()
        assertEquals(LibraryWatchedFilter.ALL to null, watchedFilter to genre)
        compose.onNodeWithText("Show 6 titles").performClick()
        settle()
        compose.onNodeWithText("Show 6 titles").assertDoesNotExist()
        compose.onNodeWithText("None", ignoreCase = true).assertIsDisplayed()
    }

    @Test fun downloadedTitlesWithTheirLocks() {
        fun title(name: String, count: Int, watched: Int) = DownloadedTitle(
            saved.first { it.name == name }, (1..count).map { item(name, if (count == 1) null else it) }, isShow = count > 1, watchedCount = watched,
        )
        val titles = listOf(title("Night Harbor", 12, 7), title("The Glass Orchard", 1, 0), title("Paper Lanterns", 8, 8), title("Coldwater", 3, 0)).associateBy { libraryDisplayItemKey(it.item) }
        val state = LibraryDownloadedState(
            titles, SmartDownloadSettings().lockShow("Night Harbor", true).lockShow("Paper Lanterns", true), projection(titles.values.map { it.item }), LibrarySortOption.ADDED_DESC, LibraryWatchedFilter.ALL,
            {}, {}, {}, {}, {},
        )
        show {
            item { Top(LibraryViewMode.Downloaded) }
            libraryDownloadedContent(state, 3, {}, { _, _ -> }, {})
        }
        save("library-downloaded")
        compose.onNodeWithText("12 EP").assertIsDisplayed()
        assertEquals(2, compose.onAllNodesWithContentDescription("Locked").fetchSemanticsNodes().size)
    }

    @Test fun cloudFilesAsTickets() {
        val opened = mutableListOf<String>()
        show {
            item { Top(LibraryViewMode.Cloud) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    CloudTicket("[Example] Night Harbor S01 Complete 1080p Dual Audio x265", "TorBox · Torrent · 18.7 GB", 12, true, 1f, "Cached", { opened += "show" }, {})
                    CloudTicket("The.Glass.Orchard.2023.mkv", "TorBox · Torrent · 2.1 GB", 1, false, null, null, { opened += "film" }, {})
                    CloudTicket("Paper Lanterns S02", "TorBox · Torrent", 0, true, 0f, "Checking", {}, {})
                    CloudEpisodeTicket(7, "The Lamp Keeper", "Watched • 2 copies • 1080p • TorBox", Icons.Rounded.PlayArrow, "Play", "Wrong title?", false, {}, { opened += "episode" })
                    CloudEpisodeTicket(12, "Episode 12", "720p • TorBox", Icons.Rounded.PlayArrow, "Play", "Wrong title?", true, {}, {})
                }
            }
        }
        save("library-cloud")
        listOf("12", "0%", "Checking", "E7").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("The.Glass.Orchard.2023.mkv").performClick()
        compose.onNodeWithText("E7").performClick()
        assertEquals(listOf("film", "episode"), opened)
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun theTopOnASmallPhone() {
        show {
            item { Top(LibraryViewMode.Downloaded) }
            item { LibrarySavedControls(LibraryLayoutMode.VERTICAL, LibrarySourceMode.LOCAL, LibrarySortOption.RELEASED_DESC, projection(), watchedFilter, {}, {}, {}, {}, {}, {}, onLayoutSelected = {}) }
        }
        save("library-small")
        compose.onNodeWithText("Downloaded", ignoreCase = true).assertIsDisplayed()
    }

    /** With the window that is open. */
    private fun saveScreen(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        // The newest window, or what is under it when nothing but the window is shown.
        val roots = compose.onAllNodes(androidx.compose.ui.test.isRoot())
        val bitmap = roots[roots.fetchSemanticsNodes().indexOfFirst { it.size.width > 0 && it.size.height > 0 }].captureToImage().asAndroidBitmap()
        File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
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
