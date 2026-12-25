package com.nuvio.app.features.torrentsearch

import android.app.Application
import com.nuvio.app.features.search.EverythingKind
import com.nuvio.app.features.search.TorrentResults
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Against a stand-in for Prowlarr and Jackett that answers the way they do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TorrentSearchClientTest {
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val info = "d6:lengthi5e4:name4:Dune6:pieces3:\u0001\u0002\u0003e"
    private val torrent = "d8:announce13:udp://tracker4:info${info}e".toByteArray()
    private val privateTorrent = "d8:announce13:udp://tracker4:infod4:name1:x6:pieces1:y7:privatei1eee".toByteArray()

    private val server: MockWebServer = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                asked += path
                val allowed = request.getHeader("X-Api-Key") == "key" || "apikey=key" in path
                fun text(body: String) = MockResponse().setBody(body)
                fun bytes(body: ByteArray) = MockResponse().setBody(Buffer().write(body))
                fun redirect(to: String) = MockResponse().setResponseCode(302).setHeader("Location", to)
                return when (path.substringBefore('?')) {
                    "/magnet" -> redirect("magnet:?xt=urn:btih:abc")
                    "/hop" -> redirect("/file")
                    "/file" -> bytes(torrent)
                    "/private" -> bytes(privateTorrent)
                    "/api/v1/indexer" -> if (allowed) {
                        text("""[{"enable":true,"protocol":"torrent"},{"enable":false,"protocol":"torrent"},{"enable":true,"protocol":"usenet"}]""")
                    } else {
                        MockResponse().setResponseCode(401)
                    }
                    "/api/v1/search" -> text(prowlarr())
                    "/api/v2.0/indexers/all/results/torznab/api" -> when {
                        !allowed -> text("""<error code="100" description="Invalid API Key" />""")
                        "t=indexers" in path -> text("""<indexers><indexer id="a"/><indexer id="b"/></indexers>""")
                        else -> text(jackett())
                    }
                    else -> text("<html><body>Login</body></html>")
                }
            }
        }
        start()
    }
    private val base: String = server.url("/").toString().trimEnd('/')

    private fun prowlarr(): String = """[
        {"title":"The Hunger Games epub","indexer":"Site A","protocol":"torrent","size":2048,"seeders":3,"categories":[{"id":7020},{"id":100007}],
         "downloadUrl":"$base/hop","guid":"https://site/1"},
        {"title":"The Hunger Games 1080p","indexer":"Site B","protocol":"torrent","size":4096,"seeders":90,"categories":[{"id":2040}],
         "magnetUrl":"$base/magnet","infoHash":"2C229180E129280A36BA7F3A22E2F5135A02A766"},
        {"title":"Hunger nzb","indexer":"News","protocol":"usenet","size":1,"categories":[{"id":7020}],"downloadUrl":"$base/nzb"},
        {"title":"Hunger adult","indexer":"Site B","protocol":"torrent","size":1,"categories":[{"id":6000}],"downloadUrl":"$base/file"}
    ]"""

    private fun jackett(): String = """<?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:torznab="http://torznab.com/schemas/2015/feed"><channel>
        <item><title>Hunger &amp; Thirst FLAC</title><jackettindexer id="x">Site X</jackettindexer><size>10</size>
        <link>$base/file?apikey=key&amp;file=1</link><category>3040</category><torznab:attr name="seeders" value="7" /></item>
        </channel></rss>"""

    private fun source(type: TorrentSearchType, key: String = "key", address: String = base) =
        checkNotNull(TorrentSearchSource.of("1", type, address, key))

    @AfterTest
    fun stop() = server.shutdown()

    @Test
    fun `Prowlarr gives torrents of every kind but no usenet or adult ones`() = runBlocking {
        val hits = TorrentSearchClient.search(source(TorrentSearchType.Prowlarr), "the hunger")
        assertEquals(listOf("Site A" to EverythingKind.Books, "Site B" to EverythingKind.Video), hits.map { it.site to it.kind })
        assertTrue(asked.single().startsWith("/api/v1/search?query=the%20hunger&type=search"))
        assertEquals("magnet:?xt=urn:btih:abc", TorrentSearchClient.torrentOf(hits[1]).magnet)

        val hash = MessageDigest.getInstance("SHA-1").digest(info.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("magnet:?xt=urn:btih:$hash&dn=Dune&tr=udp%3A%2F%2Ftracker", TorrentSearchClient.torrentOf(hits[0]).magnet)
        assertEquals(listOf(hits[1], hits[0]), TorrentResults(hits = mapOf("1" to hits, "2" to hits)).shown(listOf("1", "2")))
    }

    @Test
    fun `Jackett searches all its sites`() = runBlocking {
        val hit = TorrentSearchClient.search(source(TorrentSearchType.Jackett), "hunger").single()
        assertEquals("Hunger & Thirst FLAC", hit.title)
        assertEquals("Site X", hit.site)
        assertEquals(EverythingKind.Music, hit.kind)
        assertEquals(7, hit.seeders)
        assertEquals(10L, hit.sizeBytes)
        assertTrue(TorrentSearchClient.torrentOf(hit).magnet!!.startsWith("magnet:?xt=urn:btih:"))
    }

    @Test
    fun `a private torrent only has its file`() = runBlocking {
        val hit = TorrentHit("x", "s", null, null, null, listOf("$base/private"), EverythingKind.Other)
        val found = TorrentSearchClient.torrentOf(hit)
        assertNull(found.magnet)
        assertTrue(privateTorrent.contentEquals(found.file))
    }

    @Test
    fun `the test says what is wrong`() = runBlocking {
        assertEquals(1, TorrentSearchClient.test(source(TorrentSearchType.Prowlarr)))
        assertEquals(2, TorrentSearchClient.test(source(TorrentSearchType.Jackett)))
        suspend fun problem(source: TorrentSearchSource) =
            assertFailsWith<TorrentSearchException> { TorrentSearchClient.test(source) }.problem
        assertEquals(TorrentSearchProblem.Key, problem(source(TorrentSearchType.Prowlarr, "no")))
        assertEquals(TorrentSearchProblem.Key, problem(source(TorrentSearchType.Jackett, "no")))
        assertEquals(TorrentSearchProblem.Answer, problem(source(TorrentSearchType.Torznab, address = "$base/site")))
        assertEquals(TorrentSearchProblem.Unreachable, problem(source(TorrentSearchType.Prowlarr, address = "http://127.0.0.1:1")))
    }

    @Test
    fun `an address pasted from the browser still works`() {
        fun url(type: TorrentSearchType, address: String) = TorrentSearchSource.of("1", type, address, "")?.url
        assertEquals("http://127.0.0.1:9696", url(TorrentSearchType.Prowlarr, "127.0.0.1:9696/settings/general"))
        assertEquals("https://home.example/prowlarr", url(TorrentSearchType.Prowlarr, "https://home.example/prowlarr/"))
        assertEquals("http://127.0.0.1:9117", url(TorrentSearchType.Jackett, "http://127.0.0.1:9117/UI/Dashboard#x"))
        val feed = "http://127.0.0.1:9117/api/v2.0/indexers/a/results/torznab/"
        assertEquals("${feed}api", url(TorrentSearchType.Torznab, "$feed?apikey=abc"))
        assertEquals("abc", TorrentSearchSource.of("1", TorrentSearchType.Torznab, "$feed?apikey=abc", "")?.apiKey)
        assertNull(url(TorrentSearchType.Prowlarr, "not an address"))
    }
}
