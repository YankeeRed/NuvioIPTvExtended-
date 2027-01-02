/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.net.ConnectivityManager
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** How a recording is stored, best first. */
internal enum class ArchiveFormat(val label: String, val lossless: Boolean, val ending: String) {
    FLAC24("FLAC 24-bit", true, "flac"), FLAC("FLAC", true, "flac"), MP3("MP3", false, "mp3"), OGG("Ogg", false, "ogg")
}

internal enum class ArchiveQuality { AUTO, LOSSLESS, SMALL }

internal data class ArchiveFile(val name: String, val format: ArchiveFormat, val kbps: Int, val bytes: Long)

/** One song of a concert or release, in every form it is kept. */
internal data class ArchiveTrack(val key: String, val title: String, val seconds: Int, val files: List<ArchiveFile>) {
    /** FLAC in CD quality comes before 24 bits: it is a third of the size and sounds the same. */
    fun pick(lossless: Boolean): ArchiveFile {
        val order = if (lossless) listOf(ArchiveFormat.FLAC, ArchiveFormat.FLAC24, ArchiveFormat.MP3, ArchiveFormat.OGG)
            else listOf(ArchiveFormat.MP3, ArchiveFormat.OGG, ArchiveFormat.FLAC, ArchiveFormat.FLAC24)
        return files.minBy { order.indexOf(it.format) }
    }
}

/** A concert, a release, or (with [artist]) everything there is by a band. */
internal data class ArchiveShow(val id: String, val title: String, val by: String, val date: String, val cover: String, val kind: String = "etree", val count: Int = 0) {
    val artist: Boolean get() = kind == "collection"
}

/** Some bands let people listen, but not save: those have no [downloads]. */
internal data class ArchiveAlbum(val show: ArchiveShow, val tracks: List<ArchiveTrack>, val downloads: Boolean = true)

internal data class ArchiveAccount(val name: String = "", val item: String = "", val user: String = "", val sig: String = "") {
    val signedIn: Boolean get() = user.isNotBlank() && sig.isNotBlank()
}

internal enum class ArchiveSignIn { OK, NO_ACCOUNT, WRONG_PASSWORD, OFFLINE, REFUSED }

/** Where the page is. Back goes to the one before. */
internal sealed interface ArchivePlace {
    data class Found(val words: String) : ArchivePlace
    data class Artist(val show: ArchiveShow) : ArchivePlace
    data class Show(val show: ArchiveShow) : ArchivePlace
    data object Favorites : ArchivePlace
}

/** A recording of the song somebody is listening to. */
internal data class ArchiveVersion(val show: ArchiveShow, val track: ArchiveTrack)

internal const val ARCHIVE_ID = "archive:"
internal fun Song.fromArchive() = videoId.startsWith(ARCHIVE_ID)

/** Only what bands allow and labels give away; anybody can put anything in the rest of the site. */
private const val FREE = "(collection:etree OR collection:netlabels)"
private const val ITEMS = "$FREE AND NOT mediatype:collection"

internal object ArchiveRead {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val general = setOf("etree", "netlabels", "stream_only", "audio", "audio_music", "opensource_audio", "GratefulDead_Stream")

    fun tree(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /** A field there can be a word or a list of words. */
    private fun JsonElement?.words(): List<String> = when (this) {
        is JsonPrimitive -> listOfNotNull(contentOrNull)
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> emptyList()
    }
    private fun JsonObject.word(name: String) = get(name).words().firstOrNull().orEmpty().trim()

    fun shows(root: JsonObject?): List<ArchiveShow> =
        ((root?.get("response") as? JsonObject)?.get("docs") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::show) }

