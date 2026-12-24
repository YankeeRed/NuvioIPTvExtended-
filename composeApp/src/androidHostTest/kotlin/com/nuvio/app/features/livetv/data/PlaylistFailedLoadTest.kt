package com.nuvio.app.features.livetv.data

import android.app.Application
import com.nuvio.app.features.livetv.model.PlaylistSource
import com.nuvio.vpn.android.AndroidVpnSettings
import com.nuvio.vpn.android.VpnPlaybackProtection
import com.nuvio.vpn.core.VpnPreferences
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.net.InetAddress
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.test.*

/** A load that fails must leave the saved playlist, and the groups known by name in it, alone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PlaylistFailedLoadTest {
    private val server = MockWebServer()
    private var categories = MockResponse().setResponseCode(500)
    private val written = mutableListOf<String>()
    private var saved = true

    @Before fun setup() {
        val context = RuntimeEnvironment.getApplication()
        VpnPlaybackProtection.initialize(context)
        VpnPlaybackProtection.setActiveUserProfile(1)
        AndroidVpnSettings(context).save(VpnPreferences.defaults())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    "get_live_categories" in path -> categories
                    "get_live_streams" in path -> MockResponse().setBody("""[{"stream_id":1,"name":"One","category_id":"5"}]""")
                    else -> MockResponse().setBody("""{"user_info":{"auth":1,"status":"Active"}}""")
                }
            }
        }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        mockkObject(LiveTvFiles)
        every { LiveTvFiles.exists(any(), any()) } answers { saved }
        every { LiveTvFiles.writeText(any(), any(), any()) } answers { written += thirdArg<String>(); true }
        // The plain link and M3U links answer with a web page.
        coEvery { LiveTvFiles.download(any(), any(), any(), any(), any(), any()) } answers {
            if (arg<Boolean>(4)) throw NotAPlaylistException("a web page")
            true
        }
    }

    @After fun cleanup() {
        unmockkObject(LiveTvFiles)
        server.shutdown()
    }

    private fun login() = PlaylistSource(
        "p", "Provider", "", providerKind = "xtream",
        xtreamServer = "http://127.0.0.1:${server.port}", xtreamUsername = "user", xtreamPassword = "pass",
    )

    private fun load(function: String, playlist: PlaylistSource): Any? = runBlocking(Dispatchers.IO) {
        val method = LiveTvRepository::class.java
            .getDeclaredMethod(function, PlaylistSource::class.java, String::class.java, kotlin.coroutines.Continuation::class.java)
            .apply { isAccessible = true }
        suspendCoroutineUninterceptedOrReturn<Any?> { continuation ->
            try {
                method.invoke(LiveTvRepository, playlist, "p.m3u", continuation)
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        }
    }

    @Test fun refusedCategoryListIsAFailureNotAnEmptyOne() = runBlocking(Dispatchers.IO) {
        assertFailsWith<XtreamCategoriesError> { XtreamClient().livePlaylistM3u(login()) }
        categories = MockResponse().setBody("<html>Busy</html>")
        assertFailsWith<XtreamCategoriesError> { XtreamClient().livePlaylistM3u(login()) }
        assertEquals(1, XtreamClient().livePlaylistM3u(login(), withCategories = false).channelCount)
    }

    @Test fun savedListSurvivesAFailedCategoryRequest() {
        assertFails { load("downloadXtream", login()) }
        assertTrue(written.isEmpty())
    }

    @Test fun firstLoadWithoutCategoriesStillGetsChannels() {
        saved = false
        assertEquals(true, load("downloadXtream", login()))
        assertTrue("One" in written.single())
    }

    @Test fun webPageIsRefusedWhenThePlaylistHasItsOwnUserAgent() {
        val playlist = PlaylistSource("p", "M3U", "http://127.0.0.1:${server.port}/list", userAgent = "Mine")
        val failure = assertFails { load("downloadM3u", playlist) }
        assertTrue("a web page" in failure.message.orEmpty())
    }
}
