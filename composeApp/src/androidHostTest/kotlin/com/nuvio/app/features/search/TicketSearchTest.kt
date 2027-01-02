package com.nuvio.app.features.search

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.cloud.CloudLibraryUiState
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.livetv.model.LiveTvSettings
import com.nuvio.app.features.torrentsearch.TorrentHit
import com.nuvio.app.features.torrentsearch.TorrentSearchSource
import com.nuvio.app.features.torrentsearch.TorrentSearchType
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.CountedEpisode
import com.nuvio.app.features.watchprogress.EpisodesLeftRepository
import kotlinx.coroutines.flow.MutableStateFlow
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

/** Search in the ticket look, with made-up titles, files and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketSearchTest {
    @get:Rule val compose = createComposeRule()

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(owner: Any, name: String) = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner) as MutableStateFlow<T>

    private val results get() = flow<SearchUiState>(SearchRepository, "_uiState")
    private val discover get() = flow<DiscoverUiState>(SearchRepository, "_discoverUiState")
    private val watched get() = flow<WatchedUiState>(WatchedRepository, "_uiState")
    private val shows get() = flow<Map<String, List<CountedEpisode>>>(EpisodesLeftRepository, "_shows")

    @Before fun prepare() {
        val pictures = Interceptor { chain ->
            val name = chain.request.data.toString()
            val wide = !name.startsWith("poster")
            SuccessResult(picture(name.substringAfter(' ').hashCode(), if (wide) 640 else 200, if (wide) 360 else 300).asImage(), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
        shows.value = mapOf("tt1" to (1..170).map { CountedEpisode(1, it, 1_000L) })
    }

    @After fun restore() {
        SingletonImageLoader.reset()
        results.value = SearchUiState()
        discover.value = DiscoverUiState()
        watched.value = WatchedUiState()
        shows.value = emptyMap()
        listOf("low tide", "station nine").forEach(SearchHistoryRepository::removeSearch)
    }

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

    private fun title(id: Int, name: String, type: String = "series", about: String = "2017") =
        MetaPreview(id = "tt$id", type = type, name = name, poster = "poster $name", banner = "banner $name", releaseInfo = about, imdbRating = "7.9", genres = listOf("Drama"))

    private val harbor = title(1, "Night Harbor")
    private val film = title(2, "Night Harbor: The Long Way Back to Willow Creek", "movie", "2023")

    private fun section(key: String, name: String, vararg items: MetaPreview) =
        HomeCatalogSection(key, name, "", "Add-on", CatalogTarget.Addon("https://example.com/manifest.json", "series", key), items.toList())

    @Composable private fun Look(content: @Composable () -> Unit) = NuvioTheme(ticketLook = true) { CompositionLocalProvider(LocalTicketLook provides true, content = content) }

    private val opened = mutableListOf<String>()

    private fun showSearch() {
        compose.setContent { Look { SearchScreen(onPosterClick = { opened += it.name }) } }
        settle()
    }

    private fun showDiscover() {
        // Without add-ons Search finds nothing itself, so what is put here stays.
        val names = listOf("Night Harbor", "The Glass Orchard", "Paper Lanterns", "Coldwater", "Last Train North", "Saltline", "Ember Road", "Low Tide", "Station Nine", "Graveyard Shift", "Sky Garden", "Blade of Dawn")
        discover.value = DiscoverUiState(
            typeOptions = listOf("movie", "series"), selectedType = "series",
            catalogOptions = listOf(DiscoverCatalogOption("k", "Example metadata", "https://example.com", "series", "trending", "TMDB Trending", listOf("Drama"))),
            selectedCatalogKey = "k",
            items = List(5) { round -> names.mapIndexed { i, name -> title(if (round == 0) i + 1 else 100 * round + i, name) } }.flatten(),
        )
        val seen = (1..60).map { WatchedItem(id = "tt1", type = "series", name = "Night Harbor", season = 1, episode = it, markedAtEpochMs = 1L) }
        watched.value = WatchedUiState(seen, seen.mapTo(HashSet()) { watchedItemKey(it.type, it.id, it.season, it.episode) }, isLoaded = true)
        settle()
    }

    @Test fun discoverAndItsTicket() {
        showSearch()
        showDiscover()
        listOf("SERIES", "TMDB TRENDING", "ALL").forEach { name -> compose.onNodeWithText(name, ignoreCase = true).assertIsDisplayed() }
        compose.onNodeWithText("60/170").assertIsDisplayed()
        save("search-discover")
        compose.onNodeWithText("60/170").performClick()
        assertEquals(listOf("Night Harbor"), opened)

        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f) }
        settle()
        compose.onNodeWithText("Discover").assertDoesNotExist()
        compose.onNodeWithText("TMDB Trending").assertIsDisplayed()
        save("search-discover-down")
        compose.onNodeWithText("TMDB Trending").performClick()
        settle()
        compose.onNodeWithText("Select Catalog").assertIsDisplayed()
    }

    @Test fun whatWasSearchedBefore() {
        listOf("station nine", "low tide").forEach(SearchHistoryRepository::recordSearch)
        showSearch()
        showDiscover()
        compose.onNode(hasSetTextAction()).performClick()
        settle()
        compose.onNodeWithText("Searched before").assertIsDisplayed()
        save("search-before")
        compose.onNodeWithText("low tide").performClick()
        settle()
        compose.onNodeWithText("Searched before").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and androidx.compose.ui.test.hasText("low tide")).assertIsDisplayed()
    }

    @Test fun resultsAndTheirSwitch() {
        showSearch()
        compose.onNode(hasSetTextAction()).performTextInput("night harbor")
        settle(); settle()
        results.value = SearchUiState(sections = listOf(
            section("films", "Movies", film, title(3, "Harbor Lights", "movie", "2019")),
            section("shows", "Series", harbor, title(4, "Harbor Patrol"), title(5, "Night Shift")),
        ))
        settle()
        compose.onNodeWithText("Best match").assertIsDisplayed()
        compose.onNodeWithText("170").assertIsDisplayed()
        save("search-results")
        compose.onNodeWithText("Best match").performClick()
        assertEquals(listOf("Night Harbor"), opened)

        compose.onNodeWithText("MOVIES").performClick()
        settle()
        assertEquals(0, compose.onAllNodesWithText("Harbor Patrol").fetchSemanticsNodes().size)
        compose.onNodeWithText("IMDb").assertIsDisplayed()
        save("search-results-movies")
        compose.onNodeWithText("ANIME").performClick()
        settle()
        compose.onNodeWithText("No results found").assertIsDisplayed()
    }

    private fun file(name: String, size: Long, playable: Boolean, kind: EverythingKind): CloudFileHit {
        val file = CloudLibraryFile(name, name, size, playable = playable)
        return CloudFileHit(CloudLibraryItem("torbox", "TorBox", name, CloudLibraryItemType.Torrent, name, files = listOf(file)), file, kind)
    }

    @Test fun everythingAsTickets() {
        val source = TorrentSearchSource("s", TorrentSearchType.Prowlarr, "https://example.com", "")
        val state = EverythingSearchState(
            query = "harbor", sections = emptyList(), cloud = CloudLibraryUiState(isLoaded = true),
            local = LocalHits("harbor", listOf(file("Night Harbor S01E01.mkv", 2_254_900_000, true, EverythingKind.Video), file("The Harbor, book one.epub", 2_097_152, false, EverythingKind.Books))),
            torrents = TorrentResults(listOf(source), mapOf("s" to listOf(
                TorrentHit("Harbor trilogy, the complete collection with all of the short stories (EPUB, MOBI)", "Book site", 14_680_064, 412, "a", emptyList(), EverythingKind.Books),
                TorrentHit("Harbor maps", "Book site", 3_145_728, null, "b", emptyList(), EverythingKind.Books),
            ))),
            downloading = emptyMap(), kind = null, chosenSource = null, shown = 40, onKind = {}, onSource = {}, onShowMore = {},
            archive = ArchiveResults(listOf(ArchiveFind("harbor_film", "The Harbor at Night", "Example Pictures", "1941", EverythingKind.Video))),
        )
        compose.setContent {
            Look {
                NuvioScreen(horizontalPadding = 0.dp, background = MaterialTheme.nuvio.colors.background) {
                    item { SearchScopeChips(everything = true) {} }
                    item { androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 4.dp)) { EverythingFilterChips(state) } }
                    everythingSections(state, LiveTvSettings(showInSidebar = false, onDemandEnabled = false), false, 16.dp, emptySet(), emptySet(), null, null, null, null, {}, ticket = true)
                }
            }
        }
        settle()
        save("search-all")
        listOf("BOOKS", "412").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onRoot().performTouchInput { swipeUp() }
        settle()
        save("search-all-down")
        compose.onNodeWithText("2.1 GB").assertIsDisplayed()
    }

    @Test fun whatIsInAnArchiveItem() {
        val find = ArchiveFind("harbor_film", "The Harbor at Night", "Example Pictures", "1941", EverythingKind.Video)
        val item = InternetArchiveFiles.item("""{"metadata":{"identifier":"harbor_film","title":"The Harbor at Night"},"files":[
            {"name":"harbor.mp4","size":"734003200"},{"name":"harbor_programme.pdf","size":"2097152"}]}""")
        var played = ""
        compose.setContent { Look { ArchiveFilesDialog(find, Result.success(item), emptyMap(), {}, { _, file -> played = file.playbackUrl.orEmpty() }, null, {}) } }
        settle()
        compose.onNodeWithText("harbor.mp4").performClick()
        settle()
        // The file says what a touch does, and the menu that opens offers it.
        compose.onAllNodes(androidx.compose.ui.test.hasText("Play") and !androidx.compose.ui.test.hasText("harbor.mp4"))[0].performClick()
        assertEquals("https://archive.org/download/harbor_film/harbor.mp4", played)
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
