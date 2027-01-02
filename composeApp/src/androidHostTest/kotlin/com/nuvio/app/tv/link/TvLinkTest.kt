package com.nuvio.app.tv.link

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.mutableStateOf
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.livetv.model.LiveChannel
import com.nuvio.app.features.player.PlayerLaunch
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A phone and a TV that talk to each other. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TvLinkTest {
    @get:Rule val compose = createComposeRule()

    @Before fun install() = TvLinkNet.install(RuntimeEnvironment.getApplication())

    private class Wire(private val out: Channel<String>, private val into: Channel<String>, val seen: MutableList<String> = mutableListOf()) : TvLinkSocket {
        override suspend fun send(line: String) { seen += line; out.send(line) }
        override suspend fun receive(): String? = into.receiveCatching().getOrNull()
        override fun close() { out.close(); into.close() }
    }

    private fun wires(): Pair<Wire, Wire> {
        val a = Channel<String>(64)
        val b = Channel<String>(64)
        return Wire(a, b) to Wire(b, a)
    }

    private val status = TvLinkMessage.Status("Living room", signedIn = true, canPlay = true)

    /** Null on the TV's side when it turned the phone away. */
    private suspend fun meet(phone: Wire, tv: Wire, typed: String?, shown: String?, phoneKnows: String? = null, tvKnows: String? = null, onWrong: () -> Unit = {}) = coroutineScope {
        val guest = async(Dispatchers.Default) {
            TvLinkSession.fromTv(tv, "tv-tv-tv-tv", code = { shown }, known = { tvKnows }, onWrong = onWrong).also { if (it == null) tv.close() else it.session.send(status) }
        }
        val host = async(Dispatchers.Default) { runCatching { TvLinkSession.fromPhone(phone, "phone-phone", "My phone", typed, phoneKnows) } }
        host.await() to guest.await()
    }

    @Test fun theCodePairsThemAndNextTimeTheyKnowEachOther() = runBlocking {
        withTimeout(60_000) {
            val (phone, tv) = wires()
            val (made, guest) = meet(phone, tv, typed = " abcd-efgh ", shown = "ABCDEFGH")
            val (session, told) = made.getOrThrow()
            assertEquals(status, told)
            assertNotNull(guest)
            assertTrue(guest.paired)
            assertEquals("My phone", guest.name)
            assertEquals(session.bond.key, guest.session.bond.key)
            assertEquals("phone-phone", guest.session.bond.otherId)
            session.send(TvLinkMessage.Key(TvKey.OK))
            session.send(TvLinkMessage.Text("secret words"))
            assertEquals(TvLinkMessage.Key(TvKey.OK), guest.session.receive())
            assertEquals(TvLinkMessage.Text("secret words"), guest.session.receive())
            assertTrue((phone.seen + tv.seen).none { "secret" in it || "Living" in it || "ABCDEFGH" in it })

            val (again, tvAgain) = wires()
            val (second, guestAgain) = meet(again, tvAgain, typed = null, shown = null, phoneKnows = session.bond.key, tvKnows = guest.session.bond.key)
            assertEquals(status, second.getOrThrow().second)
            assertEquals(false, guestAgain?.paired)
        }
    }

    @Test fun aWrongCodeGetsNowhere() = runBlocking {
        withTimeout(60_000) {
            var wrong = 0
            val (phone, tv) = wires()
            val (made, guest) = meet(phone, tv, typed = "ABCDEFGJ", shown = "ABCDEFGH", onWrong = { wrong++ })
            assertNull(guest)
            assertEquals(1, wrong)
            assertEquals(TvLinkRefusal.WRONG_CODE, assertFailsWith<TvLinkException> { made.getOrThrow() }.reason)

            // No code on the screen: nobody can pair.
            val (phone2, tv2) = wires()
            assertEquals(TvLinkRefusal.WRONG_CODE, assertFailsWith<TvLinkException> { meet(phone2, tv2, typed = "ABCDEFGH", shown = null).first.getOrThrow() }.reason)
            // Forgotten on the TV.
            val (phone3, tv3) = wires()
            assertEquals(TvLinkRefusal.FORGOTTEN, assertFailsWith<TvLinkException> { meet(phone3, tv3, typed = null, shown = null, phoneKnows = "AAAA").first.getOrThrow() }.reason)
        }
    }

    @Test fun aLineThatComesTwiceEndsIt() = runBlocking {
        withTimeout(60_000) {
            val (phone, tv) = wires()
            val (made, guest) = meet(phone, tv, typed = "ABCDEFGH", shown = "ABCDEFGH")
            made.getOrThrow().first.send(TvLinkMessage.Key(TvKey.OK))
            assertEquals(TvLinkMessage.Key(TvKey.OK), guest!!.session.receive())
            phone.send(phone.seen.last())
            assertNull(guest.session.receive())
        }
    }

    /** The TV asks the main thread what is playing, so that thread has to stay free for it. */
    private fun besideTheMainThread(run: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        val all = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { withTimeout(60_000) { run() } }
        val until = System.nanoTime() + 90_000_000_000
        while (!all.isCompleted && System.nanoTime() < until) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(5)
        }
        assertTrue(all.isCompleted, "Never ended")
        runBlocking { all.await() }
    }

    @Test fun overTheNetworkAVideoReachesTheTv() = besideTheMainThread {
        run {
            val serving = launch(Dispatchers.Default) { TvLinkNet.serve("tv-tv-tv-tv", "Living room", TvLinkHost::onPhone) }
            TvLinkHost.showCode()
            val code = assertNotNull(TvLinkHost.state.value.code)
            val answering = launch(Dispatchers.Default) { TvLinkHost.wishes.collect { it.answer.complete(it.video?.url == "https://example.com/a.mkv") } }
            suspend fun reach(): TvLinkSocket {
                repeat(40) { runCatching { return TvLinkNet.connect("127.0.0.1", TV_LINK_PORT) }; delay(100) }
                error("Nobody there")
            }
            val (session, _) = TvLinkSession.fromPhone(reach(), "phone-phone", "My phone", code, null)
            assertEquals("My phone", TvLinkHost.state.value.friends.single().name)
            assertNull(TvLinkHost.state.value.code)
            session.send(TvLinkMessage.Play(7, launch(url = "https://example.com/a.mkv").forTv(live = false, tracks = null)))
            var answer: TvLinkMessage?
            do { answer = session.receive() } while (answer is TvLinkMessage.Status)
            assertEquals(TvLinkMessage.Started(7, true), answer)
            session.close()
            answering.cancelAndJoin()
            serving.cancelAndJoin()
            TvLinkHost.stop()
            TvLinkHost.state.value.friends.forEach { TvLinkHost.forget(it.id) }
        }
    }

    private fun launch(url: String, torrent: String? = null) = PlayerLaunch(
        profileId = 3, title = "Harbour Lights", sourceUrl = url, sourceHeaders = mapOf("Referer" to "https://example.com/"), seasonNumber = 1, episodeNumber = 4,
        streamTitle = "1080p", providerName = "Add-on", contentType = "series", videoId = "tt1:1:4", parentMetaId = "tt1", parentMetaType = "series",
        torrentInfoHash = torrent, torrentFileIdx = torrent?.let { 2 }, initialPositionMs = 61_000, contentLanguage = "en",
    )

    @Test fun theTvPlaysTheSameFromTheSamePlace() {
        val sent = launch("https://example.com/a.mkv").forTv(live = false, tracks = TvTracks(audioLanguage = "ja", subtitles = "INTERNAL", subtitleLanguage = "en"))
        val back = tvLinkJson.decodeFromString(TvLinkMessage.serializer(), tvLinkJson.encodeToString(TvLinkMessage.serializer(), TvLinkMessage.Play(1, sent)))
        val there = (back as TvLinkMessage.Play).video.launch(profileId = 9)
        assertEquals(launch("https://example.com/a.mkv").copy(profileId = 9), there)
        assertEquals("ja", back.video.tracks?.preference()?.audioLanguage)
        val torrent = launch("http://127.0.0.1:9000/x", torrent = "abc").forTv(live = false, tracks = null)
        assertEquals("", torrent.url)
        assertEquals("abc" to 2, torrent.torrentHash to torrent.torrentFile)
        assertEquals(61_000, torrent.asTitle().resumeMs)
    }

    @Test fun whatIsOnlyOnThePhoneStaysThere() {
        assertNull(launch("https://example.com/a.mkv").cantGoToTv(false))
        assertNull(launch("http://192.168.1.5:3000/a.mkv").cantGoToTv(false))
        assertNull(launch("http://127.0.0.1:9000/x", torrent = "abc").cantGoToTv(false))
        listOf("file:///data/a.mkv", "content://x/1", "/storage/a.mkv", "http://127.0.0.1:9000/x", "http://localhost/x").forEach {
            assertEquals(TvCant.ON_PHONE, launch(it).cantGoToTv(false), it)
        }
    }

    @Test fun theTvUsesItsOwnChannel() {
        fun channel(key: String, name: String) = LiveChannel(key, "s", "List", name, null, null, null, "g", "News", 1, "http://example.com/$key")
        val own = listOf(channel("a", "One"), channel("b", "Two"))
        assertEquals("b", channelFor(channel("b", "Renamed").forTv(), own)?.key)
        assertEquals("a", channelFor(channel("other", "ONE").forTv(), own)?.key)
        assertNull(channelFor(channel("other", "Three").forTv(), own))
    }

    @Test fun codesAreEasyToRead() {
        repeat(50) { assertTrue(TvLinkCode.make(kotlin.random.Random(it)).let { c -> c.length == 8 && c.none { x -> x in "0O1I" } && TvLinkCode.clean(TvLinkCode.shown(c)) == c }) }
        assertEquals("1:02:03", clock(3_723_000))
        assertEquals("2:03", clock(123_999))
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private class Record : TvLinkPhoneActions {
        val done = mutableListOf<String>()
        override fun hide() { done += "hide" }
        override fun connect(friend: TvLinkFriend) { done += "connect ${friend.name}" }
        override fun pair(place: TvLinkPlace, code: String) { done += "pair ${place.host}:${place.port} $code" }
        override fun forget(friend: TvLinkFriend) { done += "forget" }
        override fun disconnect() { done += "disconnect" }
        override fun press(key: TvKey) { done += key.name }
        override fun seek(positionMs: Long) { done += "seek" }
        override fun type(text: String, done: Boolean) { this.done += "type $text $done" }
        override fun signTvIn() { done += "sign in" }
        override fun copySetup() { done += "copy" }
    }

    @Test fun fromTheListToTheRemote() {
        val actions = Record()
        val state = mutableStateOf(
            TvLinkPhoneState(open = true, sending = "Harbour Lights", nearby = listOf(TvLinkPlace("tv", "Living room", "192.168.1.20", 47215)), friends = listOf(TvLinkFriend("old", "Bedroom", "k"))),
        )
        compose.setContent { NuvioTheme(ticketLook = true) { TvLinkPhonePage(state.value, actions) } }
        save("tvlink-list")
        compose.onNodeWithText("Bedroom").performClick()
        compose.onNodeWithText("Living room").performClick()
        compose.onNodeWithText("Code").performTextInput("abcd efgh")
        save("tvlink-code")
        compose.onNodeWithText("Pair").performClick()
        assertEquals(listOf("connect Bedroom", "pair 192.168.1.20:47215 ABCDEFGH"), actions.done)
        actions.done.clear()

        state.value = TvLinkPhoneState(
            open = true, tv = TvLinkFriend("tv", "Living room", "k"),
            status = TvLinkMessage.Status("Living room", signedIn = true, canPlay = true, playing = Playing("Harbour Lights", "S1E4 · Low Tide", on = true, positionMs = 754_000, durationMs = 2_700_000)),
        )
        save("tvlink-remote")
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Up").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithContentDescription("Louder").performClick()
        assertEquals(listOf("PLAY_PAUSE", "UP", "OK", "LOUDER"), actions.done)
        actions.done.clear()

        state.value = state.value.copy(status = TvLinkMessage.Status("Living room", signedIn = false, field = Field("bil")))
        save("tvlink-signin")
        compose.onNodeWithText("bil").performTextInput("X")
        compose.onNodeWithText("Pass on the server").performClick()
        assertEquals("sign in", actions.done.last())
        assertTrue(actions.done.first().startsWith("type ") && "X" in actions.done.first())
    }

    @Test
    @Config(qualifiers = "en-rUS-w960dp-h540dp-land-television-xhdpi")
    fun theTvShowsItsCode() {
        var closed = 0
        compose.setContent { NuvioTheme(ticketLook = true) { TvLinkCodePage("ABCDEFGH", null, "192.168.1.20") { closed++ } } }
        save("tvlink-tv-code")
        compose.onNodeWithText("ABCD EFGH").assertExists()
        compose.onNodeWithText("Close").performClick()
        assertEquals(1, closed)
    }
}
