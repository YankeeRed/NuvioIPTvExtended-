package com.nuvio.app.tv

import android.app.Application
import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.app.AppScreenTab
import com.nuvio.app.RootTabHost
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.NuvioDragHandle
import com.nuvio.app.core.ui.NuvioReorderableItem
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app on a television. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w960dp-h540dp-land-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TvModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun on() { TvMode.on = true }
    @After fun off() { TvMode.on = false; TvMode.typing = false; TvMode.opening = false; TvMode.spot = null; TvMode.focusAt = { _, _ -> false } }

    @Test fun arrowsAndOkOnThePicture() {
        fun on(key: Key, live: Boolean = false, offered: Boolean = false) = tvPlayerAction(key, onVideo = true, live = live, offered = offered)
        assertEquals(TvPlayerAction.SHOW_CONTROLS, on(Key.DirectionCenter))
        assertEquals(TvPlayerAction.CONFIRM, on(Key.DirectionCenter, offered = true))
        assertEquals(TvPlayerAction.BACK_10, on(Key.DirectionLeft))
        assertEquals(TvPlayerAction.CHANNEL_UP, on(Key.DirectionUp, live = true))
        assertNull(on(Key.ChannelUp))
        assertNull(on(Key.A))
        // On a button the arrows move, and only keep the controls from fading.
        assertEquals(TvPlayerAction.STILL_HERE, tvPlayerAction(Key.DirectionLeft, onVideo = false, live = false, offered = true))
        assertEquals(TvPlayerAction.TOGGLE, tvPlayerAction(Key.MediaPlayPause, onVideo = false, live = false, offered = false))
    }

    @Test fun channelsGoRoundTheList() {
        val list = listOf("a", "b", "c")
        assertEquals("c", neighbour(list, { it == "b" }, 1))
        assertEquals("a", neighbour(list, { it == "c" }, 1))
        assertEquals("c", neighbour(list, { it == "a" }, -1))
        assertEquals("a", neighbour(list, { it == "gone" }, 1))
        assertNull(neighbour(emptyList<String>(), { true }, 1))
    }

    @Test fun theFrameIsWhereTheRemoteIs() {
        val second = FocusRequester()
        var opened = ""
        lateinit var input: InputModeManager
        compose.setContent {
            input = LocalInputModeManager.current
            NuvioTheme(ticketLook = true) {
                Row(Modifier.fillMaxSize().background(MaterialTheme.nuvio.colors.background)) {
                    TvRail(
                        listOf("Home" to Icons.Filled.Home, "Live TV" to Icons.Filled.LiveTv).map { (name, icon) ->
                            FloatingNavigationItem(selected = name == "Home", onClick = { opened = name }, icon = icon, label = name)
                        },
                        emptyList(),
                    )
                    Box(Modifier.padding(40.dp).size(100.dp, 60.dp).focusRequester(second).clickable { opened = "box" }) { Text("Box") }
                }
            }
        }
        val root = compose.activity.window.decorView as ViewGroup
        // As with a remote: a finger leaves no button focused.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.runOnIdle { assertTrue(second.requestFocus()) }
        compose.waitForIdle()
        val spot = compose.runOnIdle { FocusRing.focusedSpot(root) }
        val density = root.resources.displayMetrics.density
        assertEquals(((88 + 40) * density).toInt(), spot.left)
        assertEquals((100 * density).toInt(), spot.width())
        save("tv-rail")
        compose.onNodeWithText("Live TV").performClick()
        assertEquals("Live TV", opened)
    }

    @Test fun theCacheIsClearedAtTheNextStart() {
        val app = compose.activity.applicationContext
        val kept = java.io.File(app.filesDir, "kept").apply { writeText("x") }
        val picture = java.io.File(app.cacheDir, "pictures/one").apply { parentFile!!.mkdirs(); writeText("12345") }
        com.nuvio.app.core.storage.AppCacheFiles.install(app)
        assertTrue(picture.exists())
        assertTrue(com.nuvio.app.core.storage.AppCache.size!!() >= 5)
        java.io.File(app.filesDir, "clear-cache").writeText("")
        com.nuvio.app.core.storage.AppCacheFiles.install(app)
        assertFalse(picture.exists())
        assertFalse(java.io.File(app.filesDir, "clear-cache").exists())
        assertTrue(kept.exists())
    }

    @Test fun aCoveredPageIsOutOfReach() {
        val front = FocusRequester()
        val covered = mutableStateOf(false)
        val on = mutableStateOf("")
        lateinit var input: InputModeManager
        compose.setContent {
            input = LocalInputModeManager.current
            Box(Modifier.fillMaxSize()) {
                RootTabHost(AppScreenTab.Home, covered = covered.value) {
                    LazyColumn { items(4) { i -> Box(Modifier.size(300.dp, 60.dp).onFocusChanged { if (it.isFocused) on.value = "old $i" }.clickable { }) } }
                }
                Column(Modifier.padding(top = 90.dp)) {
                    Box(Modifier.size(200.dp, 60.dp).focusRequester(front).onFocusChanged { if (it.isFocused) on.value = "first" }.clickable { })
                    Box(Modifier.padding(top = 120.dp).size(200.dp, 60.dp).onFocusChanged { if (it.isFocused) on.value = "second" }.clickable { })
                }
            }
        }
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard); front.requestFocus() }
        val root = compose.activity.window.decorView as ViewGroup
        compose.runOnIdle { assertTrue(TvFocus.move(root, TvFocus.Way.DOWN)) }
        compose.runOnIdle { assertTrue(on.value.startsWith("old"), on.value) }
        // Left on the page that gets covered: that is noticed.
        compose.runOnIdle { covered.value = true }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(TvFocus.lost(root)) }
        compose.runOnIdle { front.requestFocus() }
        compose.runOnIdle { assertTrue(TvFocus.move(root, TvFocus.Way.DOWN)) }
        compose.runOnIdle { assertEquals("second", on.value); assertFalse(TvFocus.lost(root)) }
    }

    @Test fun holdingBackTurnsThePointerOnAndOkTaps() {
        var taps = 0
        compose.setContent { Box(Modifier.fillMaxSize().clickable { taps++ }) }
        compose.waitForIdle()
        compose.runOnIdle {
            val pointer = TvPointer(compose.activity.window.decorView as ViewGroup)
            fun key(action: Int, code: Int, flags: Int = 0, repeat: Int = 0) = pointer.onKey(KeyEvent(0, 0, action, code, repeat, 0, 0, 0, flags))
            assertFalse(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            assertFalse(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            assertTrue(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, KeyEvent.FLAG_LONG_PRESS, 1))
            // Letting go doesn't also go back.
            assertTrue(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            assertTrue(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            assertTrue(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
            assertFalse(key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            assertFalse(key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }
        compose.waitForIdle()
        assertEquals(1, taps)
    }

    @Test fun theNearestWayOnIsTaken() {
        fun cost(to: Rect, way: TvFocus.Way) = TvFocus.cost(Rect(10f, 5f, 40f, 45f), to, way)
        // From the back arrow of a header to the buttons of the page below it, however far aside.
        val play = cost(Rect(220f, 400f, 740f, 456f), TvFocus.Way.DOWN)!!
        val more = cost(Rect(220f, 466f, 350f, 530f), TvFocus.Way.DOWN)!!
        assertTrue(play < more)
        assertNull(cost(Rect(220f, 400f, 740f, 456f), TvFocus.Way.UP))
        // Beside it isn't below it.
        assertNull(cost(Rect(100f, 8f, 140f, 50f), TvFocus.Way.DOWN))
        assertTrue(cost(Rect(100f, 8f, 140f, 50f), TvFocus.Way.RIGHT)!! < 100f)
    }

    @Test fun fromAFloatingHeaderIntoThePage() {
        val back = FocusRequester()
        lateinit var input: InputModeManager
        var focused = ""
        compose.setContent {
            input = LocalInputModeManager.current
            Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Box(Modifier.padding(top = 200.dp).size(200.dp, 60.dp).onFocusChanged { if (it.isFocused) focused = "play" }.clickable { }) }
                    item { Box(Modifier.size(200.dp, 2_000.dp)) }
                }
                Box(Modifier.size(40.dp).focusRequester(back).onFocusChanged { if (it.isFocused) focused = "back" }.clickable { })
            }
        }
        val root = compose.activity.window.decorView as ViewGroup
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.runOnIdle { back.requestFocus() }
        compose.runOnIdle { assertEquals("back", focused); assertTrue(TvFocus.move(root, TvFocus.Way.DOWN)) }
        compose.runOnIdle { assertEquals("play", focused) }
        // Nothing more to go to, but there is more to read.
        compose.runOnIdle { assertTrue(TvFocus.move(root, TvFocus.Way.DOWN)) }
        compose.runOnIdle { back.requestFocus() }
        compose.runOnIdle { assertTrue(TvFocus.at(root, 20f, 20f)); assertEquals("back", focused) }
    }

    @Test fun theKeyboardWaitsForOk() {
        val field = FocusRequester()
        lateinit var input: InputModeManager
        compose.setContent {
            input = LocalInputModeManager.current
            TvScreen { BasicTextField("", { }, Modifier.size(200.dp, 40.dp).focusRequester(field)) }
        }
        val root = compose.activity.window.decorView as ViewGroup
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.runOnIdle { field.requestFocus() }
        compose.runOnIdle {
            assertTrue(TvFocus.onField(root))
            assertFalse(root.findFocus().onCheckIsTextEditor())
            TvRemote.onKey(compose.activity, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)) { true }
            assertTrue(TvMode.typing)
        }
        compose.waitUntil(5_000) { compose.runOnIdle { root.findFocus().onCheckIsTextEditor() } }
    }

    @Test fun theMenuIsForLeftOnlyUnlessNothingIsPicked() {
        val box = FocusRequester()
        lateinit var input: InputModeManager
        var focused = ""
        compose.setContent {
            input = LocalInputModeManager.current
            NuvioTheme(ticketLook = true) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.onFocusChanged { if (it.hasFocus) focused = "menu" }) {
                        TvRail(listOf("Home", "Library").map { FloatingNavigationItem(selected = it == "Library", onClick = { }, icon = Icons.Filled.Home, label = it) }, emptyList())
                    }
                    Box(Modifier.size(100.dp, 60.dp).focusRequester(box).onFocusChanged { if (it.isFocused) focused = "box" }.clickable { })
                }
            }
        }
        val activity = compose.activity
        fun press(code: Int) = compose.runOnIdle {
            val key = KeyEvent(KeyEvent.ACTION_DOWN, code)
            TvRemote.onKey(activity, key) { activity.window.decorView.dispatchKeyEvent(key) }
            Unit
        }
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle { box.requestFocus() }
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.runOnIdle { assertEquals("box", focused) }
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.runOnIdle { assertEquals("menu", focused) }
    }

    @Test fun backReturnsToWhatWasPressed() {
        val shown = mutableStateOf(true)
        var returned: Pair<Float, Float>? = null
        TvMode.focusAt = { x, y -> returned = x to y; true }
        TvMode.spot = 900f to 300f
        compose.setContent {
            val pages = rememberSaveableStateHolder()
            NuvioTheme(ticketLook = true) {
                if (shown.value) pages.SaveableStateProvider("home") {
                    TvRail(listOf(FloatingNavigationItem(selected = true, onClick = { }, icon = Icons.Filled.Home, label = "Home")), emptyList())
                }
            }
        }
        compose.mainClock.advanceTimeBy(4_000)
        compose.runOnIdle { assertTrue(TvMode.settled) }
        compose.runOnIdle { TvRemote.onKey(compose.activity, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)) { true } }
        // The page that opens takes the remote while this one is still there.
        compose.runOnIdle { TvMode.spot = 72f to 77f }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { shown.value = false }
        compose.runOnIdle { shown.value = true }
        // The page has to be there before the time it waits can pass.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(4_000)
        compose.runOnIdle { assertEquals(900f to 300f, returned) }
    }

    @Test fun aPageOutOfSightIsLeftAlone() {
        val shown = mutableStateOf("first")
        lateinit var input: InputModeManager
        var focused = ""
        compose.setContent {
            input = LocalInputModeManager.current
            RootTabHost(if (shown.value == "first") AppScreenTab.Home else AppScreenTab.Library) { tab ->
                val name = if (tab == AppScreenTab.Home) "first" else "second"
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Box(Modifier.padding(top = if (name == "first") 0.dp else 200.dp).size(200.dp, 60.dp).onFocusChanged { if (it.isFocused) focused = name }.clickable { }) }
                }
            }
        }
        val root = compose.activity.window.decorView as ViewGroup
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.runOnIdle { assertTrue(TvFocus.at(root, 20f, 20f)) }
        compose.runOnIdle { assertEquals("first", focused); shown.value = "second" }
        compose.runOnIdle { focused = ""; assertFalse(TvFocus.at(root, 20f, 20f)) }
        compose.runOnIdle { assertEquals("", focused) }
    }

    @Test fun upAndDownDontJumpOverARow() {
        val back = Rect(16f, 20f, 112f, 116f)
        val show = Rect(32f, 234f, 607f, 354f)
        val tab = Rect(12f, 124f, 199f, 220f)
        assertTrue(TvFocus.between(back, tab, show, TvFocus.Way.DOWN))
        assertTrue(TvFocus.between(show, tab, back, TvFocus.Way.UP))
        // "See all" at the other end isn't in the way from one row to the next.
        assertFalse(TvFocus.between(back, Rect(1_700f, 124f, 1_880f, 220f), show, TvFocus.Way.DOWN))
        assertFalse(TvFocus.between(back, show, tab, TvFocus.Way.DOWN))
    }

    @Test fun downFromASmallButtonStopsAtTheTabs() {
        val back = FocusRequester()
        lateinit var input: InputModeManager
        var focused = ""
        fun Modifier.named(name: String) = onFocusChanged { if (it.isFocused) focused = name }.clickable { }
        compose.setContent {
            input = LocalInputModeManager.current
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.size(48.dp).focusRequester(back).named("back"))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) { repeat(4) { Box(Modifier.size(100.dp, 48.dp).named("tab $it")) } }
                Box(Modifier.size(290.dp, 60.dp).named("show"))
            }
        }
        val activity = compose.activity
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        compose.runOnIdle { back.requestFocus() }
        compose.runOnIdle {
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
            TvRemote.onKey(activity, down) { activity.window.decorView.dispatchKeyEvent(down) }
        }
        compose.runOnIdle { assertEquals("tab 0", focused) }
    }

    @Test fun aPageOnlyScrollsNearItsEdge() {
        assertEquals(0f, NearTheEdge.calculateScrollDistance(500f, 100f, 1_000f))
        assertEquals(-150f, NearTheEdge.calculateScrollDistance(50f, 100f, 1_000f))
        assertEquals(150f, NearTheEdge.calculateScrollDistance(850f, 100f, 1_000f))
        // Too large to keep clear of both edges: in the middle.
        assertEquals(-50f, NearTheEdge.calculateScrollDistance(0f, 900f, 1_000f))
        assertEquals(0f, NearTheEdge.calculateScrollDistance(-100f, 1_500f, 1_000f))
    }

    @Test fun whatPlaysSmallIsClosedFromTheMenu() {
        val playing = mutableStateOf(true)
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                TvRail(
                    listOf(FloatingNavigationItem(selected = true, onClick = {}, icon = Icons.Filled.Home, label = "Home")), emptyList(),
                    playing = if (playing.value) listOf(FloatingNavigationItem(selected = false, onClick = { playing.value = false }, icon = Icons.Filled.LiveTv, label = "Stop music")) else emptyList(),
                )
            }
        }
        compose.onNodeWithText("Stop music").assertIsDisplayed().performClick()
        compose.onNodeWithText("Stop music").assertDoesNotExist()
        compose.onNodeWithText("Home").assertIsDisplayed()
    }

    private fun remote(code: Int) {
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val key = KeyEvent(action, code)
            compose.runOnIdle { TvRemote.onKey(compose.activity, key) { compose.activity.window.decorView.dispatchKeyEvent(key) } }
        }
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        compose.waitForIdle()
    }

    private fun withRemote() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.runOnIdle { keyboard.requestInputMode(InputMode.Keyboard) }
    }

    private lateinit var keyboard: InputModeManager

    @Test fun aRowIsCarriedWithTheArrows() {
        val rows = androidx.compose.runtime.mutableStateListOf("one", "two", "three", "four")
        compose.setContent {
            keyboard = LocalInputModeManager.current
            NuvioTheme(ticketLook = true) {
                com.nuvio.app.core.ui.NuvioReorderableLazyColumn(
                    state = androidx.compose.foundation.lazy.rememberLazyListState(), itemSpacing = 0.dp, modifier = Modifier.fillMaxSize(),
                    onReorder = { from, to -> rows.add(rows.indexOf(to), rows.removeAt(rows.indexOf(from))); true },
                ) {
                    items(rows.size, key = { rows[it] }) { at ->
                        val row = rows[at]
                        NuvioReorderableItem(key = row, compactOnDrag = false) { handle, _ ->
                            Row(Modifier.fillMaxWidth()) { Text(row); with(handle!!) { NuvioDragHandle(row, androidx.compose.ui.graphics.Color.White) } }
                        }
                    }
                }
            }
        }
        withRemote()
        compose.onNodeWithContentDescription("one").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        remote(KeyEvent.KEYCODE_DPAD_CENTER)
        remote(KeyEvent.KEYCODE_DPAD_DOWN)
        remote(KeyEvent.KEYCODE_DPAD_DOWN)
        remote(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf("two", "three", "one", "four"), rows.toList())
        // Put down: the arrows are for walking again.
        remote(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(listOf("two", "three", "one", "four"), rows.toList())
    }

    @Test fun starsAndPicturesKnowTheArrows() {
        val stars = androidx.compose.runtime.mutableIntStateOf(6)
        val skipped = mutableListOf<Boolean>()
        var shown = 0
        val picture = mutableStateOf(false)
        compose.setContent {
            keyboard = LocalInputModeManager.current
            NuvioTheme(ticketLook = true) {
                if (picture.value) TvPicture(takes = true, onSkip = { skipped += it }) { shown++ }
                else com.nuvio.app.features.details.components.RatingStars(stars.intValue, { stars.intValue = it })
            }
        }
        withRemote()
        compose.onNode(androidx.compose.ui.test.isFocusable()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
        remote(KeyEvent.KEYCODE_DPAD_RIGHT); remote(KeyEvent.KEYCODE_DPAD_RIGHT); remote(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(7, stars.intValue)
        compose.runOnIdle { picture.value = true }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        remote(KeyEvent.KEYCODE_DPAD_RIGHT); remote(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(listOf(true, false), skipped)
        remote(KeyEvent.KEYCODE_DPAD_CENTER); remote(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(2, shown)
    }

    /** What a phone's camera would read in [picture]. */
    private fun scanned(picture: Bitmap): String {
        val pixels = IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }
        val light = com.google.zxing.RGBLuminanceSource(picture.width, picture.height, pixels)
        return com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(light)),
            mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text
    }

    @Test fun aSignInIsScannedFromTheTv() {
        TvQr.maker = ::qrSquares
        var opened = ""
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                com.nuvio.app.features.settings.TraktDeviceCodeDialog(
                    com.nuvio.app.features.trakt.TraktAuthUiState(deviceUserCode = "5055CC52", deviceVerificationUrl = "https://trakt.tv/activate", isPolling = true, statusMessage = "Waiting for approval"),
                    onCancel = { opened = "cancel" }, onDismiss = {},
                )
            }
        }
        val dialog = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: System.getProperty("java.io.tmpdir")!!, "tv-qr-trakt.jpg").apply { parentFile!!.mkdirs() }
            .outputStream().use { dialog.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        assertEquals("https://trakt.tv/activate/5055CC52", scanned(compose.onNodeWithContentDescription("Scan with your phone").captureToImage().asAndroidBitmap()))
        compose.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        assertEquals("cancel", opened)
    }

    @Test fun aWebPageOpensOnThePhone() {
        TvQr.maker = ::qrSquares
        val page = "https://aistudio.google.com/apikey"
        fun web(link: String) = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
        try {
            assertFalse(TvPages.show(web("nuvio://here")) { })
            assertFalse(TvPages.show(web(page).setType("video/mp4").setDataAndType(android.net.Uri.parse(page), "video/mp4")) { })
            var video = false
            assertTrue(TvPages.show(web("https://www.youtube.com/watch?v=abc")) { video = true })
            assertTrue(video)
            assertNull(TvQr.page)
            assertTrue(TvPages.show(web(page)) { error("no browser") })
            compose.setContent { NuvioTheme(ticketLook = true) { TvQrHost() } }
            assertEquals(page, scanned(compose.onNodeWithContentDescription("Scan with your phone").captureToImage().asAndroidBitmap()))
            // Simkl answers the app that asked, so its page would be no use on the phone.
            compose.runOnIdle { TvQr.page = "https://simkl.com/oauth2/authorize?client_id=1" }
            compose.onNodeWithText("Sign in on your phone first").assertIsDisplayed()
            compose.onNodeWithText("Close").performClick()
            compose.runOnIdle { assertNull(TvQr.page) }
            TvMode.on = false
            assertFalse(TvPages.show(web(page)) { })
        } finally { TvQr.page = null }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
}
