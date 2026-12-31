package com.nuvio.app.features.livetv.ui.sports

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.data.LiveTvRepository
import com.nuvio.app.features.livetv.model.EpgProgram
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.sports.ChannelMatch
import com.nuvio.app.features.livetv.sports.FollowedTeam
import com.nuvio.app.features.livetv.sports.FormRow
import com.nuvio.app.features.livetv.sports.GameExtras
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.MatchReason
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.SportsSettings
import com.nuvio.app.features.livetv.sports.Standings
import com.nuvio.app.features.livetv.sports.StandingsColumn
import com.nuvio.app.features.livetv.sports.StandingsGroup
import com.nuvio.app.features.livetv.sports.StandingsKind
import com.nuvio.app.features.livetv.sports.StandingsRow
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
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Sports in the ticket look: the teams' colors meet on every game. Made-up teams and channels. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketSportsTest {
    @get:Rule val compose = createComposeRule()

    private val nfl = "football/nfl"
    private val hour = 3_600_000L
    /** Wednesday 30 December 2026, 21:20. */
    private val now = 1_798_588_800_000L + 21 * hour + 20 * 60_000L

    private val hawks = team("1", "Harbor", "Hawks", "HAR", 0xFF12408CL)
    private val foxes = team("2", "Valley", "Foxes", "VAL", 0xFF0A7D78L)
    private val bears = team("3", "North Ridge", "Bears", "NOR", 0xFF7A1F2BL)
    private val owls = team("4", "Bay City", "Owls", "BAY", 0xFF5B2A86L)
    private val kings = team("5", "Stone River", "Kings", "STO", 0xFFB3541EL)
    private val gulls = team("6", "Cape", "Gulls", "CAP", 0xFF1E1E1EL)

    private val soon = game("soon", hawks, foxes, GameState.PRE, now + 3 * 24 * hour - 7 * hour, records = "13-2" to "8-7").copy(week = 17, broadcasts = listOf("Harbor TV"))
    private val live = game("live", bears, owls, GameState.LIVE, now - hour, "21" to "17", "3rd · 4:12").copy(progress = 0.6f)
    private val tonight = game("tonight", kings, gulls, GameState.PRE, now + hour)
    private val over = game("over", owls, hawks, GameState.POST, now - 4 * 24 * hour, "10" to "31", "Final")
    private val open = game("open", hawks, bears, GameState.PRE, SportsDates.localDate(2027, 1, 10)).copy(hasTime = false, note = "Time to be confirmed", noteCode = "tbc")
    private val games = listOf(over, live, tonight, soon, open)

    private val table = Standings(
        nfl, "2026", StandingsKind.RECORD,
        listOf("wins" to "W", "losses" to "L", "ties" to "T", "winPercent" to "PCT", "conf" to "CONF", "streak" to "STRK").map { (key, label) -> StandingsColumn(key, label) },
        listOf(
            StandingsGroup("AFC East", "American Football Conference", listOf(row(hawks, 1, 13, 2, 0, "W5", "z", "Clinched Division"), row(foxes, 2, 8, 7, 0, "L1"), row(gulls, 3, 3, 12, 0, "L4", "e"))),
            StandingsGroup("AFC North", "American Football Conference", listOf(row(owls, 1, 10, 4, 1, "W2", "x"), row(bears, 2, 7, 8, 0, "L2"))),
            StandingsGroup("NFC West", "National Football Conference", listOf(row(kings, 1, 11, 4, 0, "W1"))),
        ), "ESPN", now,
    )

    private fun team(id: String, place: String, name: String, abbr: String, color: Long) = TeamInfo(nfl, id, name, "$place $name", abbr, place, color, null, "crest $name")

    private fun row(team: TeamInfo, pos: Int, wins: Int, losses: Int, ties: Int, streak: String, clincher: String? = null, said: String? = null) = StandingsRow(
        team.id, team.fullName, team.name, team.abbr, team.logo, pos,
        mapOf("wins" to "$wins", "losses" to "$losses", "ties" to "$ties", "winPercent" to ".${wins * 1000 / 15}", "conf" to "$wins-$losses", "streak" to streak),
        clincher = clincher, clincherText = said, seed = pos, sortValue = wins / 15.0, color = team.color,
    )

    private fun game(id: String, away: TeamInfo, home: TeamInfo, state: GameState, start: Long, score: Pair<String, String>? = null, status: String? = null, records: Pair<String, String>? = null) = SportsEvent(
        id, nfl, start, true, state, "${away.name} at ${home.name}", null, status,
        Side(away, score?.first, records?.first, score != null && score.first.toInt() > score.second.toInt() && state == GameState.POST, home = false),
        Side(home, score?.second, records?.second, score != null && score.second.toInt() > score.first.toInt() && state == GameState.POST, home = true),
    )

    private fun channel(number: Int, name: String) = LiveChannel("one:$number", "one", "My TV", name, null, null, null, "one/sports", "Sports", number, "http://tv.example/$number")

    @Before fun prepare() {
        val pictures = Interceptor { chain -> SuccessResult(picture(chain.request.data.toString().hashCode(), 200, 200).asImage(), chain.request) }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
        mockkObject(LiveTvClock, LiveTvRepository, SportsRepository)
        every { LiveTvClock.nowMs() } returns now
        val channels = listOf(
            channel(1, "NFL | Harbor Hawks at Valley Foxes | Harbor TV FHD"), channel(2, "NFL | Harbor Hawks at Valley Foxes | Sky Harbor 4K"), channel(3, "NFL | Harbor Hawks at Valley Foxes | Nine Sports HD"),
        )
        every { LiveTvRepository.channels } returns MutableStateFlow(channels)
        every { LiveTvRepository.displayChannels } returns MutableStateFlow(channels)
        val follows = SportsFollows(teams = listOf(hawks, owls).map { FollowedTeam(nfl, it.id, it.fullName, it.abbr, it.color, it.logo) }, pins = listOf(nfl), setUp = true)
        every { SportsRepository.settings } returns MutableStateFlow(SportsSettings(autoCheckChannels = false))
        every { SportsRepository.follows } returns MutableStateFlow(follows)
        every { SportsRepository.events } returns MutableStateFlow(games)
        every { SportsRepository.known } returns MutableStateFlow(games)
        every { SportsRepository.listingKnown } returns MutableStateFlow(games)
        val shown = EpgProgram(soon.startMs, soon.startMs + 3 * hour, "Hawks at Foxes")
        every { SportsRepository.matches } returns MutableStateFlow(mapOf(
            soon.id to channels.map { ChannelMatch(it, 90, MatchReason.ChannelName, shown, "HD", false) },
            live.id to channels.take(1).map { ChannelMatch(it, 90, MatchReason.ChannelName, null, "HD", false) },
        ))
        every { SportsRepository.loading } returns MutableStateFlow(false)
        every { SportsRepository.matching } returns MutableStateFlow(false)
        every { SportsRepository.problem } returns MutableStateFlow(null)
        every { SportsRepository.standings } returns MutableStateFlow(mapOf(nfl to table))
        every { SportsRepository.eventById(any()) } answers { games.firstOrNull { it.id == firstArg<String>() } }
        every { SportsRepository.start() } just Runs
        every { SportsRepository.setViewing(any()) } just Runs
        every { SportsRepository.openGame(any()) } just Runs
        every { SportsRepository.closeGame(any()) } just Runs
        every { SportsRepository.mayHaveTable(any()) } returns true
        coEvery { SportsRepository.standings(any(), any()) } returns table
        coEvery { SportsRepository.loadTeamTables() } just Runs
        coEvery { SportsRepository.teams(any()) } returns listOf(hawks, foxes, bears, owls, kings, gulls)
        coEvery { SportsRepository.teamGames(any()) } returns listOf(over, soon, open)
        coEvery { SportsRepository.nowAndNext(any()) } returns emptyMap()
        coEvery { SportsRepository.scoringPlays(any()) } returns emptyList()
        coEvery { SportsRepository.gameExtras(any()) } returns GameExtras(
            form = listOf(FormRow("1", "Hawks", listOf("W", "W", "L", "W", "W")), FormRow("2", "Foxes", listOf("L", "W", "W", "L", "L"))), venue = "Valley Bowl", homeWin = 34.0, awayWin = 66.0,
        )
        LiveTvPreferences.installPersistence({ null }, {})
        LiveTvPreferences.updateSettings { it.copy(use24HourClock = true) }
        SportsPlaces.reset()
    }

    @After fun restore() {
        SportsPlaces.reset()
        LiveTvPreferences.updateSettings { it.copy(use24HourClock = false) }
        SingletonImageLoader.reset()
        unmockkAll()
    }

    private val opened = mutableListOf<String>()
    private val actions = SportsActions(onPlay = { channel, _ -> opened += channel.name }, onPlayCatchup = { _, _ -> }, onOpenGame = { opened += it.id }, onOpenLeague = { opened += it.id })

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme(ticketLook = true) {
            CompositionLocalProvider(LocalTicketLook provides true, LocalScreenActive provides true) { Box(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) { content() } }
        }
    }

    private fun place(place: SportsPlace) {
        SportsPlaces.pick(place, SportsRepository.follows.value)
        show { SportsScreen(onBack = {}, actions = actions) }
        settle()
    }

    @Test fun theHomeOfSports() {
        place(SportsPlace.MINE)
        save("ticket-sports-home")
        compose.onAllNodesWithText("BEARS").onFirst().assertIsDisplayed()
    }

    @Test fun everyGame() {
        place(SportsPlace.GAMES)
        save("ticket-sports-games")
        compose.onAllNodesWithText("BEARS").onFirst().assertIsDisplayed()
    }

    @Test fun findingATeam() {
        place(SportsPlace.SEARCH)
        save("ticket-sports-search")
    }

    @Test fun yourTeams() {
        place(SportsPlace.FOLLOWING)
        save("ticket-sports-teams")
        compose.onAllNodesWithText("Harbor Hawks", ignoreCase = true).onFirst().assertIsDisplayed()
    }

    @Test fun aGameWithChannels() {
        show { SportsGameScreen(soon.id, onBack = {}, actions = actions) }
        settle()
        save("ticket-sports-game")
        compose.onAllNodesWithText("ON YOUR CHANNELS").onFirst().assertExists()
        // What sets the channels apart comes first, not the words that they share.
        compose.onAllNodesWithText("Sky Harbor", substring = true, ignoreCase = true).onFirst().assertExists()
        compose.onAllNodesWithText("66% win", substring = true).onFirst().assertExists()
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput { swipeUp() }
        settle()
        save("ticket-sports-game-more")
    }

    @Test fun aGameWithoutChannels() {
        show { SportsGameScreen(tonight.id, onBack = {}, actions = actions) }
        settle()
        save("ticket-sports-game-none")
        compose.onNodeWithText("FIND ONE").performClick()
        settle()
        compose.onNodeWithText("FIND ONE").assertExists()
    }

    @Test fun aTeam() {
        show { TeamSheet(hawks, actions, onDismiss = {}) }
        settle()
        saveScreen("ticket-sports-team")
        compose.onNodeWithText("NEXT").assertIsDisplayed()
        compose.onNodeWithText("Time not set yet", ignoreCase = true).assertExists()
    }

    @Test fun theTableOfALeague() {
        show { SportsLeagueScreen(nfl, onBack = {}, actions = actions) }
        settle()
        save("ticket-sports-table")
        listOf("AFC EAST", "13-2", "10-4-1").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Out of the playoffs").assertIsDisplayed()
        compose.onNodeWithText("NFC").performClick()
        settle()
        compose.onNodeWithText("11-4").assertIsDisplayed()
        compose.onNodeWithText("GAMES").performClick()
        settle()
        save("ticket-sports-league-games")
        compose.onNodeWithText("TODAY").assertExists()
    }

    @Test fun settingsOfSports() {
        show { SportsSettingsSheet(onDismiss = {}) }
        settle()
        saveScreen("ticket-sports-settings")
        compose.onNodeWithText("Sports settings", ignoreCase = true).assertIsDisplayed()
    }

    @Test fun pickingTeams() {
        show { PickYourTeamsSheet(SportsSettings(), SportsRepository.follows.value, onDismiss = {}) }
        settle()
        saveScreen("ticket-sports-pick")
    }

    @Test fun channelNamesStartWithWhatSetsThemApart() {
        val names = listOf("NFL | Hawks at Foxes | Harbor TV", "NFL | Hawks at Foxes | Nine Sports", "Sky Harbor")
        val shown = tellApart(names)
        assertEquals("Harbor TV" to "NFL · Hawks at Foxes", shown[names[0]])
        assertEquals("Nine Sports" to "NFL · Hawks at Foxes", shown[names[1]])
        assertEquals("Sky Harbor" to null, shown[names[2]])
    }

    @Test fun winsAndLossesAreOneColumn() {
        assertEquals(listOf("W-L-T", "PCT", "CONF", "STRK"), ticketColumns(table).map { it.label })
        assertEquals("10-4-1", table.recordOf(table.find("4")!!.second))
        assertEquals("13-2", table.recordOf(table.find("1")!!.second))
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
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.takeIf { it.width > 0 } ?: return
        val bitmap = compose.runOnIdle {
            Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888).also { sheet.draw(android.graphics.Canvas(it)) }
        }
        File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
