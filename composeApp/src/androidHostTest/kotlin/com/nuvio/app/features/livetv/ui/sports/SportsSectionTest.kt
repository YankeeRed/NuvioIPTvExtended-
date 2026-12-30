package com.nuvio.app.features.livetv.ui.sports

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.FloatingNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.rememberNuvioNavBarScrollState
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.sports.FollowedTeam
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.SportsSettings
import com.nuvio.app.features.livetv.sports.TeamInfo
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

/** Sports with its own bottom row and settings, on a small phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SportsSectionTest {
    @get:Rule val compose = createComposeRule()
    private val actions = SportsActions(onPlay = { _, _ -> }, onPlayCatchup = { _, _ -> }, onOpenGame = {}, onOpenLeague = {})
    private val hawks = team("1", "Harbor Hawks", "HAR", 0xFF1D4ED8)
    private val follows = SportsFollows(teams = listOf(FollowedTeam("basketball/nba", "1", hawks.name, hawks.abbr, hawks.color, null)), setUp = true)

    private fun team(id: String, name: String, abbr: String, color: Long) =
        TeamInfo("basketball/nba", id, name.substringAfter(' '), name, abbr, name.substringBefore(' '), color, null, null)

    private fun game(id: String, away: TeamInfo, home: TeamInfo, state: GameState, start: Long, score: Pair<String, String>? = null, status: String? = null) =
        SportsEvent(id, "basketball/nba", start, true, state, "${away.name} at ${home.name}", null, status,
            Side(away, score?.first, null, false, false), Side(home, score?.second, null, false, true))

    @Before fun setup() {
        val now = LiveTvClock.nowMs()
        val foxes = team("2", "River Foxes", "RIV", 0xFFB45309); val bears = team("3", "North Bears", "NOR", 0xFF047857); val owls = team("4", "Bay Owls", "BAY", 0xFF7C3AED)
        val games = listOf(
            game("a", hawks, foxes, GameState.LIVE, now - 3_600_000, "58" to "61", "3rd · 4:12"),
            game("b", bears, owls, GameState.PRE, now + 60_000),
        )
        mockkObject(SportsRepository)
        every { SportsRepository.settings } returns MutableStateFlow(SportsSettings())
        every { SportsRepository.follows } returns MutableStateFlow(follows)
        every { SportsRepository.events } returns MutableStateFlow(games)
        every { SportsRepository.listingKnown } returns MutableStateFlow(games)
        every { SportsRepository.matches } returns MutableStateFlow(emptyMap())
        every { SportsRepository.loading } returns MutableStateFlow(false)
        every { SportsRepository.matching } returns MutableStateFlow(false)
        every { SportsRepository.problem } returns MutableStateFlow(null)
        every { SportsRepository.standings } returns MutableStateFlow(emptyMap())
        SportsPlaces.reset()
    }

    @After fun cleanup() { SportsPlaces.reset(); unmockkObject(SportsRepository) }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme { CompositionLocalProvider(LocalScreenActive provides false) { content() } }
    }

    @Test fun theBarOpensThePlacesOfSports() {
        show {
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSportsPlacesInBar provides true, LocalNuvioBottomNavigationOverlayPadding provides 72.dp) {
                    SportsScreen(onBack = {}, actions = actions)
                }
                FloatingNavigationBar(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    items = sportsSectionTabs(follows).map { tab ->
                        FloatingNavigationItem(tab.label, tab.selected, { SportsPlaces.pick(SportsPlace.valueOf(tab.id), follows) }, tab.icon)
                    },
                    scrollState = rememberNuvioNavBarScrollState(),
                )
            }
        }
        compose.runOnIdle { assertEquals(SportsPlace.MINE, SportsPlaces.now(follows)) }
        settle(); picture("sports-mine")
        compose.onNodeWithContentDescription("Games").performTouchInput { click() }
        compose.runOnIdle { assertEquals(SportsPlace.GAMES, SportsPlaces.now(follows)) }
        settle(); picture("sports-games")
        compose.onNodeWithContentDescription("Search").performTouchInput { click() }
        compose.runOnIdle { assertEquals(SportsPlace.SEARCH, SportsPlaces.now(follows)) }
        settle(); picture("sports-search")
    }

    @Test fun aPageOfItsOwnHasARowWithLargeButtons() {
        show { SportsScreen(onBack = {}, actions = actions) }
        SportsPlace.entries.map { if (it == SportsPlace.MINE) "My Sports" else it.name.lowercase().replaceFirstChar(Char::uppercase) }.forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed().assertHeightIsAtLeast(44.dp).assertWidthIsAtLeast(44.dp)
        }
        compose.onNodeWithContentDescription("Following").performTouchInput { click() }
        compose.runOnIdle { assertEquals(SportsPlace.FOLLOWING, SportsPlaces.now(follows)) }
        settle(); picture("sports-following")
    }

    @Test fun everySportsSettingIsOnOnePage() {
        show { LazyColumn(Modifier.fillMaxSize()) { sportsSettingsContent(isTablet = false) } }
        listOf("Only games on my channels", "Region", "Hide scores").forEach { compose.onNodeWithText(it, ignoreCase = true).assertExists() }
        picture("sports-settings")
    }

    /** The page is worked out in the background: give it a moment before the picture. */
    private fun settle() { repeat(5) { Thread.sleep(100); compose.waitForIdle() } }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}
