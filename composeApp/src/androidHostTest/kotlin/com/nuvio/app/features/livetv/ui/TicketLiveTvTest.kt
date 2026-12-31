package com.nuvio.app.features.livetv.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.data.LiveTvRepository
import com.nuvio.app.features.livetv.data.LiveTvStatus
import com.nuvio.app.features.livetv.data.NowNext
import com.nuvio.app.features.livetv.model.ChannelGroup
import com.nuvio.app.features.livetv.model.EpgProgram
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.model.PlaylistSource
import com.nuvio.app.features.livetv.multiview.MultiviewAudioCoordinator
import com.nuvio.app.features.livetv.multiview.MultiviewControlsSheet
import com.nuvio.app.features.livetv.multiview.MultiviewLayout
import com.nuvio.app.features.livetv.multiview.MultiviewPane
import com.nuvio.app.features.livetv.multiview.MultiviewPickerGroup
import com.nuvio.app.features.livetv.multiview.MultiviewSelection
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.SportsEvent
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

/** Live TV, its guide and Multiview in the ticket look, with made-up channels and pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TicketLiveTvTest {
    @get:Rule val compose = createComposeRule()

    @Before fun prepare() {
        val pictures = Interceptor { chain ->
            val name = chain.request.data.toString()
            val wide = true
            SuccessResult(picture(name.substringAfter(' ').hashCode(), if (wide) 640 else 200, if (wide) 360 else 300).asImage(), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(pictures) }.build())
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
        SingletonImageLoader.reset()
        unmockkAll()
    }

    @Composable private fun Look(content: @Composable () -> Unit) = NuvioTheme(ticketLook = true) { CompositionLocalProvider(LocalTicketLook provides true, content = content) }

    private val hour = 3_600_000L
    /** 21:08 on an ordinary day. */
    private val now = 1_790_000_000_000L / (24 * hour) * (24 * hour) + 21 * hour + 8 * 60_000L

    private fun channel(number: Int, name: String, group: String = "Local", source: String = "one") =
        LiveChannel("$source:$number", source, "Channels One", name, null, null, "logo $name", "$source:$group", group, number, "http://example.invalid/$number")

    private fun show(title: String, start: Int, stop: Int) = EpgProgram(now + start * 60_000L, now + stop * 60_000L, title)

    private val local = listOf(channel(4, "Harbor 4"), channel(5, "City 5"), channel(7, "Valley 7"), channel(11, "\uD83D\uDCFA Lake 11"))
    private val sports = listOf(channel(101, "Stadium One", "Sports"), channel(102, "Racing Channel With A Long Name", "Sports", "two"))
    private val all = local + sports
    private val shows = mapOf(
        local[0].key to listOf(show("Wheel of Numbers", -8, 22), show("Local News", 22, 82)),
        local[1].key to listOf(show("Evening News With A Rather Long Name", -98, 52), show("Late Show", 52, 112)),
        local[2].key to listOf(show("Northern State vs Western State", -38, 142)),
        sports[0].key to listOf(show("Harbor at Valley", -128, 22), show("Postgame", 22, 52)),
    )
    private fun nowNext(channel: LiveChannel) = shows[channel.key]?.let { list -> NowNext(list.first { it.isLive(now) }, list.firstOrNull { it.startMs > now }) }

    private fun side(name: String, score: String, home: Boolean) =
        Side(TeamInfo("nfl", name, name, name, name.take(3).uppercase(), null, null, null, null), score, null, winner = false, home = home)
    private val game = SportsEvent("g", "nfl", now, true, GameState.LIVE, "Harbor at Valley", null, "4th 6:12", side("Harbor", "21", false), side("Valley", "17", true))

    @Test fun groupsAndChannels() {
        var opened = 0
        val renamed = mutableListOf<String>()
        val picked = mutableListOf<String?>()
        compose.setContent {
            Look {
                Column(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NuvioScreenHeader("Live TV")
                    LiveActionsTicket(
                        listOf(Icons.Filled.Search to "Search", Icons.Filled.CalendarViewDay to "Guide", Icons.Filled.Dashboard to "Multiview", Icons.Filled.Settings to "Settings")
                            .map { (icon, name) -> LiveAction(icon, name, name, alert = false) { opened++ } },
                    )
                    PlaylistDropdown(
                        listOf("one", "two", "three").map { PlaylistChoice(it, "Channels $it", "6 groups") }, null, "58 groups", { picked += it },
                        hidden = listOf(HiddenPlaylist("four", "Kids", profileHidden = true)), onOpenHidden = {}, onRename = { choice, _ -> renamed += choice.id; true },
                    )
                    GroupTicket(ChannelGroup("recent", "Recently watched", 9, special = true), all, false, null, null, null) { opened++ }
                    GroupTicket(ChannelGroup("local", "Local", 4), local, true, "Channels One", {}, {}) {}
                    ChannelTicket(local[0], nowNext(local[0]), now, true, null, {}, {}, Modifier.padding(start = 12.dp))
                    ChannelTicket(sports[0], nowNext(sports[0]), now, false, game, {}, {}, Modifier.padding(start = 12.dp))
                    ChannelTicket(local[2], nowNext(local[2]), now, false, null, {}, {}, Modifier.padding(start = 12.dp))
                    ChannelTicket(sports[1], null, now, false, null, {}, {}, Modifier.padding(start = 12.dp))
                    GroupTicket(ChannelGroup("kids", "Kids", 12, locked = true), emptyList(), false, "Channels One", null, null) {}
                }
            }
        }
        settle()
        save("live-main")
        listOf("MULTIVIEW", "ALL PLAYLISTS", "58", "RECENTLY WATCHED", "21–17", "22M", "2H 22M", "102").forEach { compose.onAllNodesWithText(it, ignoreCase = true).onFirst().assertIsDisplayed() }
        compose.onNodeWithText("Guide", ignoreCase = true).performClick()
        compose.onNodeWithText("Recently watched", ignoreCase = true).performClick()
        assertEquals(2, opened)

        compose.onNodeWithText("All playlists", ignoreCase = true).performClick()
        settle()
        saveScreen("live-playlists")
        compose.onAllNodesWithText("Kids").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Channels two").performClick()
        settle()
        assertEquals(listOf<String?>("two"), picked)
        compose.onNodeWithText("Channels two").assertDoesNotExist()
    }

    private fun guide(content: () -> Unit) {
        mockkObject(LiveTvClock, LiveTvViewState, LiveTvRepository, LiveTvPreferences)
        every { LiveTvClock.nowMs() } returns now
        val groups = listOf(LiveGroupSection(ChannelGroup("local", "Local", 4, sourceId = "one"), local), LiveGroupSection(ChannelGroup("sports", "Sports", 2, sourceId = "two"), sports))
        every { LiveTvViewState.list } returns MutableStateFlow(LiveTvListState(groups, all, setOf(local[1].key), hasSources = true))
        every { LiveTvRepository.ensureLoaded(any()) } just Runs
        every { LiveTvRepository.channels } returns MutableStateFlow(all)
        every { LiveTvRepository.displayChannels } returns MutableStateFlow(all)
        every { LiveTvRepository.status } returns MutableStateFlow(LiveTvStatus(loadedOnce = true))
        coEvery { LiveTvRepository.programsIn(any(), any(), any()) } answers { firstArg<Collection<String>>().associateWith { shows[it].orEmpty() } }
        coEvery { LiveTvRepository.guideCoverageListings(any(), any(), any()) } answers { firstArg<Collection<String>>().associateWith { shows[it].orEmpty() } }
        coEvery { LiveTvRepository.displayedNowNext(any(), any()) } answers {
            firstArg<Collection<String>>().mapNotNull { key -> nowNext(all.first { it.key == key })?.let { key to it } }.toMap()
        }
        every { LiveTvPreferences.playlists } returns MutableStateFlow(listOf(PlaylistSource("one", "Channels One", ""), PlaylistSource("two", "Channels Two", "")))
        LiveTvPreferences.installPersistence({ null }, {})
        LiveTvPreferences.updateSettings { it.copy(use24HourClock = true) }
        try {
            content()
        } finally {
            // First, so the app's own channel list, which follows the settings, isn't rebuilt through a stand-in that is just going away.
            unmockkAll()
            LiveTvPreferences.updateSettings { it.copy(use24HourClock = false, guideFilterListings = "ALL", guideFilterLanguage = "", guideFilterIncludeUnknown = true) }
        }
    }

    @Test fun theGuideAndItsFilters() = guide {
        val opened = mutableListOf<String>()
        compose.setContent { Look { LiveTvGuideScreen(onBack = {}, onPlayChannel = { channel, _ -> opened += channel.name }) } }
        settle()
        save("live-guide")
        // Started long before what is in view, and still readable.
        compose.onNodeWithText("Northern State vs Western State").assertIsDisplayed()
        compose.onNodeWithText("Lake 11").assertIsDisplayed().performClick()
        assertEquals(1, opened.size)
        compose.onNodeWithText("SPORTS · 2").performClick()
        settle()
        compose.onNodeWithText("Wheel of Numbers").assertDoesNotExist()
        compose.onNodeWithText("Harbor at Valley").assertIsDisplayed()
        compose.onNodeWithText("ALL CHANNELS").performClick()
        settle()

        compose.onNodeWithContentDescription("Channel filters").performClick()
        settle()
        compose.onNodeWithText("Has listings").performClick()
        settle()
        saveScreen("live-filters")
        compose.onNodeWithText("Show 4 channels").performClick()
        settle()
        save("live-guide-filtered")
        compose.onNodeWithText("4 channels").assertIsDisplayed()
        compose.onNodeWithText("Racing", substring = true).assertDoesNotExist()
        // A tap on the filter takes it away.
        compose.onNodeWithText("Has listings").performClick()
        settle()
        compose.onNodeWithText("4 channels").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun multiviewPanes() {
        compose.setContent {
            Look {
                Row(Modifier.fillMaxSize().background(Color.Black).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) { pane ->
                        MultiviewPane(
                            ownerId = pane, pane = pane, channel = listOf(null, local[0], sports[0])[pane], nowTitle = null, focused = pane == 1, overlaysShown = true, playbackActive = false,
                            audio = MultiviewAudioCoordinator(), mayPlayChannel = null, nextStream = { null }, onNextStream = {}, onFocus = {}, onEdit = {}, onExpand = {}, expanded = false,
                            onBackup = { _, _ -> false }, modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
        settle()
        save("live-multiview")
        listOf("ADD CHANNEL", "PANE 1", "HARBOR 4", "STADIUM ONE").forEach { compose.onNodeWithText(it, ignoreCase = true).assertIsDisplayed() }
    }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun multiviewChoices() = guide { choices("live-choices") }

    @Test fun multiviewChoicesUpright() = guide { choices("live-choices-tall") }

    private fun choices(picture: String) {
        var selection by mutableStateOf(MultiviewSelection(layout = MultiviewLayout.DUAL).assign(0, local[0]).assign(1, local[1]))
        val added = mutableListOf<Pair<Int, String>>()
        compose.setContent {
            Look {
                MultiviewControlsSheet(
                    selection, initialPane = 1, channels = all, onLayout = { selection = selection.withLayout(it) }, onAssign = { pane, channel -> added += pane to channel.name }, onClear = {}, onDismiss = {},
                    groups = listOf(MultiviewPickerGroup("local", "Local", local), MultiviewPickerGroup("sports", "Sports", sports)), onSports = {},
                )
            }
        }
        settle()
        saveScreen(picture)
        compose.onNodeWithText("Pane 2 · City 5").assertIsDisplayed()
        compose.onNodeWithText("Quad", ignoreCase = true).performClick()
        compose.onNodeWithText("4").performClick()
        compose.onNodeWithText("Harbor 4").performClick()
        assertEquals(MultiviewLayout.QUAD, selection.layout)
        assertEquals(listOf(3 to "Harbor 4"), added)
    }

    private fun saveScreen(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.takeIf { it.width > 0 } ?: return
        val bitmap = compose.runOnIdle {
            Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888).also { sheet.draw(android.graphics.Canvas(it)) }
        }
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
