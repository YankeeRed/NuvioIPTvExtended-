package com.nuvio.app.features.home.ticket

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioDockedBar
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.withDuplicateSafeLazyKeys
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.components.HomeContinueWatchingSection
import com.nuvio.app.features.home.components.HomeUpcomingEpisode
import com.nuvio.app.features.home.components.HomeUpcomingSection
import com.nuvio.app.features.home.components.rememberContinueWatchingLayout
import com.nuvio.app.features.home.sagas.Saga
import com.nuvio.app.features.home.sagas.SagaProgress
import com.nuvio.app.features.home.sagas.SagaTicket
import com.nuvio.app.features.home.sagas.sagaOrder
import com.nuvio.app.features.livetv.home.HomeChannelEntry
import com.nuvio.app.features.livetv.model.EpgProgram
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsWatchGame
import com.nuvio.app.features.livetv.sports.TeamInfo
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.CountedEpisode
import com.nuvio.app.features.watchprogress.EpisodesLeftRepository
import kotlin.test.assertTrue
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
import kotlin.test.assertIs

/** Home in the ticket look, with made-up titles and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeTicketTest {
    @get:Rule val compose = createComposeRule()

    @Before fun fakePictures() {
        val pictures = Interceptor { chain ->
            val name = chain.request.data.toString()
            val wide = !name.startsWith("poster")
            SuccessResult(picture(name.substringAfter(' ').hashCode(), if (wide) 640 else 200, if (wide) 360 else 300).asImage(), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
        HomePage.current = HomePage.All
        HomeTicketColors.palette = TicketPalette.Amber
        // Six more episodes of the show on the first ticket.
        val counted = EpisodesLeftRepository::class.java.getDeclaredField("_shows").apply { isAccessible = true }.get(EpisodesLeftRepository)
        @Suppress("UNCHECKED_CAST")
        (counted as MutableStateFlow<Map<String, List<CountedEpisode>>>).value = mapOf("tt100" to (1..12).map { CountedEpisode(2, it, 1_000L) })
    }

    @After fun realPictures() {
        SingletonImageLoader.reset()
        HomePage.current = HomePage.All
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

    private fun title(id: Int, name: String, type: String, genre: String, vararg extra: String) = MetaPreview(
        id = "tt$id", type = type, name = name, poster = "poster $name", banner = "banner $name", genres = listOf(genre, *extra),
        runtime = if (type == "movie") "152 min" else null, releaseInfo = "2024", ageRating = "PG-13", imdbRating = "7.6",
    )

    private val movies = listOf("Night Harbor", "The Glass Orchard", "Paper Lanterns", "Coldwater", "Last Train North", "Saltline", "Ember Road")
        .mapIndexed { i, name -> title(i + 1, name, "movie", "Sci-Fi") }
    private val shows = listOf("Harbor Lights", "The Long Way Back to Willow Creek", "Station Nine", "Low Tide", "Graveyard Shift")
        .mapIndexed { i, name -> title(i + 100, name, "series", "Drama") }
    private val anime = listOf("Moonlit Courier", "Tiny Dragon Cafe", "Blade of Dawn", "Sky Garden")
        .mapIndexed { i, name -> title(i + 200, name, "series", "Animation").copy(id = "kitsu:$i") }

    private fun row(key: String, name: String, items: List<MetaPreview>) =
        HomeCatalogSection(key, name, "", "Add-on", CatalogTarget.Addon("https://example.com/manifest.json", "movie", key), items, availableItemCount = 80)

    private val rows = listOf(row("popular", "Popular movies", movies), row("shows", "New shows", shows.reversed()), row("anime", "Anime this season", anime))

    private fun watching(show: MetaPreview, season: Int?, episode: Int?, name: String?, done: Float, minutes: Int) = ContinueWatchingItem(
        parentMetaId = show.id, parentMetaType = show.type, videoId = "${show.id}:$season:$episode", title = show.name, subtitle = "", imageUrl = "still ${show.name}",
        poster = show.poster, background = show.banner, seasonNumber = season, episodeNumber = episode, episodeTitle = name,
        resumePositionMs = (minutes * 60_000L * done).toLong(), durationMs = minutes * 60_000L, progressFraction = done,
    )

    private val home = HomeWatching(
        listOf(watching(shows[0], 2, 9, "The Storm Door", 0.52f, 48), watching(movies[1], null, null, null, 0.3f, 131), watching(anime[0], 1, 4, "A Letter for the Moon", 0.2f, 24)),
        emptyList(),
        listOf(
            HomeUpcomingEpisode(shows[2].id, "series", shows[2].name, 2, 1, "Signals", "2027-01-05T02:00:00Z", 1_799_114_400_000, shows[2].banner),
            HomeUpcomingEpisode(anime[2].id, "series", anime[2].name, 1, 11, null, "2027-01-08T14:00:00Z", 1_799_416_800_000, anime[2].banner),
        ),
    )

    @Composable private fun Home() {
        val cw = rememberLazyListState()
        val coming = rememberLazyListState()
        val layout = rememberContinueWatchingLayout(411f)
        HomeTicketContent(
            ui = HomeUiState(heroItems = listOf(movies[0], shows[1], anime[0], movies[2]), sections = rows),
            rows = rows.map { HomeCatalogSettingsItem(it.key, it.title, "Add-on") }.withDuplicateSafeLazyKeys(HomeCatalogSettingsItem::key),
            watching = home, curioRows = emptyList(), emptyLiveRowIds = emptySet(), listState = rememberLazyListState(), rowStates = listOf(cw, coming),
            heroEnabled = true, loadingHero = false, loading = false, showSagas = false, showVideos = false, problem = null,
            onOpen = {}, onPlay = { played += it.name }, onToggleList = {}, onSagaClick = {},
            watchingRows = { shown, padding ->
                if (shown.continuing.isNotEmpty()) item {
                    HomeContinueWatchingSection(
                        shown.continuing, ContinueWatchingSectionStyle.Card, WatchProgressSource.NUVIO_SYNC, sectionPadding = padding, layout = layout, listState = cw,
                        modifier = Modifier.padding(bottom = 14.dp), onItemClick = {},
                    )
                }
                if (shown.episodes.isNotEmpty()) item { HomeUpcomingSection(shown.episodes, layout, padding, coming, {}, Modifier.padding(bottom = 14.dp)) }
            },
            catalogRow = { section, numbered, padding ->
                HomeCatalogRowSection(section, Modifier.padding(bottom = 14.dp), sectionPadding = padding, onViewAllClick = {}, onPosterClick = {}, numbered = numbered)
            },
            curioRow = { _, _ -> }, collectionRow = { null },
        )
    }

    private val played = mutableListOf<String>()

    @Composable private fun Look(content: @Composable () -> Unit) = NuvioTheme(ticketLook = true) { CompositionLocalProvider(LocalTicketLook provides true, content = content) }

    @Composable private fun Bar(player: Boolean) = TicketThemed(HomeTicketColors.palette) {
        val colors = MaterialTheme.nuvio.colors
        NuvioDockedBar(
            listOf("Home" to Icons.Filled.Home, "Search" to Icons.Filled.Search, "Library" to Icons.Filled.VideoLibrary, "Live TV" to Icons.Filled.LiveTv, "Settings" to Icons.Filled.Settings)
                .mapIndexed { i, (name, icon) -> FloatingNavigationItem(name, i == 0, {}, icon) },
        ) {
            // The real player is in the other module; this holds its place.
            if (player) Column(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, top = 9.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(44.dp).background(colors.accent.copy(alpha = 0.4f)))
                    Column { Text("A song", color = colors.textPrimary); Text("A band", color = colors.textMuted) }
                }
                Box(Modifier.fillMaxWidth(0.4f).height(3.dp).background(colors.accent))
            }
        }
    }

    @Composable private fun Phone(player: Boolean = true) = Look {
        Box(Modifier.fillMaxSize()) {
            Home()
            Box(Modifier.align(Alignment.BottomCenter)) { Bar(player) }
        }
    }

    @Test fun everyPageShowsItsOwnTitles() {
        compose.setContent { Phone() }
        compose.waitForIdle()
        compose.onNodeWithText("ALL").assertIsDisplayed()
        compose.onNodeWithText("Night Harbor").assertIsDisplayed()
        settle(); save("home-all")
        playInFront().performClick()
        assertEquals(listOf("Night Harbor"), played)
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.12f) }
        settle(); save("home-all-down")

        compose.onNodeWithText("SERIES").performClick()
        settle(); save("home-series")
        compose.onAllNodesWithText("Night Harbor").fetchSemanticsNodes().let { assertEquals(0, it.size) }
        compose.onNodeWithText("ANIME").performClick()
        settle(); save("home-anime")
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.12f) }
        settle(); save("home-anime-down")
        compose.onNodeWithText("MOVIES").performClick()
        settle(); save("home-movies")
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.12f) }
        settle(); save("home-movies-down")
    }

    @Test fun allShowsTheLastTwoOfEachKind() {
        fun item(type: String, id: String, season: Int? = null) = ContinueWatchingItem(
            parentMetaId = id, parentMetaType = type, videoId = id, title = id, subtitle = "", imageUrl = null,
            seasonNumber = season, episodeNumber = season, episodeTitle = null, resumePositionMs = 1, durationMs = 10, progressFraction = 0.1f,
        )
        val items = listOf(
            item("series", "tt1", 1), item("series", "tt2", 1), item("series", "tt3", 1), item("movie", "tt4"), item("movie", "tt5"), item("movie", "tt6"),
            item("series", "kitsu:1", 1), item("series", "tt7", 1), item("anime", "x", 1), item("series", "tt8", 2),
        )
        val times = mapOf("tt1" to 10L, "tt2" to 90L, "tt3" to 50L, "tt4" to 20L, "tt5" to 80L, "tt6" to 30L, "kitsu:1" to 5L, "tt7" to 7L, "x" to 95L)
        val picked = latestOfEachKind(items, times, HomeSorter(setOf("tt7")))
        assertEquals(listOf("x", "tt2", "tt5", "tt3", "tt6", "tt7"), picked.map { it.parentMetaId })
        assertEquals(listOf("tt8"), latestOfEachKind(items.takeLast(1), emptyMap(), HomeSorter(emptySet())).map { it.parentMetaId })
    }

    private fun begun(id: String, at: Long, podcast: Boolean, open: () -> Unit = {}, remove: () -> Unit = {}) =
        ContinueMedia(id, "$id title", "$id maker", "https://example.com/$id.jpg", 20 * 60_000L, 65 * 60_000L, at, podcast, open, remove)

    @Test fun aPodcastTicketGoesOnAndCanBeRemoved() {
        var opened = 0
        var removed = 0
        compose.setContent {
            Look {
                TicketThemed(TicketPalette.Amber) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ContinueMediaTicket(begun("Podcast", 1, true, { opened++ }, { removed++ }))
                        ContinueMediaTicket(begun("Video", 1, false))
                    }
                }
            }
        }
        settle(); save("home-continue-media")
        compose.onNodeWithText("Podcast maker").assertIsDisplayed()
        compose.onAllNodes(hasClickAction())[0].performClick()
        assertEquals(1, opened)
        compose.onAllNodes(hasClickAction())[0].performTouchInput { longClick() }
        compose.onNodeWithText("Remove").performClick()
        assertEquals(1, removed)
    }

    @Test fun aSpecialIsNotACountOfEpisodesLeft() {
        compose.setContent {
            Look { TicketThemed(TicketPalette.Amber) { HomeContinueWatchingSection(listOf(watching(shows[1], 0, 3, "The Beach Day", 0.2f, 4)), ContinueWatchingSectionStyle.Card, WatchProgressSource.NUVIO_SYNC) } }
        }
        settle(); save("home-continue-special")
        compose.onNodeWithText("Special").assertIsDisplayed()
        compose.onNodeWithText("3M", ignoreCase = true).assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Episode").fetchSemanticsNodes().size)
    }

    @Test fun onlyTheLastTwoPodcastsAndVideosAreInTheRow() {
        val all = listOf(begun("v1", 1, false), begun("p1", 2, true), begun("v2", 3, false), begun("p2", 4, true), begun("v3", 5, false), begun("p3", 6, true))
        assertEquals(listOf("p3", "v3", "p2", "v2"), lastMedia(all, videos = true).map { it.id })
        assertEquals(listOf("p3", "p2"), lastMedia(all, videos = false).map { it.id })
        // One row in the order things were last on, whatever they are.
        val times = mapOf("movie" to 9L, "video" to 7L, "show" to 5L, "podcast" to 2L)
        assertEquals(listOf("movie", "video", "show", "podcast", "announced"), latestFirst(listOf("show", "announced", "podcast", "movie", "video"), times::get))
    }

    @Test fun showsStayVisibleNextToAPodcast() {
        var items by mutableStateOf(emptyList<ContinueWatchingItem>())
        val podcast = listOf(begun("Podcast", 1, true))
        compose.setContent {
            Look { TicketThemed(TicketPalette.Amber) { HomeContinueWatchingSection(items, ContinueWatchingSectionStyle.Card, WatchProgressSource.NUVIO_SYNC, media = podcast, times = mapOf("tt1" to 5L)) } }
        }
        compose.onNodeWithText("Podcast title").assertIsDisplayed()
        fun show() = ContinueWatchingItem("tt1", "movie", "tt1", "Night Harbor", "", null, resumePositionMs = 1, durationMs = 10, progressFraction = 0.1f)
        // The same show again, as a new object: Home makes a new list whenever something about it changes.
        repeat(3) {
            items = List(1) { show() } + List(it % 2) { show().copy(parentMetaId = "tt2", videoId = "tt2", title = "Foxes") }
            settle()
            compose.onNodeWithText("Night Harbor").assertIsDisplayed()
            val left = { name: String -> compose.onNodeWithText(name).fetchSemanticsNode().positionInRoot.x }
            assertTrue(left("Night Harbor") < left("Podcast title"))
        }
        save("home-continue-podcast")
    }

    @Config(qualifiers = "w340dp-h620dp-xhdpi")
    @Test fun homeFitsASmallPhone() {
        compose.setContent { Phone(player = false) }
        settle()
        save("home-small")
        playInFront().assertIsDisplayed()
    }

    @Test fun theBarHasNamesAndSaysWhichPageIsOpen() {
        compose.setContent { Look { Box(Modifier.fillMaxWidth().height(200.dp).background(MaterialTheme.nuvio.colors.background), Alignment.BottomCenter) { Bar(true) } } }
        listOf("Search", "Library", "Live TV", "Settings").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Home").assertIsSelected()
        save("docked-bar")
    }

    private fun team(id: String, name: String, color: Long) = TeamInfo("basketball/nba", id, name, name, name.take(3).uppercase(), null, color, null, null)
    private fun game(state: GameState, start: Long, score: Pair<String, String>?) = SportsWatchGame(
        SportsEvent(
            "g$start", "basketball/nba", start, true, state, "Foxes at Bears", null, if (state == GameState.LIVE) "3rd · 4:12" else null,
            Side(team("2", "River Foxes", 0xFFB45309), score?.first, null, false, false), Side(team("3", "North Bears", 0xFF047857), score?.second, null, false, true),
            progress = 0.6f,
        ),
        emptyList(),
    )
    private fun channel(name: String) = LiveChannel(name, "s", "List", name, null, null, null, "g", "News", 4, "https://example.com/$name")

    @Test fun liveTickets() {
        val now = System.currentTimeMillis()
        val live = game(GameState.LIVE, now - 3_600_000, "58" to "61")
        val later = game(GameState.PRE, now + 5_400_000, null)
        val entry = HomeChannelEntry(channel("City News"), EpgProgram(now - 1_200_000, now + 1_380_000, "Evening Report"), null)
        assertIs<LivePick.Game>(livePick(listOf(later), listOf(live), listOf(entry)))
        assertIs<LivePick.Channel>(livePick(listOf(later), emptyList(), listOf(entry)))
        compose.setContent {
            Look {
                TicketThemed(TicketPalette.Live) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        GameHero(live, now, use24h = false, hideScores = false, pictureHeight = 250.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GameTicket(live, now, false, false, {}, {}) }
                        GameTicket(later, now, false, false, {}, {})
                    }
                }
            }
        }
        save("home-live")
    }

    @Test fun channelAndSagaTickets() {
        val now = System.currentTimeMillis()
        val entry = HomeChannelEntry(channel("City News"), EpgProgram(now - 1_200_000, now + 1_380_000, "Evening Report"), null)
        val order = sagaOrder("Release order", (1..6).joinToString("\n", prefix = "# All\n") { "Film $it (200$it)" })
        val saga = Saga("test", "The Night Harbor Saga", "NH", 0xFFE05AA0, listOf(order))
        compose.setContent {
            Look {
                TicketThemed(TicketPalette.Live) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ChannelHero(entry, now, pictureHeight = 220.dp)
                        ChannelTicket(entry, now, {}, {})
                        SagaTicket(saga, order, SagaProgress(emptyMap(), done = 2, total = 6, next = order.stops[2]), isNew = true, onHold = {}, onClick = {})
                        Spacer(Modifier.width(1.dp))
                    }
                }
            }
        }
        compose.onNodeWithText("The Night Harbor Saga").assertIsDisplayed()
        save("home-live-channel")
    }

    /** The tickets to the left and right of the one in front have a Play button too, off the screen. */
    private fun playInFront() = compose.onAllNodesWithText("Play").let { all ->
        all[all.fetchSemanticsNodes().indices.first { all[it].isDisplayed() }]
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
