package com.nuvio.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.ticketPalette
import com.nuvio.app.features.curio.CurioType
import com.nuvio.app.features.curio.DeckCard
import com.nuvio.app.features.curio.MoodRow
import com.nuvio.app.features.curio.MoodThemed
import com.nuvio.app.features.curio.Shortcuts
import com.nuvio.app.features.curio.color
import com.nuvio.app.features.curio.curioTestPick
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.label
import com.nuvio.app.features.details.MetaCompany
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.components.DetailActions
import com.nuvio.app.features.details.components.DetailAdditionalInfoSection
import com.nuvio.app.features.details.components.DetailHero
import com.nuvio.app.features.details.components.DetailPosterRailSection
import com.nuvio.app.features.details.components.DetailSeriesContent
import com.nuvio.app.features.details.components.TicketDetailOverview
import com.nuvio.app.features.details.components.detailYears
import com.nuvio.app.features.details.components.seriesProgress
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.livetv.ondemand.VodItem
import com.nuvio.app.features.livetv.ondemand.VodKind
import com.nuvio.app.features.livetv.ondemand.VodSort
import com.nuvio.app.features.livetv.record.ChannelSnapshot
import com.nuvio.app.features.livetv.record.LiveTvRecording
import com.nuvio.app.features.livetv.record.RecordedShow
import com.nuvio.app.features.livetv.record.RecordingSchedule
import com.nuvio.app.features.livetv.record.RecordingStatus
import com.nuvio.app.features.livetv.record.SingleRecording
import com.nuvio.app.features.livetv.ui.PickTicket
import com.nuvio.app.features.livetv.ui.RecordedOrder
import com.nuvio.app.features.livetv.ui.RecordedSummary
import com.nuvio.app.features.livetv.ui.RecordingNowTicket
import com.nuvio.app.features.livetv.ui.RecordingPosterTicket
import com.nuvio.app.features.livetv.ui.ScheduleTicket
import com.nuvio.app.features.livetv.ui.VodPosterTicket
import com.nuvio.app.features.livetv.ui.VodSortChips
import com.nuvio.app.features.livetv.ui.bestDescribed
import com.nuvio.app.features.livetv.ui.dailySeed
import com.nuvio.app.features.livetv.ui.orderRecorded
import com.nuvio.app.features.livetv.ui.vodRating
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.ProviderFilterRow
import com.nuvio.app.features.streams.ResumeBanner
import com.nuvio.app.features.streams.SourceStub
import com.nuvio.app.features.streams.StreamDebridCacheState
import com.nuvio.app.features.streams.StreamDebridCacheStatus
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamList
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.TicketStreamsHeader
import com.nuvio.app.features.streams.playsInstantly
import com.nuvio.app.features.streams.sourceStub
import com.nuvio.app.features.watched.watchedItemKey
import org.jetbrains.compose.resources.stringResource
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** The details page, Recordings, On Demand and Tidepool in the ticket look, with made-up titles. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h1500dp-xhdpi")
class FourPagesTicketsTest {
    @get:Rule val compose = createComposeRule()

    /** Plain colours for pictures: nothing is loaded. */
    @Before fun fakePictures() {
        val pictures = Interceptor { chain ->
            val hue = (chain.request.data.toString().hashCode() and 0xffff) % 360f
            SuccessResult(ColorImage(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.55f)), 200, 300), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
    }

    @After fun realPictures() = SingletonImageLoader.reset()

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    private fun show(hue: Float? = null, content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme(ticketLook = true) {
            val page: @Composable () -> Unit = {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { content() }
            }
            if (hue != null) TicketThemed(ticketPalette(hue), page) else page()
        }
    }

    // ---- Details ----

    private fun episode(season: Int, number: Int, released: String?) =
        MetaVideo("tt1:$season:$number", "Episode name $number", released = released, season = season, episode = number, runtime = 50, overview = "Somebody finds a door that was not there the day before, and goes through it.")

    private val series = MetaDetails(
        id = "tt1", type = "series", name = "The Long Way Home", background = "https://example.com/back.jpg", description = "A crew that was sent out for a week comes home after twelve years. ".repeat(4).trim(),
        releaseInfo = "2021-", status = "Returning Series", ageRating = "TV-14", runtime = "50 min", genres = listOf("Drama"), director = listOf("Somebody Else"),
        writer = listOf("Another Name"), networks = listOf(MetaCompany("Channel Nine")), country = "US", language = "en", awards = "Won 3 awards", website = "https://example.com",
        externalRatings = listOf(MetaExternalRating("imdb", 8.4), MetaExternalRating("tmdb", 82.0), MetaExternalRating("trakt", 85.0)),
        videos = listOf(episode(0, 1, "2021-01-01")) + (1..8).map { episode(1, it, "2021-02-0$it") } + (1..5).map { episode(2, it, "2022-02-0$it") } +
            listOf(episode(2, 6, "2999-03-02"), episode(2, 7, "2999-03-09")),
    )

