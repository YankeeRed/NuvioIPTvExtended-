/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.SharedPreferences
import android.content.Context
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.nuvio.mobilemedia.music.SpotifyAnswers.text
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** What a Spotify link points at. */
internal data class SpotifyLink(val kind: String, val id: String)

internal object SpotifyLinks {
    private val WEB = Regex("""open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?(?:embed/)?(?:user/[^/\s]+/)?(playlist|album|show)/([A-Za-z0-9]{22})""")
    private val APP = Regex("""spotify:(?:user:[^:\s]+:)?(playlist|album|show):([A-Za-z0-9]{22})""")
    private val SHORT = Regex("""https://(?:spotify\.link|spotify\.app\.link)/[A-Za-z0-9_-]+""")

    fun read(text: String): List<SpotifyLink> = (WEB.findAll(text) + APP.findAll(text)).sortedBy { it.range.first }
        .map { SpotifyLink(it.groupValues[1], it.groupValues[2]) }.distinct().toList()

    /** Links from the phone app's Share button that only lead to the real one. */
    fun short(text: String): List<String> = SHORT.findAll(text).map { it.value }.distinct().toList()
}

/** Reads the answers of Spotify's own web player. */
internal object SpotifyWebAnswers {
    private val PAGE = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val HASH = Regex(""""(fetchPlaylist|getAlbum|libraryV3|fetchLibraryTracks)","query","([0-9a-f]{64})"""")

    private fun page(html: String): JsonObject? = PAGE.find(html)?.let { SpotifyAnswers.root(it.groupValues[1]) }.at("props", "pageProps", "state") as? JsonObject

    /** The key in a public page, and whether it is a visitor's. */
    fun key(html: String): Pair<String, Boolean>? {
        val session = page(html).at("settings", "session") as? JsonObject ?: return null
        return session.text("accessToken").takeIf { it.isNotBlank() }?.let { it to (session.text("isAnonymous") != "false") }
    }

    /** The podcast's name on its public page, which shows its newest episode. */
    fun showName(html: String): String? = (page(html).at("data", "entity") as? JsonObject)
        ?.let { if (it.text("type") == "episode") it.text("subtitle") else it.text("name") }?.takeIf { it.isNotBlank() }

    fun hashes(script: String): Map<String, String> = HASH.findAll(script).associate { it.groupValues[1] to it.groupValues[2] }

    fun track(row: JsonObject): ImportTrack? {
        val track = (row.at("itemV2", "data") ?: row.at("track", "data") ?: row["track"]) as? JsonObject ?: return null
        if (track.text("__typename") !in setOf("", "Track", "LocalTrack")) return null
        val artists = names(track["artists"]).ifEmpty { listOf(track.text("artistName")).filter { it.isNotBlank() } }
        val title = track.text("name")
        if (title.isBlank() || artists.isEmpty()) return null
        val length = (track.at("trackDuration", "totalMilliseconds") ?: track.at("duration", "totalMilliseconds")) as? JsonPrimitive
        return ImportTrack(title, artists.joinToString(", "), (track["albumOfTrack"] as? JsonObject)?.text("name").orEmpty(), length?.longOrNull?.let { (it / 1000).toInt() })
    }

    /** Playlists and podcasts of a library page; Liked songs is offered by the app itself. */
    fun library(page: JsonObject): List<SpotifyList> = page.rows().mapNotNull { row ->
        val item = row.at("item", "data") as? JsonObject ?: return@mapNotNull null
        val id = item.text("uri").substringAfterLast(':')
        val name = item.text("name")
        if (id.isBlank() || name.isBlank()) return@mapNotNull null
        when (item.text("__typename")) {
            "Playlist" -> SpotifyList(id, name, null, cover((item.at("images", "items") as? JsonArray)?.firstOrNull().at("sources")))
            "Podcast" -> SpotifyList(id, name, null, cover(item.at("coverArt", "sources")), show = true, by = (item["publisher"] as? JsonObject)?.text("name").orEmpty())
            else -> null
        }
    }

    fun names(artists: JsonElement?): List<String> = (artists as? JsonObject)?.rows().orEmpty().mapNotNull { (it["profile"] as? JsonObject)?.text("name")?.takeIf(String::isNotBlank) }

    fun JsonElement?.at(vararg path: String): JsonElement? = path.fold(this) { now, name -> (now as? JsonObject)?.get(name) }

    fun JsonObject.rows(): List<JsonObject> = (this["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    fun total(page: JsonObject): Int = (page["totalCount"] as? JsonPrimitive)?.intOrNull ?: 0

    private fun cover(sources: JsonElement?): String? {
        val all = (sources as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        return (all.firstOrNull { ((it["width"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0) >= 200 } ?: all.firstOrNull())?.text("url")?.takeIf { it.isNotBlank() }
    }
}

/** The podcast in [found] that is [show], or null when none carries its name. */
internal fun podcastFor(show: SpotifyList, found: List<BrowseItem>): BrowseItem? {
    fun plain(text: String) = text.lowercase().filter { it.isLetterOrDigit() }
    val name = plain(show.name)
    val maker = plain(show.by)
    val same = found.filter { plain(it.title) == name }
    return same.firstOrNull { maker.isNotEmpty() && plain(it.subtitle).contains(maker) } ?: same.firstOrNull()
        ?: found.firstOrNull { val other = plain(it.title); maker.isNotEmpty() && plain(it.subtitle).contains(maker) && name.isNotEmpty() && (other.startsWith(name) || name.startsWith(other)) && other.isNotEmpty() }
}

/** The key a sign-in gave, as Spotify's web player sends it. It is only held while the app runs and lasts about an hour. */
internal class SpotifyKey(val access: String, val client: String? = null, val version: String? = null)

/**
 * Reads Spotify the way its web player does: public links as a visitor, and the person's own library after they signed
 * in on Spotify's page. That sign-in is kept encrypted, so it is still there after the app was closed. Only names are
 * read, one page after the other.
 */
internal class SpotifyWebStore(private val library: MusicRuntime) {
    private class Refused(val code: Int) : IOException("Spotify answered $code")
    private class Missing : IOException("Spotify doesn't show this")

    private val scope = CoroutineScope(library.job + Dispatchers.IO)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
    private val _state = MutableStateFlow(SpotifyState())
    val state: StateFlow<SpotifyState> = _state.asStateFlow()
    @Volatile private var own: SpotifyKey? = null
    @Volatile private var hashes = HASHES
    private var store: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (store != null) return
        store = library.musicSecurePreferences.open(context.applicationContext, STORE)
        if (kept() != null) _state.update { it.copy(signedIn = true) }
    }

    /** What Spotify left in the browser when somebody signed in: enough for a new key, without typing anything. */
    fun kept(): String? = store?.getString(COOKIES, null)?.takeIf { it.isNotBlank() }

    private fun keep(cookies: String?) {
        store?.edit()?.run { if (cookies == null) remove(COOKIES) else putString(COOKIES, cookies) }?.apply()
    }

    private fun key(): SpotifyKey = own ?: kept()?.let(::askKey)?.also { own = it } ?: throw Refused(401)

    /** The key of the account signed in with [cookies], when Spotify's public page gives one. */
    fun keyFrom(cookies: String): SpotifyKey? = runCatching { askKey(cookies) }.getOrNull()

    /** Null when Spotify takes nobody for signed in; no connection is another matter. */
    private fun askKey(cookies: String): SpotifyKey? =
        SpotifyWebAnswers.key(html("https://open.spotify.com/embed/playlist/$ANY_LIST", cookies))?.takeIf { !it.second }?.let { SpotifyKey(it.first) }

    fun signedIn(key: SpotifyKey, cookies: String?) {
        own = key
        keep(cookies)
        _state.value = SpotifyState(signedIn = true)
        loadLists()
    }

    /** Spotify no longer takes what was kept. */
    fun forgetKept() = keep(null)

    fun signInFailed() = _state.update { it.copy(problem = SpotifyProblem.SIGN_IN) }

    fun signOut() {
        own = null
        keep(null)
        _state.value = SpotifyState()
    }

    fun loadLists() = work {
        val key = key()
        val lists = listOf("Playlists", "Podcasts & Shows").flatMap { kind ->
            val all = mutableListOf<SpotifyList>()
            var at = 0
            while (at < MOST) {
                val page = ask(key, "libraryV3", buildJsonObject {
                    putJsonArray("filters") { add(kind) }
                    put("order", JsonNull); put("textFilter", JsonNull)
                    putJsonArray("features") { add("LIKED_SONGS"); add("YOUR_EPISODES_V2") }
                    put("limit", 50); put("offset", at); put("flatten", true); put("folderUri", JsonNull); put("includeFoldersWhenFlattening", true)
                }).inside("me", "libraryV3") ?: throw Refused(401)
                all += SpotifyWebAnswers.library(page)
                at += 50
                if (at >= SpotifyWebAnswers.total(page)) break
                delay(EVERY_MS)
            }
            all
        }
        _state.update { it.copy(lists = lists.distinctBy { list -> list.id }) }
    }

    /** Brings over [chosen]: songs through the import, podcasts by following them in YouTube Music. */
    fun import(chosen: List<SpotifyList>) = work {
        val key = key()
        val missed = mutableListOf<String>()
        for (list in chosen) {
            try {
                if (list.show) { if (!follow(list)) missed += list.name }
                else library.musicImport.add(listOf(if (list.id == SpotifyAccountStore.LIKED_ID) liked(key) else playlist(key, list.id)))
            } catch (_: Missing) {
                missed += list.name
            }
        }
        _state.update { it.copy(missed = missed) }
    }

    /** Brings over what the links in [text] point at. */
    fun importLinks(text: String) = work {
        val links = (SpotifyLinks.read(text) + SpotifyLinks.short(text).flatMap { SpotifyLinks.read(followed(it)) }).distinct()
        if (links.isEmpty()) throw Missing()
        val key = own ?: kept()?.let(::keyFrom)?.also { own = it } ?: SpotifyWebAnswers.key(html("https://open.spotify.com/embed/${links.first().kind}/${links.first().id}"))?.let { SpotifyKey(it.first) } ?: throw Missing()
        for (link in links) when (link.kind) {
            "playlist" -> library.musicImport.add(listOf(playlist(key, link.id)))
            "album" -> library.musicImport.add(listOf(album(key, link.id)))
            else -> {
                val name = SpotifyWebAnswers.showName(html("https://open.spotify.com/embed/show/${link.id}")) ?: throw Missing()
                if (!follow(SpotifyList(link.id, name, null, show = true))) _state.update { it.copy(missed = it.missed + name) }
            }
        }
    }

    private suspend fun playlist(key: SpotifyKey, id: String): ImportList {
        var name = ""
        val tracks = pages(100) { at ->
            val list = ask(key, "fetchPlaylist", buildJsonObject {
                put("uri", "spotify:playlist:$id"); put("offset", at); put("limit", 100); put("enableWatchFeedEntrypoint", false)
            }).inside("playlistV2")
            name = name.ifBlank { list?.text("name").orEmpty() }
            list?.get("content") as? JsonObject
        }
        return ImportList(name.ifBlank { "Spotify" }, tracks)
    }

    private suspend fun album(key: SpotifyKey, id: String): ImportList {
        var name = ""
        val tracks = pages(50) { at ->
            val album = ask(key, "getAlbum", buildJsonObject { put("uri", "spotify:album:$id"); put("locale", ""); put("offset", at); put("limit", 50) }).inside("albumUnion")
            name = name.ifBlank { album?.text("name").orEmpty() }
            album?.get("tracksV2") as? JsonObject
        }
        return ImportList(name.ifBlank { "Spotify" }, tracks.map { if (it.album.isBlank()) it.copy(album = name) else it })
    }

    private suspend fun liked(key: SpotifyKey) = ImportList(MusicImportFiles.LIKED, pages(50) { at ->
        ask(key, "fetchLibraryTracks", buildJsonObject { put("offset", at); put("limit", 50) }).inside("me", "library", "tracks")
    })

    private suspend fun pages(size: Int, read: suspend (Int) -> JsonObject?): List<ImportTrack> {
        val all = mutableListOf<ImportTrack>()
        var at = 0
        while (at < MOST) {
            val page = read(at) ?: throw Missing()
            all += with(SpotifyWebAnswers) { page.rows() }.mapNotNull(SpotifyWebAnswers::track)
            at += size
            if (at >= SpotifyWebAnswers.total(page)) break
            delay(EVERY_MS)
        }
        return all
    }

    private suspend fun follow(show: SpotifyList): Boolean {
        val found = YtMusicRepository.search(show.name, SearchFilter.PODCASTS).getOrNull().orEmpty().mapNotNull { (it as? SearchResult.Browse)?.item }
        val podcast = podcastFor(show, found) ?: return false
        if (library.musicLibrary.shows.value.none { it.browseId == podcast.browseId })
            library.musicLibrary.toggleShow(SavedLibraryItem(podcast.browseId, podcast.title, podcast.subtitle, podcast.thumbnailUrl, System.currentTimeMillis()))
        delay(EVERY_MS)
        return true
    }

    private fun work(run: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null, missed = emptyList()) }
        scope.launch {
            val problem = try {
                val had = own
                try {
                    run()
                } catch (old: Refused) {
                    // The key was an old one: what was kept gives a new one.
                    if (old.code != 401 || had == null || kept() == null) throw old
                    own = null
                    run()
                }
                null
            } catch (stopped: kotlinx.coroutines.CancellationException) {
                throw stopped
            } catch (_: Missing) {
                SpotifyProblem.NOT_FOUND
            } catch (refused: Refused) {
                // Nothing gives a new key: sign in again. What was kept is tried once more by the sign-in page.
                if (refused.code == 401 && (own != null || kept() != null)) { own = null; _state.value = SpotifyState(busy = true); SpotifyProblem.SIGN_IN } else SpotifyProblem.REFUSED
            } catch (_: Exception) {
                SpotifyProblem.OFFLINE
            }
            _state.update { it.copy(busy = false, problem = problem) }
        }
    }

    private suspend fun ask(key: SpotifyKey, name: String, values: JsonObject): JsonObject {
        var renewed = false
        repeat(5) {
            val body = buildJsonObject {
                put("variables", values)
                put("operationName", name)
                putJsonObject("extensions") { putJsonObject("persistedQuery") { put("version", 1); put("sha256Hash", hashes.getValue(name)) } }
            }.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url("https://api-partner.spotify.com/pathfinder/v2/query").header("User-Agent", AGENT).header("Accept", "application/json")
                .header("Origin", "https://open.spotify.com").header("Authorization", "Bearer ${key.access}").post(body)
            key.client?.let { request.header("client-token", it) }
            key.version?.let { request.header("spotify-app-version", it) }
            val wait = http.newCall(request.build()).execute().use { answer ->
                when {
                    answer.isSuccessful -> return SpotifyAnswers.root(answer.body?.string().orEmpty()) ?: throw IOException("Not an answer from Spotify")
                    // Spotify renamed its questions: the web player knows the new names.
                    (answer.code == 412 || answer.code == 400) && !renewed -> { renewed = true; 0L }
                    answer.code == 429 || answer.code >= 500 -> answer.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 60L) ?: 5L
                    else -> throw Refused(answer.code)
                }
            }
            if (wait == 0L) hashes = hashes + newHashes() else delay(wait * 1_000L)
        }
        throw Refused(429)
    }

    private fun newHashes(): Map<String, String> {
        val script = SCRIPT.find(html("https://open.spotify.com/"))?.value ?: throw Refused(412)
        return SpotifyWebAnswers.hashes(html(script))
    }

    private fun html(link: String, cookies: String? = null): String =
        http.newCall(Request.Builder().url(link).header("User-Agent", AGENT).apply { cookies?.let { header("Cookie", it) } }.build()).execute().use { answer ->
            if (answer.code == 404) throw Missing()
            if (!answer.isSuccessful) throw Refused(answer.code)
            answer.body?.string().orEmpty()
        }

    /** Where a short link ends, with the page's own words in case it is a page that sends on by itself. */
    private fun followed(link: String): String =
        http.newCall(Request.Builder().url(link).header("User-Agent", AGENT).build()).execute().use { it.request.url.toString() + " " + it.body?.string().orEmpty().take(200_000) }
            .replace("%2F", "/").replace("%3A", ":")

    private fun JsonObject.inside(vararg path: String): JsonObject? = with(SpotifyWebAnswers) { this@inside["data"].at(*path) as? JsonObject }

    companion object {
        const val AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        const val STORE = "nuvio_music_spotify_web"
        const val COOKIES = "cookies"
        /** Today's Top Hits, a public list of Spotify's own. */
        private const val ANY_LIST = "37i9dQZF1DXcBWIGoYBM5M"
        private const val EVERY_MS = 300L
        private const val MOST = 20_000
        private val SCRIPT = Regex("""https://open\.spotifycdn\.com/cdn/build/web-player/web-player\.[0-9a-z]+\.js""")
        private val HASHES = mapOf(
            "fetchPlaylist" to "5c94045b048151be305a86df3e5c339309cbe07082e2f7975dbf14b055b06e6b",
            "getAlbum" to "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
            "libraryV3" to "83c39c86ce0bd2f045ba068154ef1bf7a75483951fa1c7f1bf28a77b9540f38c",
            "fetchLibraryTracks" to "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240",
        )
    }
}
