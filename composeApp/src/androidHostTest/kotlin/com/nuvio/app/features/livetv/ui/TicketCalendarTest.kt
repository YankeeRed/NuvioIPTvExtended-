package com.nuvio.app.features.livetv.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.livetv.calendar.AiringToday
import com.nuvio.app.features.livetv.calendar.CalendarEntry
import com.nuvio.app.features.livetv.calendar.CalendarFollow
import com.nuvio.app.features.livetv.calendar.CalendarFollowing
import com.nuvio.app.features.livetv.calendar.CalendarGuide
import com.nuvio.app.features.livetv.calendar.CalendarGuideHit
import com.nuvio.app.features.livetv.calendar.CalendarGuideLease
import com.nuvio.app.features.livetv.calendar.CalendarGuideSessions
import com.nuvio.app.features.livetv.calendar.CalendarKind
import com.nuvio.app.features.livetv.calendar.CalendarPhonePlans
import com.nuvio.app.features.livetv.calendar.CalendarReason
import com.nuvio.app.features.livetv.calendar.CalendarRepository
import com.nuvio.app.features.livetv.calendar.CalendarState
import com.nuvio.app.features.livetv.calendar.CalendarTag
import com.nuvio.app.features.livetv.calendar.joinEpisodes
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.data.LiveTvRepository
import com.nuvio.app.features.livetv.model.EpgProgram
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.sports.FollowedTeam
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.SportsSettings
import com.nuvio.app.features.livetv.sports.TeamInfo
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Calendar in the ticket look, with made-up shows and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketCalendarTest {
    @get:Rule val compose = createComposeRule()

    private val hour = 3_600_000L
    /** Wednesday 30 December 2026, 21:20. */
    private val now = 1_798_588_800_000L + 21 * hour + 20 * 60_000L

    @Before fun prepare() {
        val pictures = Interceptor { chain ->
            val name = chain.request.data.toString()
            val wide = name.startsWith("wide")
            SuccessResult(picture(name.substringAfter(' ').hashCode(), if (wide) 640 else 240, 360).asImage(), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
        mockkObject(LiveTvClock, LiveTvRepository, CalendarRepository, CalendarGuide, CalendarGuideSessions, CalendarPhonePlans, SportsRepository)
        every { LiveTvClock.nowMs() } returns now
        every { LiveTvRepository.displayChannels } returns MutableStateFlow(emptyList())
        every { CalendarGuideSessions.acquire() } returns CalendarGuideLease {}
        coEvery { CalendarPhonePlans.runVisible() } coAnswers { awaitCancellation() }
        every { CalendarGuide.isRecording(any()) } returns false
        every { CalendarGuide.isReminder(any()) } returns true
        val entries = entries()
        val seen = entries.first { it.title == "Night Harbor" }
        every { CalendarGuide.hits } returns MutableStateFlow(mapOf(seen.key to listOf(CalendarGuideHit("one:4", "Harbor 4", null, EpgProgram(seen.airMs!!, seen.airMs!! + hour, "Night Harbor")))))
        every { CalendarRepository.state } returns MutableStateFlow(CalendarState(entries))
        every { CalendarRepository.airing } returns MutableStateFlow(AiringToday(SportsDates.dayStart(0), listOf("Morning Market" to 6, "The Long Price" to 11, "Young Hearts of the City" to 12, "Beyond the Bridge" to 14, "Sweet Rooms" to 20).map { (name, at) ->
            CalendarEntry("air $name", CalendarKind.EPISODE, "tvmaze:$name", "series", name, "poster $name", null, season = 1, episode = 2, airMs = SportsDates.dayStart(0) + at * hour, dayMs = SportsDates.dayStart(0))
        } + CalendarEntry("air stream", CalendarKind.EPISODE, "tvmaze:s", "series", "All at Once", null, null, season = 1, episode = 1, dayMs = SportsDates.dayStart(0), streaming = true)))
        every { CalendarRepository.follows } returns MutableStateFlow(emptyList())
        every { CalendarRepository.following } returns MutableStateFlow(listOf(
            following("Night Harbor", CalendarReason.BELL, CalendarReason.WATCHING), following("Paper Moon Detectives", CalendarReason.WATCHING), following("The Fledgling King", CalendarReason.LIBRARY),
            following("Quiet Valley", CalendarReason.BELL), following("Spirit Wheel", CalendarReason.LISTS),
        ))
        every { CalendarRepository.refresh(any()) } just Runs
        every { CalendarRepository.loadAiring(any(), any()) } just Runs
        val follows = SportsFollows(teams = listOf(FollowedTeam("nfl", "Harbor", "Harbor", "HAR", null, null)))
        every { SportsRepository.known } returns MutableStateFlow(listOf(game))
        every { SportsRepository.follows } returns MutableStateFlow(follows)
        every { SportsRepository.settings } returns MutableStateFlow(SportsSettings())
        every { SportsRepository.matches } returns MutableStateFlow(emptyMap())
        every { SportsRepository.eventById(any()) } answers { game.takeIf { it.id == firstArg<String>() } }
        LiveTvPreferences.installPersistence({ null }, {})
        LiveTvPreferences.updateSettings { it.copy(use24HourClock = true, calendarView = "LIST", calendarSports = true, calendarHideWatched = false) }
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

    @After fun restore() {
        LiveTvPreferences.updateSettings { it.copy(use24HourClock = false, calendarView = "LIST") }
        SingletonImageLoader.reset()
        unmockkAll()
    }

    private fun side(name: String, record: String, home: Boolean, color: Long) =
        Side(TeamInfo("nfl", name, name, name, name.take(3).uppercase(), null, color, null, null), null, record, winner = false, home = home)
    private val game by lazy {
        SportsEvent("g", "nfl", SportsDates.dayStart(4) + 13 * hour, true, GameState.PRE, "Harbor at Valley", null, null, side("Harbor", "13-2", false, 0xFF12408CL), side("Valley", "1-14", true, 0xFF0A7D78L))
    }

    private fun following(name: String, vararg why: CalendarReason) = CalendarFollowing(CalendarFollow(name, "series", name, "poster $name"), why.toSet())

    private fun episode(name: String, day: Int, at: Int?, season: Int, episode: Int, title: String?, vararg tags: CalendarTag, network: String? = "Harbor TV", wide: Boolean = true, watched: Boolean = false) = CalendarEntry(
        "$name|$season|$episode", CalendarKind.EPISODE, name, "series", name, "poster $name", if (wide) "wide $name" else null, season = season, episode = episode, episodeTitle = title,
        airMs = at?.let { SportsDates.dayStart(day) + it * hour }, dayMs = SportsDates.dayStart(day), network = network, tags = tags.toList(), watched = watched,
    )

    private fun entries() = listOf(
        episode("Magic Explorers", -4, 10, 1, 13, "Episode 13", CalendarTag.SEASON_FINALE),
        *(1..7).map { episode("Spirit Wheel", -3, 7, 1, it, "Part $it") }.toTypedArray(),
        episode("Expedition Nowhere", -3, 21, 14, 3, "The Lost Gold", watched = true),
        CalendarEntry("film", CalendarKind.MOVIE, "film", "movie", "In-Laws at Sea", "poster film", "wide film", dayMs = SportsDates.dayStart(-1), tags = listOf(CalendarTag.AT_HOME), note = "In theaters Nov 25"),
        episode("Night Harbor", 0, 23, 7, 1, "NIGHTFALL: The Keeper of the Lamp", CalendarTag.SEASON_PREMIERE),
        episode("Paper Moon Detectives", 2, null, 2, 10, "Now You See Me", CalendarTag.SEASON_FINALE, network = "Paper+"),
        episode("The Kept Man of the Princess Knight", 4, 9, 1, 1, "Episode 1", CalendarTag.SERIES_PREMIERE, network = null, wide = false),
        episode("The Fledgling King", 5, 9, 1, 1, null, CalendarTag.SERIES_PREMIERE, network = null),
        episode("Night Harbor", 7, 23, 7, 2, "Low Tide"),
    )

    private fun calendar(opened: MutableList<String> = mutableListOf()) {
        compose.setContent { NuvioTheme(ticketLook = true) { CompositionLocalProvider(LocalTicketLook provides true) { CalendarScreen(onBack = {}, onOpenTitle = { _, _, title -> opened += title }) } } }
        settle()
    }

    @Test fun theDaysToCome() {
        val opened = mutableListOf<String>()
        calendar(opened)
        save("calendar-upcoming")
        listOf("SEASON PREMIERE", "23:00 · Harbor TV", "S7 · E1", "NIGHTFALL: The Keeper of the Lamp", "SEASON FINALE", "Paper+", "TODAY").forEach { compose.onAllNodesWithText(it).onFirst().assertIsDisplayed() }
        compose.onNodeWithText("Harbor 4 · 23:00", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("Night Harbor").onFirst().performClick()
        assertEquals(listOf("Night Harbor"), opened)
        compose.onNodeWithText("HARBOR").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Show").performClick()
        settle()
        saveScreen("calendar-show")
        compose.onNodeWithText("Sports").performClick()
        settle()
        compose.onNodeWithText("SPORTS").assertIsDisplayed()
        compose.onNodeWithText("VALLEY").assertIsDisplayed()
        compose.onNodeWithText("Night Harbor").assertDoesNotExist()
    }

    @Test fun theWeekAndTheMonth() {
        calendar()
        compose.onNodeWithText("WEEK").performClick()
        settle()
        save("calendar-week")
        // The seven episodes of one evening are one thing that day.
        compose.onNodeWithText("+1").assertIsDisplayed()
        compose.onNodeWithText("Night Harbor").assertIsDisplayed()
        compose.onNodeWithText("28").performClick()
        settle()
        compose.onNodeWithText("Nothing that day.").assertIsDisplayed()

        compose.onNodeWithText("MONTH").performClick()
        settle()
        compose.onNodeWithText("DECEMBER 2026").assertIsDisplayed()
        compose.onNodeWithText("30").performClick()
        settle()
        save("calendar-month")
        compose.onNodeWithContentDescription("Next").performClick()
        settle()
        compose.onNodeWithText("JANUARY 2027").assertIsDisplayed()
    }

    @Test fun whatAired() {
        calendar()
        compose.onNodeWithText("RECENTLY AIRED").performClick()
        settle()
        save("calendar-recent")
        compose.onNodeWithText("7 EPISODES").assertIsDisplayed()
        compose.onNodeWithText("S1 · E1–E7").assertIsDisplayed()
        compose.onNodeWithText("IN THEATERS NOV 25").assertIsDisplayed()
        compose.onNodeWithText("Expedition Nowhere").assertIsDisplayed()
        compose.onNodeWithText("Unwatched only").performClick()
        settle()
        compose.onNodeWithText("Expedition Nowhere").assertDoesNotExist()
    }

    @Test fun airingTodayAndFollowing() {
        val opened = mutableListOf<String>()
        calendar(opened)
        compose.onNodeWithText("AIRING TODAY").performClick()
        settle()
        save("calendar-airing")
        listOf("WED 30 DEC", "06:00", "14:00", "STREAMING").forEach { compose.onNodeWithText(it).assertIsDisplayed() }

        compose.onNodeWithText("FOLLOWING").performClick()
        settle()
        save("calendar-following")
        listOf("FOLLOWING", "TODAY", "FRI 1", "YOUR LISTS", "NIGHT HARBOR").forEach { compose.onAllNodesWithText(it).onFirst().assertIsDisplayed() }
        compose.onNodeWithContentDescription("Paper Moon Detectives").performClick()
        settle()
        compose.onNodeWithText("Next: S2 · E10", substring = true).assertIsDisplayed()
        compose.onNodeWithText("OPEN PAGE").performClick()
        assertEquals(listOf("Paper Moon Detectives"), opened)
    }

    @Test fun episodesAreJoinedOnlyWhenNothingIsLost() {
        val aired = listOf(1, 2, 3, 5).map { episode("Spirit Wheel", -3, it, 1, it, null) }
        assertEquals(listOf("S1 · E1–E3, E5"), joinEpisodes(aired, now).map { it.code })
        assertEquals(4, joinEpisodes(aired, now).single().count)
        // Still to come at different times: each can be recorded by itself.
        val coming = listOf(1, 2).map { episode("Spirit Wheel", 1, 20 + it, 1, it, null) }
        assertEquals(2, joinEpisodes(coming, now).size)
        assertEquals(1, joinEpisodes(coming.map { it.copy(airMs = coming[0].airMs) }, now).size)
        // Another season, or another show, stays by itself.
        assertEquals(3, joinEpisodes(listOf(aired[0], aired[1].copy(season = 2), aired[2].copy(contentId = "other")), now).size)
    }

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

    private fun saveScreen(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        // The newest window, or what is under it when nothing but the window is shown.
        val roots = compose.onAllNodes(androidx.compose.ui.test.isRoot())
        val bitmap = roots[roots.fetchSemanticsNodes().indexOfFirst { it.size.width > 0 && it.size.height > 0 }].captureToImage().asAndroidBitmap()
        File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