    private fun watched(count: Int) = (1..count).map { watchedItemKey("series", "tt1", 1, it) }.toSet()

    @Test fun progressLeavesOutSpecialsAndFindsTheNextEpisode() {
        val progress = seriesProgress(series, watched(3), emptyMap(), "2023-01-01")!!
        assertEquals(3, progress.watched)
        assertEquals(13, progress.out)
        assertEquals(500, progress.minutesLeft)
        assertEquals(2 to 6, progress.next?.let { it.season to it.episode })
        assertNull(seriesProgress(series.copy(videos = listOf(episode(0, 1, null))), emptySet(), emptyMap(), "2023-01-01"))
    }

    @Test fun theDetailsPageShowsItsFactsAndActionsAtOnce() {
        var played = 0
        var saved = 0
        var marked = 0
        show(200f) {
            DetailHero(series)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                DetailActions("Resume S1 E4", true, false, false, false, false, { played++ }, null, {}, { marked++ }, { saved++ }, null)
                TicketDetailOverview(series, true, true, listOf("imdb", "tmdb", "trakt"), 16.dp, watched(3), emptyMap())
                DetailAdditionalInfoSection(series)
            }
        }
        // The picture shows once its focus is known, which takes a moment.
        compose.waitForIdle()
        Thread.sleep(1_500)
        save("ticket-details")
        compose.onNodeWithText("3 / 13 watched").assertIsDisplayed()
        compose.onNodeWithText("Resume S1 E4").performClick()
        compose.onNode(hasContentDescription("library", substring = true, ignoreCase = true)).performClick()
        compose.onNode(hasContentDescription("watched", substring = true, ignoreCase = true)).performClick()
        assertEquals(listOf(1, 1, 1), listOf(played, saved, marked))
    }

    @Test fun episodesAreTornTickets() {
        var opened: MetaVideo? = null
        show(200f) {
            Column(Modifier.padding(16.dp)) {
                DetailSeriesContent(series, episodeCardStyle = com.nuvio.app.features.details.MetaEpisodeCardStyle.List, watchedKeys = watched(3), onEpisodeClick = { opened = it })
            }
        }
        save("ticket-episodes")
        compose.onNodeWithText("Episode name 2").performClick()
        assertEquals(2, opened?.episode)
    }

    @Test fun aSeriesThatIsOverSaysFromWhenToWhen() {
        assertEquals("2012–18", detailYears(series.copy(releaseInfo = "2012-2018")))
        assertEquals("2012–18", detailYears(series.copy(releaseInfo = "2012-01-06", lastAirDate = "2018-07-03", status = "Ended")))
        assertEquals("2021", detailYears(series.copy(lastAirDate = "2022-02-05")))
        assertEquals("1998–2003", detailYears(series.copy(releaseInfo = "1998–2003")))
        assertNull(detailYears(series.copy(releaseInfo = null)))
    }

    @Test fun seasonPostersAndWideEpisodeCardsAreStillThere() {
        var held: Int? = null
        show(20f) {
            Column(Modifier.padding(16.dp)) {
                DetailSeriesContent(series.copy(seasonPosters = mapOf(1 to "https://example.com/s1.jpg", 2 to "https://example.com/s2.jpg")), watchedKeys = watched(3), onSeasonLongPress = { held = it })
            }
        }
        save("ticket-seasons")
        compose.onNodeWithText("Posters").performClick()
        save("ticket-seasons-text")
        compose.onNodeWithText("Season 2").assertIsDisplayed().performTouchInput { longClick() }
        assertEquals(2, held)
    }

    // ---- Sources ----

    private fun source(name: String, description: String, cached: Boolean = false, addon: String = "AIOStreams") =
        StreamItem(name = name, description = description, url = "https://example.com/${name.hashCode()}/${description.hashCode()}", addonName = addon, addonId = "addon:$addon",
            debridCacheStatus = if (cached) StreamDebridCacheStatus("torbox", "TorBox", StreamDebridCacheState.CACHED) else null)

    private val sources = listOf(
        source("1080p | The Long Way Home", "The.Long.Way.Home.S01E04.1080p.BluRay.x265.10bit.Dual-Audio.FLAC\n💾 1.4 GB", cached = true),
        source("2160p | The Long Way Home", "The.Long.Way.Home.S01E04.2160p.WEB-DL.HEVC.HDR.AAC\n💾 3.8 GB", cached = true),
        source("The Long Way Home", "The.Long.Way.Home.S01.720p.WEBRip.x264\n820 MB"),
        source("Watch it here", "No details"),
    )

    @Test fun aSourceSaysWhatItIsOnItsStub() {
        assertEquals(SourceStub("1080p", "BluRay", 1_503_238_553L), sourceStub(sources[0]))
        assertEquals("4K", sourceStub(sources[1]).quality)
        assertEquals("720p", sourceStub(sources[2]).quality)
        assertEquals(true, sourceStub(sources[3]).isEmpty)
        assertEquals(true, sourceStub(sources[0].copy(isNotice = true)).isEmpty)
        assertEquals(listOf(true, true, false, false), sources.map { it.playsInstantly() })
        assertEquals(true, source("[TB+] Torrentio", "1080p").playsInstantly())
        assertEquals(false, source("[TB download] Torrentio", "1080p").playsInstantly())
        assertEquals(false, source("⏳ TorBox", "1080p").playsInstantly())
    }

    @Test fun sourcesAreTicketsWithTheBestOneMarked() {
        var picked: StreamItem? = null
        var held: StreamItem? = null
        show(54f) {
            Box {
                TicketStreamsHeader(1, 4, "What It Takes to Come Home", "The Long Way Home", null, "April 10, 2021 · 23m")
            }
            ResumeBanner(positionMs = 462_000L, durationMs = 1_380_000L, modifier = Modifier.padding(horizontal = 16.dp))
            val groups = listOf(AddonStreamGroup("AIOStreams", "addon:AIOStreams", sources), AddonStreamGroup("Torrentio", "addon:Torrentio", listOf(source("Other", "1080p WEB-DL 2 GB", addon = "Torrentio"))))
            ProviderFilterRow(groups, null, {}, {})
            StreamList(
                StreamsUiState(groups = groups), debridEnabled = true, appendInstantServiceToDefaultName = true, onStreamSelected = { stream, _, _ -> picked = stream },
                onStreamLongPress = { held = it }, resumePositionMs = null, resumeProgressFraction = null, modifier = Modifier.height(1000.dp),
            )
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Best match").fetchSemanticsNodes().isNotEmpty() }
        save("ticket-sources")
        compose.onNodeWithText("15m left").assertIsDisplayed()
        compose.onNodeWithText("4 sources · 2 instant").assertIsDisplayed()
        compose.onNodeWithText("1 source").assertIsDisplayed()
        compose.onNodeWithText("Watch it here").performClick()
        assertEquals("Watch it here", picked?.name)
        compose.onNodeWithText("1080p | The Long Way Home").performTouchInput { longClick() }
        assertEquals(sources[0], held)
    }

    @Test fun moreLikeThisHasTheYearAndRatingOnTheStub() {
        var opened: MetaPreview? = null
        show(54f) {
            DetailPosterRailSection(
                "More like this", (1..3).map { MetaPreview("tt10$it", "series", "Another Show $it", poster = "https://example.com/p$it.jpg", releaseInfo = "201$it-2020", imdbRating = "8.$it") },
                watchedKeys = emptySet(), headerHorizontalPadding = 16.dp, onPosterClick = { opened = it },
            )
        }
        save("ticket-more-like-this")
        compose.onNodeWithText("2011").assertIsDisplayed()
        compose.onNodeWithText("★ 8.1").performClick()
        assertEquals("tt101", opened?.id)
    }

    // ---- Recordings ----

    private fun recording(id: String, title: String, minutes: Int, gb: Double, episode: String? = null) = LiveTvRecording(
        id = id, channelKey = "c", channelName = "Channel Nine", channelLogo = null, title = title, episode = episode, startedAtMs = 1_700_000_000_000L + id.hashCode() * 1000L,
        stopAtMs = 1_700_003_600_000L, status = RecordingStatus.DONE, durationSec = minutes * 60.0, sizeBytes = (gb * 1024 * 1024 * 1024).toLong(), dir = "/r/$id",
    )

    @Test fun recordingsCanBeOrdered() {
        val film = recording("a", "zebra", 90, 2.0)
        val show = RecordedShow("show:b", "Big Show", listOf(recording("b1", "Big Show", 30, 1.5), recording("b2", "Big Show", 30, 1.5)))
        val news = recording("c", "Late news", 30, 0.4)
        val all = listOf(SingleRecording(film), show, SingleRecording(news))
        fun keys(order: RecordedOrder, vararg seen: String) = orderRecorded(all, order) { it.id in seen }.map { if (it is RecordedShow) "b" else (it as SingleRecording).rec.id }
        assertEquals(listOf("a", "b", "c"), keys(RecordedOrder.Newest, "a"))
        assertEquals(listOf("b", "c", "a"), keys(RecordedOrder.Az))
        assertEquals(listOf("b", "a", "c"), keys(RecordedOrder.Largest))
        // One episode left keeps the whole show.
        assertEquals(listOf("b", "c"), keys(RecordedOrder.Unwatched, "a", "b1"))
        assertEquals(listOf("c"), keys(RecordedOrder.Unwatched, "a", "b1", "b2"))
    }

    @Test fun recordingsAreTickets() {
        val picked = mutableListOf<Any>()
        show {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val list = listOf(recording("a", "The Late Film", 124, 4.2), recording("b", "Kitchen Stories", 28, 0.9))
                RecordingNowTicket(list[0].copy(status = RecordingStatus.RECORDING), "The Late Film", 2_460.0, { picked += "now" }, {})
                SlantedTabs(listOf("Recorded 2", "Scheduled 1", "Series"), "Recorded 2", {}, Modifier.height(48.dp)) { it }
                RecordedSummary(list, 1, RecordedOrder.Newest) { picked += it }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RecordingPosterTicket("The Late Film", "Sat 4 Jan", false, "https://example.com/1.jpg", null, "2h 4m", "4.2 GB", null, true, {}, {}, Modifier.weight(1f))
                    RecordingPosterTicket("Kitchen Stories", "Sun 5 Jan", false, "https://example.com/2.jpg", null, "12m left", "", 0.6f, false, {}, {}, Modifier.weight(1f))
                    RecordingPosterTicket("Big Show", "Mon 6 Jan", false, null, null, "12 episodes", "", null, false, {}, {}, Modifier.weight(1f))
                }
                val channel = ChannelSnapshot("c", "s", "Channel Nine", null, "http://example.com", emptyMap(), null)
                ScheduleTicket(RecordingSchedule("s", channel, "Evening Match", "Round 4", null, 1_700_000_000_000L, 1_700_007_200_000L, false), "https://example.com/3.jpg") { picked += "schedule" }
            }
        }
        save("ticket-recordings")
        compose.onNodeWithText("Largest").performClick()
        compose.onNodeWithText("Evening Match").performClick()
        assertEquals(listOf<Any>(RecordedOrder.Largest, "schedule"), picked)
    }

    // ---- On Demand ----

    private fun film(n: Int, icon: String? = "https://example.com/v$n.jpg", rating: String? = "7.${n}4", plot: String? = "Two people who should not trust each other have one night to get across the city.") =
        VodItem("p", VodKind.MOVIE, "$n", "Night Train $n", icon, "g", "mp4", null, 2015 + n, rating, 0L, genre = "Thriller, Drama", plot = plot, durationSecs = 6_480L)

    @Test fun theBestDescribedTitlesArePickedForTheDay() {
        val bare = film(1, icon = null, rating = null, plot = null)
        assertEquals(listOf("2", "3"), bestDescribed(listOf(bare, film(2), film(3)), 2).map { it.id })
        assertEquals("7.2", vodRating(film(2)))
        assertNull(vodRating(film(2, rating = "0")))
        assertNull(vodRating(film(2, rating = "n/a")))
        assertNotEquals(dailySeed(20_000), dailySeed(20_001))
        assertEquals(dailySeed(20_000), dailySeed(20_000))
    }

    @Test fun onDemandIsTickets() {
        var opened: String? = null
        val sort = mutableStateOf(VodSort.DEFAULT)
        show {
            PickTicket(film(3), "Night Train to the End of the Line", "https://example.com/v3.jpg", Modifier.padding(16.dp), 363.dp) { opened = "pick" }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VodPosterTicket(film(1), "Night Train 1", "https://example.com/v1.jpg", false, Modifier.weight(1f)) { opened = "one" }
                VodPosterTicket(film(2), "Night Train 2", null, true, Modifier.weight(1f)) {}
                VodPosterTicket(film(4, icon = null), "A film without any picture", null, false, Modifier.weight(1f)) {}
            }
            VodSortChips(sort.value, 1_204) { sort.value = it }
        }
        save("ticket-on-demand")
        compose.onNodeWithText("Night Train to the End of the Line").performClick()
        assertEquals("pick", opened)
        compose.onNodeWithText("A–Z").performClick()
        assertEquals(VodSort.NAME_AZ, sort.value)
    }

    // ---- Tidepool ----

    @Test fun tidepoolWearsTheColorsOfItsMood() {
        val rated = mutableListOf<CurioRating>()
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                MoodThemed(CurioMoodId.Romantic.color) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SlantedTabs(CurioType.entries, CurioType.All, {}, Modifier.height(48.dp)) { stringResource(it.label) }
                        MoodRow(CurioMoodId.Romantic) {}
                        DeckCard(curioTestPick(1), CurioRating.Liked, CurioMoodId.Romantic.color, onOpen = {}, onRate = { rated += it }, onMore = {}, place = "1 / 6")
                        Shortcuts(onDice = {}, onStats = {})
                    }
                }
            }
        }
        save("ticket-tidepool")
        compose.onNode(hasContentDescription("Love it")).performClick()
        assertEquals(listOf(CurioRating.Loved), rated)
    }
}