    fun show(it: JsonObject): ArchiveShow? {
        val id = it.word("identifier").ifBlank { return null }
        val kind = it.word("mediatype")
        // A concert has no picture of its own, its band does.
        val band = if (kind == "etree") it["collection"].words().firstOrNull { name -> name !in general && !name.startsWith("fav-") } else null
        return ArchiveShow(id, it.word("title").ifBlank { id }, it.word("creator"), it.word("date").take(10), cover(band ?: id), kind, it.word("item_count").toIntOrNull() ?: 0)
    }

    fun cover(id: String) = "https://archive.org/services/img/$id"

    fun album(root: JsonObject?): ArchiveAlbum? {
        val show = (root?.get("metadata") as? JsonObject)?.let(::show) ?: return null
        val files = (root["files"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val groups = files.groupBy { stem(it.word("original").ifBlank { it.word("name") }) }
        val tracks = groups.mapNotNull { (key, group) ->
            val kept = group.filter { it.word("private") != "true" }.mapNotNull(::file).sortedByDescending { it.kbps }.distinctBy { it.format }.sortedBy { it.format }
            if (kept.isEmpty()) return@mapNotNull null
            // The length of old Shorten files is wrong, so what can be played is asked.
            val playable = kept.map { it.name }.toSet()
            val length = group.filter { it.word("name") in playable }.map { seconds(it.word("length")) }.firstOrNull { it > 0 } ?: 0
            ArchiveTrack(key, tidyTitle(group.map { it.word("title") }.firstOrNull { it.isNotBlank() } ?: key.substringAfterLast('/')), length, kept)
        }
        val rules = root["metadata"] as? JsonObject
        val downloads = "stream_only" !in rules?.get("collection").words() && rules?.word("access-restricted-item") != "true"
        return ArchiveAlbum(show, tracks.sortedWith { a, b -> byNumber(a.key, b.key) }, downloads)
    }

    private fun file(it: JsonObject): ArchiveFile? {
        val name = it.word("name")
        val format = it.word("format")
        val end = name.substringAfterLast('.').lowercase()
        val kind = when {
            end == "flac" -> if ("24" in format) ArchiveFormat.FLAC24 else ArchiveFormat.FLAC
            end == "mp3" && "Sample" !in format -> ArchiveFormat.MP3
            end == "ogg" -> ArchiveFormat.OGG
            else -> return null
        }
        val bytes = it.word("size").toLongOrNull() ?: 0L
        val length = seconds(it.word("length"))
        val kbps = it.word("bitrate").toFloatOrNull()?.toInt()?.takeIf { it > 0 } ?: if (length > 0) (bytes * 8 / 1000 / length).toInt() else 0
        return ArchiveFile(name, kind, kbps, bytes)
    }

    private val smaller = Regex("_(?:vbr|64kb|128kb)$")
    private fun stem(name: String) = name.substringBeforeLast('.').lowercase().replace(smaller, "")

    fun seconds(text: String): Int = if (':' in text) text.split(':').fold(0) { sum, part -> sum * 60 + (part.toFloatOrNull()?.toInt() ?: 0) } else text.toFloatOrNull()?.toInt() ?: 0

    private val leading = Regex("^\\d{1,2}\\s*[.)\\-]\\s*(?=\\S)")
    private fun tidyTitle(title: String) = title.replace(leading, "").ifBlank { title }

    private val runs = Regex("\\d+|\\D+")
    /** "2 Song" comes before "10 Song". */
    fun byNumber(a: String, b: String): Int {
        val left = runs.findAll(a).map { it.value }.toList()
        val right = runs.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(left.size, right.size)) {
            val x = left[i].toLongOrNull(); val y = right[i].toLongOrNull()
            val order = if (x != null && y != null) x.compareTo(y) else left[i].compareTo(right[i])
            if (order != 0) return order
        }
        return left.size - right.size
    }

    private val live = Regex("^(.*?)\\s*Live at (.+?) on \\d{4}-\\d{2}-\\d{2}$", RegexOption.IGNORE_CASE)
    /** The place of a concert, or the name of a release. */
    fun place(show: ArchiveShow): String = live.matchEntire(show.title)?.groupValues?.get(2) ?: show.title

    private val other = Regex("[^\\p{L}\\p{N}']+")
    /** What somebody typed, without what the site's search takes for a command. */
    fun words(text: String) = text.lowercase().replace(other, " ").trim()

    private val year = Regex("^(?:19|20)\\d\\d$")
    /** Every word has to be in the name or the title; a year is the year it was played. */
    fun searchFor(text: String): String {
        val (years, names) = words(text).split(' ').filter { it.isNotBlank() }.partition { year.matches(it) }
        val name = names.joinToString(" ")
        return listOfNotNull(
            name.takeIf { it.isNotBlank() }?.let { "(title:($it) OR creator:($it))" },
            years.takeIf { it.isNotEmpty() }?.joinToString(" OR ", "(", ")") { "year:$it OR title:$it" },
        ).joinToString(" AND ")
    }

    private val extras = Regex("\\([^)]*\\)|\\[[^]]*]")
    private val spaces = Regex("[^\\p{L}\\p{N}]+")
    /** A title without what stands around it; of two songs played as one, the first. */
    fun plain(title: String) = title.substringBefore('>').replace(extras, " ").lowercase().replace("'", "").replace("’", "").replace(spaces, " ").trim()

    fun songSearch(title: String, artist: String): String? {
        val name = words(title.replace(extras, " ")).ifBlank { return null }
        val by = words(artist).removePrefix("the ").ifBlank { return null }
        return "$ITEMS AND creator:(\"$by\") AND (title:(\"$name\") OR description:(\"$name\") OR subject:(\"$name\"))"
    }

    fun song(show: ArchiveShow, track: ArchiveTrack, file: ArchiveFile) = Song(
        videoId = "$ARCHIVE_ID${show.id}/${track.key}", title = track.title, artist = show.by.ifBlank { "Internet Archive" }, thumbnailUrl = show.cover,
        durationText = track.seconds.takeIf { it > 0 }?.let(::clock), albumName = listOf(show.date.takeIf { show.kind == "etree" }.orEmpty(), place(show)).filter { it.isNotBlank() }.joinToString(" · "),
        localUri = url(show.id, file.name),
    )

    fun url(id: String, name: String): String =
        "https://archive.org/download".toHttpUrl().newBuilder().addPathSegment(id).apply { name.split('/').forEach { addPathSegment(it) } }.build().toString()

    fun showOf(videoId: String) = videoId.removePrefix(ARCHIVE_ID).substringBefore('/')

    private fun clock(seconds: Int) = if (seconds >= 3600) String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)

