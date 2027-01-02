/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.os.SystemClock
import com.music.bitchord.data.lyrics.forLyricsSearch
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** A song on one's own server, and how it is kept there. */
internal data class OwnCopy(val song: Song, val suffix: String, val kbps: Int) {
    val lossless: Boolean get() = suffix.lowercase() in LOSSLESS
    /** YouTube gives 128 to 256. */
    val better: Boolean get() = lossless || kbps >= 256
    val label: String get() = listOfNotNull(suffix.uppercase().takeIf { it.isNotBlank() }, kbps.takeIf { it > 0 }?.let { "$it kbps" }).joinToString(" · ")

    private companion object { val LOSSLESS = setOf("flac", "alac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff") }
}

/** Finds the same recording of a YouTube song on one's own Navidrome server, to be played in its place. */
internal class OwnCopies(private val library: MusicRuntime) {
    private class Answer(val copy: OwnCopy?, val server: String)
    private val found = ConcurrentHashMap<String, Answer>()
    /** What somebody picked for a song: its own copy (true) or YouTube (false), until the app closes. */
    private val picked = ConcurrentHashMap<String, Boolean>()
    @Volatile private var quietUntil = 0L

    fun pick(song: Song, own: Boolean) { picked[song.videoId] = own }

    /** The copy to play now, or null for YouTube. Asking the server holds the song up no longer than [BUDGET_MS]. */
    suspend fun instead(song: Song): OwnCopy? {
        val choice = picked[song.videoId]
        if (choice == false || choice == null && !library.internetArchive.lossless()) return null
        return withTimeoutOrNull(BUDGET_MS) { find(song) }?.takeIf { choice == true || it.better }
    }

    suspend fun find(song: Song): OwnCopy? {
        val config = library.musicNavidrome.config.value
        if (!config.configured || !with(MusicFilters) { song.isYouTubeTrack() } || song.isEpisode || MusicAddonRegistry.isAddonTrack(song.videoId)) return null
        val server = config.url + "|" + config.username
        found[song.videoId]?.takeIf { it.server == server }?.let { return it.copy }
        if (SystemClock.elapsedRealtime() < quietUntil) return null
        val words = searchWords(song).ifBlank { return null }
        val answer = withContext(Dispatchers.IO) { library.musicNavidrome.search(words) }
        // A server that can't be reached isn't asked again for every song.
        val copies = answer.getOrElse { quietUntil = SystemClock.elapsedRealtime() + 60_000L; return null }
        if (found.size > 500) found.clear()
        return best(song, copies).also { found[song.videoId] = Answer(it, server) }
    }

    internal companion object {
        const val BUDGET_MS = 2_500L

        fun searchWords(song: Song): String {
            val artist = tidyArtist(song.artist).let { MusicFilters.splitArtistNames(it).firstOrNull() ?: it }
            return (titleWithoutArtist(song.title, artist).forLyricsSearch() + " " + artist).replace(Regex("[^\\p{L}\\p{N}']+"), " ").trim()
        }

        /** The same song, as long as the one wanted: a live take or a longer cut is another recording. */
        fun best(song: Song, copies: List<OwnCopy>): OwnCopy? {
            val key = sameSongKey(song.title, song.artist).ifBlank { return null }
            val length = song.durationMillis()
            return copies.filter { copy ->
                val other = copy.song.durationMillis()
                sameSongKey(copy.song.title, copy.song.artist) == key && (length <= 0L || other <= 0L || abs(length - other) <= 5_000L)
            }.maxWithOrNull(compareBy<OwnCopy> { it.lossless }.thenBy { it.kbps })
        }
    }
}

/** What the other places found for a search, next to YouTube's answer. */
data class OtherResults(val own: List<Song> = emptyList(), val free: List<SearchResult> = emptyList())

/**
 * One list out of all places: the songs on one's own server first, each once, then YouTube's with what is free to share
 * after its first [FREE_AFTER] rows.
 */
internal fun oneList(addons: List<SearchResult>, youtube: List<SearchResult>, others: OtherResults): List<SearchResult> {
    val own = others.own.distinctBy { sameSongKey(it.title, it.artist).ifBlank { it.videoId } }
    val keys = own.mapNotNullTo(HashSet()) { sameSongKey(it.title, it.artist).ifBlank { null } }
    val rest = youtube.filter { row ->
        val song = (row as? SearchResult.Track)?.song ?: (row as? SearchResult.TopTrack)?.song
        song == null || song.isVideo || sameSongKey(song.title, song.artist) !in keys
    }
    return own.map { SearchResult.Track(it) } + addons + rest.take(FREE_AFTER) + others.free + rest.drop(FREE_AFTER)
}

private const val FREE_AFTER = 8
