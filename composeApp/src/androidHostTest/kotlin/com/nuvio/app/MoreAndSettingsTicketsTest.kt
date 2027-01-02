package com.nuvio.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.sports.FollowedTeam
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.TeamInfo
import com.nuvio.app.features.settings.LocalTicketSettings
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.previousPage
import com.nuvio.app.features.settings.settingsTicketContent
import com.nuvio.app.features.settings.settingsTicketsContent
import com.nuvio.app.features.settings.ticketPages
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class MoreAndSettingsTicketsTest {
    @get:Rule val compose = createComposeRule()

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    @Test fun moreShowsItsPagesAsTickets() {
        var opened: Any? = null
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MorePageTickets(listOf(MenuPage.Sports, MenuPage.Recordings, MenuPage.Downloads, MenuPage.Curio, MenuPage.NuTube, MenuPage.Music, MenuPage.OnDemand)) { opened = it }
                    MoreAppTicket({ opened = MenuPage.Settings }, { opened = "profile" }, { opened = "edit" })
                }
            }
        }
        save("more-tickets")
        compose.onNodeWithText("Ask for something").performClick()
        assertEquals(MenuPage.Curio, opened)
        compose.onNodeWithText("Everything you can change").performClick()
        assertEquals(MenuPage.Settings, opened)
        compose.onNodeWithText("Edit the bottom bar").performClick()
        assertEquals("edit", opened)
    }

    @Test fun settingsAreSixTicketsThatOpen() {
        var opened: SettingsPage? = null
        var switched = 0
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    settingsTicketsContent({ opened = it }, { switched++ })
                }
            }
        }
        save("settings-tickets")
        mapOf(
            "WATCHING" to SettingsPage.GroupWatching, "SECTIONS" to SettingsPage.GroupSections, "LOOKS" to SettingsPage.GroupLooks,
            "ACCOUNTS" to SettingsPage.GroupAccounts, "PHONE" to SettingsPage.GroupPhone, "ABOUT" to SettingsPage.About,
        ).forEach { (name, page) ->
            compose.onNodeWithText(name).assertIsDisplayed().performClick()
            assertEquals(page, opened)
        }
        compose.onNodeWithText("SWITCH").performClick()
        assertEquals(1, switched)
    }

    @Test fun anOpenedTicketListsItsPages() {
        var opened: SettingsPage? = null
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                CompositionLocalProvider(LocalTicketSettings provides true) {
                    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).padding(16.dp)) {
                        settingsTicketContent(SettingsPage.GroupPhone, false, { opened = it }, null)
                    }
                }
            }
        }
        save("settings-ticket-phone")
        compose.onNodeWithText("Notifications").performClick()
        assertEquals(SettingsPage.Notifications, opened)
    }

    @Test fun everyMainPageIsInOneTicket() {
        com.nuvio.app.tv.link.TvLinkNet.install(org.robolectric.RuntimeEnvironment.getApplication())
        val groups = listOf(SettingsPage.GroupWatching, SettingsPage.GroupSections, SettingsPage.GroupLooks, SettingsPage.GroupAccounts, SettingsPage.GroupPhone)
        val inside = groups.flatMap { it.ticketPages() }.map { it.first }
        assertEquals(inside.size, inside.toSet().size)
        // Music, Free-Tube and sharing are only there once they have been set up, which the app does at its start.
        val expected = SettingsPage.entries.filter { it.previousPage() == SettingsPage.Root } - groups.toSet() - SettingsPage.About - SettingsPage.Music - SettingsPage.NuTube - SettingsPage.Sharing
        assertTrue(inside.containsAll(expected), "Missing: ${expected - inside.toSet()}")
    }

    @Test fun theNextGameOfYourTeam() {
        fun side(id: String, name: String, home: Boolean) = Side(TeamInfo("nfl", id, name, name, name.take(3), null, null, null, null), null, null, false, home)
        fun game(id: String, start: Long, state: GameState, home: String, away: String) =
            SportsEvent(id, "nfl", start, true, state, id, null, null, side(away, away, false), side(home, home, true))
        val mine = SportsFollows(teams = listOf(FollowedTeam("nfl", "Bills", "Bills", "BUF", null, null)))
        val old = game("old", 10, GameState.POST, "Bills", "Jets")
        val later = game("later", 300, GameState.PRE, "Bills", "Dolphins")
        val soon = game("soon", 200, GameState.PRE, "Patriots", "Bills")
        val other = game("other", 150, GameState.PRE, "Bears", "Lions")
        assertEquals("Bills" to soon, nextOwnGame(listOf(old, later, soon, other), mine, 100))
        val live = game("live", 50, GameState.LIVE, "Bills", "Browns")
        assertEquals(live, nextOwnGame(listOf(soon, live), mine, 100)?.second)
        assertNull(nextOwnGame(listOf(old, other), mine, 100))
    }
}