    /** What the site says after a sign-in. A cookie comes with its rules behind a semicolon. */
    fun account(root: JsonObject?): Pair<ArchiveSignIn, ArchiveAccount?> {
        val values = root?.get("values") as? JsonObject
        if (root?.word("success") != "true") return when (values?.word("reason")) {
            "account_not_found" -> ArchiveSignIn.NO_ACCOUNT
            "account_bad_password" -> ArchiveSignIn.WRONG_PASSWORD
            else -> ArchiveSignIn.REFUSED
        } to null
        val cookies = values?.get("cookies") as? JsonObject
        val name = values?.word("screenname").orEmpty()
        val item = values?.word("itemname").orEmpty().removePrefix("@").ifBlank { name.lowercase().replace(Regex("[^a-z0-9]+"), "_") }
        val account = ArchiveAccount(name.ifBlank { item }, item, cookies?.word("logged-in-user").orEmpty().substringBefore(';').trim(), cookies?.word("logged-in-sig").orEmpty().substringBefore(';').trim())
        return if (account.signedIn) ArchiveSignIn.OK to account else ArchiveSignIn.REFUSED to null
    }
}

/** The Internet Archive: concerts bands let people share, and releases given away for free. */
class InternetArchiveStore internal constructor(private val library: MusicRuntime) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private var app: Context? = null
    private val albums = ConcurrentHashMap<String, ArchiveAlbum>()
    /** Lists read before, by what was asked. */
    internal val lists = ConcurrentHashMap<String, ArchiveList>()
    /** The form somebody picked for a song, until the app closes. */
    private val picked = ConcurrentHashMap<String, ArchiveFormat>()

    private val _account = MutableStateFlow(ArchiveAccount())
    internal val account: StateFlow<ArchiveAccount> = _account.asStateFlow()
    private val _quality = MutableStateFlow(ArchiveQuality.AUTO)
    internal val quality: StateFlow<ArchiveQuality> = _quality.asStateFlow()
    private val _places = MutableStateFlow<List<ArchivePlace>>(emptyList())
    internal val places: StateFlow<List<ArchivePlace>> = _places.asStateFlow()
    private val _favorites = MutableStateFlow<List<ArchiveShow>?>(null)
    internal val favorites: StateFlow<List<ArchiveShow>?> = _favorites.asStateFlow()

    private fun kept(context: Context) = library.musicSecurePreferences.open(context, STORE)

    /** Blocking; call from an IO dispatcher. */
    @Synchronized
    fun init(context: Context) {
        if (app != null) return
        val store = kept(context.applicationContext)
        _account.value = ArchiveAccount(store.getString("name", "").orEmpty(), store.getString("item", "").orEmpty(), store.getString("user", "").orEmpty(), store.getString("sig", "").orEmpty())
        _quality.value = ArchiveQuality.entries.firstOrNull { it.name == store.getString("quality", null) } ?: ArchiveQuality.AUTO
        app = context.applicationContext
    }

    internal fun setQuality(value: ArchiveQuality) {
        _quality.value = value
        app?.let { kept(it).edit().putString("quality", value.name).apply() }
    }

    internal fun open(place: ArchivePlace) = _places.update { if (it.lastOrNull() == place) it else it + place }
    /** False on the first page. */
    fun back(): Boolean = _places.value.isNotEmpty().also { if (it) _places.update { places -> places.dropLast(1) } }
    fun search(words: String) { _places.value = listOfNotNull(words.trim().takeIf { it.isNotBlank() }?.let(ArchivePlace::Found)) }

    private fun address(path: String, build: HttpUrl.Builder.() -> Unit) = "https://archive.org/$path".toHttpUrl().newBuilder().apply(build).build()

    private fun ask(request: Request.Builder): String = http.newCall(request.header("User-Agent", "Starfish/1.0").build()).execute().use { answer ->
        val text = answer.body?.string().orEmpty()
        if (!answer.isSuccessful && !text.trimStart().startsWith("{")) throw IOException("HTTP ${answer.code}")
        text
    }

    private suspend fun find(query: String, order: String, rows: Int, page: Int): List<ArchiveShow> = withContext(Dispatchers.IO) {
        val root = ArchiveRead.tree(ask(Request.Builder().url(address("advancedsearch.php") {
            addQueryParameter("q", query)
            listOf("identifier", "title", "creator", "date", "mediatype", "collection", "item_count").forEach { addQueryParameter("fl[]", it) }
            addQueryParameter("sort[]", order); addQueryParameter("rows", "$rows"); addQueryParameter("page", "$page"); addQueryParameter("output", "json")
        })))
        // A search it can't read is answered with an error, not with an empty list.
        if (root?.get("response") == null) throw IOException("No answer")
        ArchiveRead.shows(root)
    }

    internal suspend fun popular() = find("collection:etree AND NOT mediatype:collection", "week desc", 20, 1)
    internal suspend fun releases() = find("collection:netlabels AND NOT mediatype:collection", "week desc", 20, 1)
    internal suspend fun bands() = find("collection:etree AND mediatype:collection", "downloads desc", 40, 1)
    internal suspend fun search(words: String, page: Int): List<ArchiveShow> {
        val query = ArchiveRead.searchFor(words).ifBlank { return emptyList() }
        val bands = if (page == 1) runCatching { find("collection:etree AND mediatype:collection AND title:(${ArchiveRead.words(words)})", "downloads desc", 5, 1) }
            .onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList()) else emptyList()
        return bands + find("$ITEMS AND $query", "downloads desc", PAGE, page)
    }
    /** The few most played ones for the one search of Music. */
    internal suspend fun few(words: String): List<ArchiveShow> {
        val query = ArchiveRead.searchFor(words).ifBlank { return emptyList() }
        return find("$ITEMS AND $query", "downloads desc", 5, 1)
    }
    internal suspend fun of(band: ArchiveShow, words: String, newest: Boolean, page: Int): List<ArchiveShow> {
        val query = ArchiveRead.searchFor(words)
        return find("collection:${band.id} AND NOT mediatype:collection" + if (query.isBlank()) "" else " AND $query", if (newest) "date desc" else "downloads desc", PAGE, page)
    }

    internal suspend fun album(id: String): ArchiveAlbum = albums[id] ?: withContext(Dispatchers.IO) {
        ArchiveRead.album(ArchiveRead.tree(ask(Request.Builder().url(address("metadata") { addPathSegment(id) })))) ?: throw IOException("Nothing there")
    }.also { if (albums.size > 60) albums.clear(); albums[id] = it }

    internal fun songs(album: ArchiveAlbum): List<Song> = album.tracks.map { ArchiveRead.song(album.show, it, it.pick(lossless())) }

    /** FLAC is about five times as much data: with Automatic only on Wi-Fi. */
    internal fun lossless(): Boolean = when (_quality.value) {
        ArchiveQuality.LOSSLESS -> true
        ArchiveQuality.SMALL -> false
        ArchiveQuality.AUTO -> app?.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false
    }

    /** Where [song] is played from now: what suits the connection, or the form picked for it. */
    internal suspend fun playFrom(song: Song): String {
        val id = ArchiveRead.showOf(song.videoId)
        val known = albums[id] ?: withTimeoutOrNull(6_000) { runCatching { album(id) }.onFailure { if (it is CancellationException) throw it }.getOrNull() }
        val track = known?.tracks?.firstOrNull { song.videoId == "$ARCHIVE_ID$id/${it.key}" } ?: return song.localUri.orEmpty()
        val file = track.files.firstOrNull { it.format == picked[song.videoId] } ?: track.pick(lossless())
        return ArchiveRead.url(id, file.name)
    }

    internal fun pick(song: Song, format: ArchiveFormat) { picked[song.videoId] = format }
    internal fun picked(song: Song): ArchiveFormat? = picked[song.videoId]

    /** The file to save for a song: the form picked for it or what the setting says, and [keep] to go on with one that was begun. */
    internal suspend fun downloadSource(videoId: String, keep: String?): SongFileSource {
        val id = ArchiveRead.showOf(videoId)
        val album = album(id)
        if (!album.downloads) error(app?.getString(com.nuvio.mobilemedia.R.string.march_listen_only) ?: "Listening only")
        val track = album.tracks.firstOrNull { videoId == "$ARCHIVE_ID$id/${it.key}" } ?: throw IOException("Nothing there")
        val file = track.files.firstOrNull { it.format.ending == keep } ?: track.files.firstOrNull { it.format == picked[videoId] } ?: track.pick(lossless())
        return SongFileSource(ArchiveRead.url(id, file.name), file.bytes, file.format.ending, "Starfish/1.0")
    }

    /** Recordings of one song, the most played concerts first. */
    internal suspend fun versions(title: String, artist: String): List<ArchiveVersion> {
        val query = ArchiveRead.songSearch(title, artist) ?: return emptyList()
        val wanted = ArchiveRead.plain(title)
        return coroutineScope {
            find(query, "downloads desc", 8, 1).map { show ->
                async { runCatching { album(show.id) }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let { album ->
                    album.tracks.firstOrNull { ArchiveRead.plain(it.title) == wanted }?.let { ArchiveVersion(album.show, it) }
                } }
            }.awaitAll().filterNotNull()
        }
    }

    /** The password is sent to the Internet Archive once and not kept. */
    internal suspend fun signIn(email: String, password: String): ArchiveSignIn = withContext(Dispatchers.IO) {
        val answer = try {
            ask(Request.Builder().url(address("services/xauthn/") { addQueryParameter("op", "login") })
                .post(FormBody.Builder().add("email", email.trim()).add("password", password).build()))
        } catch (error: IOException) { return@withContext ArchiveSignIn.OFFLINE }
        val (result, account) = ArchiveRead.account(ArchiveRead.tree(answer))
        if (account != null) {
            _account.value = account
            _favorites.value = null
            app?.let { kept(it).edit().putString("name", account.name).putString("item", account.item).putString("user", account.user).putString("sig", account.sig).apply() }
        }
        result
    }

    internal fun signOut() {
        _account.value = ArchiveAccount()
        _favorites.value = null
        app?.let { kept(it).edit().remove("name").remove("item").remove("user").remove("sig").apply() }
        _places.update { places -> places.filter { it != ArchivePlace.Favorites } }
    }

    internal suspend fun loadFavorites() {
        val item = _account.value.item.ifBlank { return }
        val found = find("collection:fav-$item AND (mediatype:etree OR mediatype:audio)", "addeddate desc", 200, 1)
        if (_account.value.item == item) _favorites.value = found
    }

    /** False when the Internet Archive didn't take it. Its own list shows a change a little later, so it is changed here as well. */
    internal suspend fun favorite(show: ArchiveShow, on: Boolean): Boolean {
        val account = _account.value
        if (!account.signedIn) return false
        val taken = withContext(Dispatchers.IO) {
            runCatching {
                ask(Request.Builder().url(address("bookmarks.php") {
                    if (on) { addQueryParameter("add_bookmark", "1"); addQueryParameter("mediatype", show.kind); addQueryParameter("identifier", show.id); addQueryParameter("title", show.title) }
                    else addQueryParameter("del_bookmark", show.id)
                    addQueryParameter("output", "json")
                }).header("Cookie", "logged-in-user=${account.user}; logged-in-sig=${account.sig}"))
            }.getOrNull()
        } ?: return false
        if (refused(taken)) return false
        _favorites.update { list -> list.orEmpty().filter { it.id != show.id }.let { if (on) listOf(show) + it else it } }
        return true
    }

    internal companion object {
        const val STORE = "nuvio_music_archive"
        const val PAGE = 40
        fun refused(answer: String) = answer.isBlank() || "type=\"error\"" in answer || Regex("\"success\"\\s*:\\s*false").containsMatchIn(answer) || "must be logged in" in answer
    }
}

/** A concert or release as a row of Music's search. */
internal fun archiveRow(show: ArchiveShow) = com.music.bitchord.data.model.SearchResult.Browse(com.music.bitchord.data.model.BrowseItem(
    "$ARCHIVE_ID${show.id}", ArchiveRead.place(show), listOf("Internet Archive", show.by, show.date).filter { it.isNotBlank() }.joinToString(" · "), show.cover,
    com.music.bitchord.data.model.BrowseType.ALBUM))

internal fun archiveShow(row: com.music.bitchord.data.model.BrowseItem): ArchiveShow? = row.browseId.takeIf { it.startsWith(ARCHIVE_ID) }?.let {
    val about = row.subtitle.split(" · ")
    ArchiveShow(it.removePrefix(ARCHIVE_ID), row.title, about.getOrNull(1).orEmpty(), about.getOrNull(2).orEmpty(), row.thumbnailUrl.orEmpty())
}
