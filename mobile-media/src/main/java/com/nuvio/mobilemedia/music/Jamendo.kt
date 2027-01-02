/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal const val JAMENDO_ID = "jamendo:"
internal fun Song.fromJamendo() = videoId.startsWith(JAMENDO_ID)
/** Streamed from a place that gives music away, and so to be played on any device. */
internal fun Song.isFree() = fromArchive() || fromJamendo()

/** Jamendo's names for its forms. */
internal val ArchiveFormat.onJamendo: String get() = when (this) { ArchiveFormat.FLAC, ArchiveFormat.FLAC24 -> "flac"; ArchiveFormat.MP3 -> "mp32"; ArchiveFormat.OGG -> "ogg" }
internal val jamendoFormats = listOf(ArchiveFormat.FLAC, ArchiveFormat.MP3, ArchiveFormat.OGG)

internal class JamendoError(val code: Int) : IOException("Jamendo error $code") {
    val wrongKey get() = code == 5 || code == 11
}

internal object JamendoRead {
    private fun JsonObject.word(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty().trim()

    private fun results(text: String): List<JsonObject> {
        val root = ArchiveRead.tree(text) ?: throw IOException("No answer")
        val code = (root["headers"] as? JsonObject)?.word("code")?.toIntOrNull() ?: throw IOException("No answer")
        if (code != 0) throw JamendoError(code)
        return (root["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    }

    fun tracks(text: String): List<Song> = results(text).mapNotNull(::song)

    /** Where the file of the one song asked for is, or null when its artist doesn't let people save it. */
    fun download(text: String): String? {
        val track = results(text).firstOrNull() ?: throw IOException("Nothing there")
        return track.word("audiodownload").takeIf { it.startsWith("https://") && track.word("audiodownload_allowed") != "false" }
    }

    private fun song(it: JsonObject): Song? {
        val id = it.word("id").ifBlank { return null }
        val stream = it.word("audio").ifBlank { return null }
        val seconds = it.word("duration").toIntOrNull() ?: 0
        return Song(
            videoId = "$JAMENDO_ID$id", title = it.word("name").ifBlank { return null }, artist = it.word("artist_name").ifBlank { "Jamendo" },
            thumbnailUrl = it.word("image").ifBlank { it.word("album_image") }.ifBlank { null },
            durationText = seconds.takeIf { s -> s > 0 }?.let { s -> String.format(Locale.US, "%d:%02d", s / 60, s % 60) },
            albumName = it.word("album_name").ifBlank { null }, localUri = stream,
        )
    }

    /** The same song in another form. */
    fun link(stream: String, format: ArchiveFormat): String =
        stream.toHttpUrlOrNull()?.takeIf { it.queryParameter("format") != null }?.newBuilder()?.setQueryParameter("format", format.onJamendo)?.build()?.toString() ?: stream
}

/** Music independent artists give away on Jamendo. Apps ask for it with a Client ID, which everybody gets for free. */
internal class Jamendo(private val library: MusicRuntime) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val picked = ConcurrentHashMap<String, ArchiveFormat>()
    val key: StateFlow<String> get() = library.integrations.jamendo
    /** What its page shows next. */
    private val _words = MutableStateFlow("")
    val words: StateFlow<String> = _words.asStateFlow()

    fun search(words: String) { _words.value = words.trim() }

    private suspend fun ask(key: String, build: HttpUrl.Builder.() -> Unit): List<Song> = JamendoRead.tracks(read(key, build))

    private suspend fun read(key: String, build: HttpUrl.Builder.() -> Unit): String = withContext(Dispatchers.IO) {
        val url = "https://api.jamendo.com/v3.0/tracks/".toHttpUrl().newBuilder().addQueryParameter("client_id", key).addQueryParameter("format", "json")
            .addQueryParameter("audioformat", ArchiveFormat.MP3.onJamendo).addQueryParameter("imagesize", "500").addQueryParameter("type", "single albumtrack").apply(build).build()
        http.newCall(Request.Builder().url(url).header("User-Agent", "Starfish/1.0").build()).execute().use { answer ->
            if (!answer.isSuccessful) throw IOException("HTTP ${answer.code}")
            answer.body?.string().orEmpty()
        }
    }

    /** True when Jamendo takes it. */
    suspend fun take(key: String): Boolean {
        try { ask(key.trim()) { addQueryParameter("limit", "1") } } catch (error: JamendoError) { if (error.wrongKey) return false else throw error }
        library.integrations.storeJamendo(key)
        return true
    }

    suspend fun find(words: String, limit: Int, offset: Int = 0): List<Song> = if (key.value.isBlank()) emptyList() else ask(key.value) {
        addQueryParameter("search", words); addQueryParameter("limit", "$limit"); addQueryParameter("offset", "$offset")
    }

    /** What is listened to most this month, one song of each artist. An empty [genre] is all of them. */
    suspend fun popular(genre: String, offset: Int = 0): List<Song> = ask(key.value) {
        if (genre.isNotEmpty()) addQueryParameter("tags", genre)
        addQueryParameter("featured", "1"); addQueryParameter("groupby", "artist_id"); addQueryParameter("boost", "popularity_month")
        addQueryParameter("limit", "$PAGE"); addQueryParameter("offset", "$offset")
    }

    /** The same recording as [song], when its artist is there. */
    suspend fun same(song: Song): Song? {
        val wanted = sameSongKey(song.title, song.artist).ifBlank { return null }
        val length = song.durationMillis()
        return find(OwnCopies.searchWords(song), 10).firstOrNull {
            val other = it.durationMillis()
            sameSongKey(it.title, it.artist) == wanted && (length <= 0L || other <= 0L || abs(length - other) <= 5_000L)
        }
    }

    fun formatOf(song: Song): ArchiveFormat = picked[song.videoId] ?: if (library.internetArchive.lossless()) ArchiveFormat.FLAC else ArchiveFormat.MP3
    fun playFrom(song: Song): String = JamendoRead.link(song.localUri.orEmpty(), formatOf(song))
    fun pick(song: Song, format: ArchiveFormat) { picked[song.videoId] = format }
    fun picked(song: Song): ArchiveFormat? = picked[song.videoId]

    /** The file to save for a song, see [InternetArchiveStore.downloadSource]. */
    suspend fun downloadSource(context: android.content.Context, videoId: String, keep: String?): SongFileSource {
        if (key.value.isBlank()) error(context.getString(com.nuvio.mobilemedia.R.string.mjam_download_key))
        val format = jamendoFormats.firstOrNull { it.ending == keep } ?: picked[videoId] ?: if (library.internetArchive.lossless()) ArchiveFormat.FLAC else ArchiveFormat.MP3
        val link = JamendoRead.download(read(key.value) { addQueryParameter("id", videoId.removePrefix(JAMENDO_ID)); addQueryParameter("audiodlformat", format.onJamendo) })
            ?: error(context.getString(com.nuvio.mobilemedia.R.string.mjam_listen_only))
        return SongFileSource(link, 0L, format.ending, "Starfish/1.0")
    }

    companion object {
        const val PAGE = 40
        val GENRES = listOf("rock", "metal", "pop", "hiphop", "electronic", "songwriter", "jazz", "classical", "lounge", "relaxation", "soundtrack", "world")
    }
}
