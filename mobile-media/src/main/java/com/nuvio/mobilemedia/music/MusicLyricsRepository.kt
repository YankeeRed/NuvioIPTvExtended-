/*
 * Nuvio One by zoga2o3-ops and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicLyricsRepository.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.lyrics.BetterLyrics
import com.music.bitchord.data.lyrics.BiniLyrics
import com.music.bitchord.data.lyrics.LrcLib
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.YouTubeMusicLyrics
import com.music.bitchord.data.lyrics.YouTubeTranscriptLyrics
import com.music.bitchord.data.lyrics.artistForLyricsSearch
import com.music.bitchord.data.lyrics.forLyricsSearch
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Lyrics for a track, trying BitChord's word-synced providers first and falling back to
 * line-synced LRCLIB and YouTube.
 *
 * BiniLyrics and BetterLyrics return Apple Music TTML with per-word timing; LRCLIB is
 * line-synced; the video's captions and YouTube Music's Lyrics tab are the last resort for tracks the
 * catalogues don't have. All providers are asked concurrently, each by every name in [lyricsQueries], but answers
 * are taken in that priority order.
 */
object MusicLyricsRepository {
    data class Lyrics(
        val source: String,
        val lines: List<LyricLine>,
        /** The words come from the album recording, and nothing tells how this video differs from it. */
        val mayBeOff: Boolean = false,
    ) {
        val hasTiming: Boolean get() = lines.any { it.timeMs > 0L }
        val wordSynced: Boolean get() = lines.any { it.isWordSynced }
    }

    /** How long the word-synced sources may hold up a plainer answer. */
    private const val BEST_MS = 5_000L
    /** LRCLIB often needs several seconds; its answer is worth waiting for when nothing else has the song. */
    private const val LAST_MS = 16_000L

    /** Finding the song a video belongs to, and reading the video's captions. */
    private const val BASE_MS = 8_000L
    private const val CAPTIONS = "Captions"

    private val cache = ConcurrentHashMap<String, Lyrics>()

    fun cached(videoId: String): Lyrics? = cache[videoId]

    /**
     * The words of [song], timed for exactly this recording. A music video often has an intro or a skit the album
     * version doesn't, and lyrics are written for the album version: those are fetched for the song itself ([album],
     * or the one YouTube Music pairs with the video) and then moved to where the video sings them.
     */
    suspend fun lyrics(song: Song, album: Song? = null): Lyrics? {
        cache[song.videoId]?.let { return it }
        if (!song.isMusicVideo()) return find(song)
        val base = album?.takeIf { !it.isMusicVideo() && it.localUri == null }
            ?: withTimeoutOrNull(BASE_MS) {
                runCatching { withContext(Dispatchers.IO) { YtMusicRepository.resolveAudio(song.copy(isVideo = true)) } }.getOrNull()
            }?.takeIf { it.videoId != song.videoId }
        val found = (if (base != null) cache[base.videoId] ?: find(base) else null) ?: find(song) ?: return null
        val timed = if (!found.hasTiming || found.source == CAPTIONS) found else {
            val map = base?.let { YtMusicRepository.versionTimeMap(it.videoId, song.videoId) }
            val shift = if (map != null) null else withTimeoutOrNull(BASE_MS) { YouTubeTranscriptLyrics.lyrics(song.videoId) }
                ?.let { captionShift(found.lines, it) }
            when {
                map != null -> found.copy(lines = found.lines.map { it.retimed(map::map) })
                shift != null -> found.copy(lines = found.lines.map { line -> line.retimed { (it + shift).coerceAtLeast(0L) } })
                else -> found.copy(mayBeOff = base == null || abs(base.durationMillis() - song.durationMillis()) > 2_000L)
            }
        }
        return timed.also { cache[song.videoId] = it }
    }

    private suspend fun find(song: Song): Lyrics? {
        val queries = lyricsQueries(song.title, song.artist)
        val durationMs = song.durationMillis()
        val album = song.albumName
        // Its own scope: an answer is shown at once, without waiting for the sources that are still busy.
        val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            fun ask(find: suspend () -> List<LyricLine>?): Deferred<List<LyricLine>?> = work.async {
                runCatching { find() }.getOrNull()?.takeIf { lines -> lines.any { it.text.isNotBlank() } }
            }
            val bini = ask { queries.firstNotNullOfOrNull { BiniLyrics.lyrics(it.title, it.artist, durationMs, album)?.lines } }
            val better = ask { queries.firstNotNullOfOrNull { BetterLyrics.lyrics(it.title, it.artist, durationMs, album) } }
            val lrcLib = ask { LrcLib.find(queries.map { it.title to it.artist }, durationMs) }
            val youtubeMusic = ask { YouTubeMusicLyrics.lyrics(song.videoId) }
            val youtubeTranscript = ask { YouTubeTranscriptLyrics.lyrics(song.videoId) }

            val started = System.nanoTime()
            suspend fun Deferred<List<LyricLine>?>.by(limitMs: Long): List<LyricLine>? {
                val left = limitMs - (System.nanoTime() - started) / 1_000_000
                return withTimeoutOrNull(left.coerceAtLeast(1L)) { await() }
            }
            fun found(lines: List<LyricLine>?, source: String): Lyrics? =
                lines?.let { Lyrics(source, it) }?.also { cache[song.videoId] = it }

            val apple = "Apple Music · BiniLyrics"
            bini.by(BEST_MS)?.takeIf { lines -> lines.any { it.isWordSynced } }?.let { return found(it, apple) }
            better.by(BEST_MS)?.takeIf { lines -> lines.any { it.isWordSynced } }?.let { return found(it, "BetterLyrics") }
            found(bini.by(BEST_MS), apple)?.let { return it }
            found(better.by(BEST_MS), "BetterLyrics")?.let { return it }
            found(lrcLib.by(LAST_MS), "LRCLIB")?.let { return it }
            found(youtubeTranscript.by(LAST_MS), CAPTIONS)?.let { return it }
            found(youtubeMusic.by(LAST_MS), "Music catalogue")?.let { return it }
            return found(bini.by(LAST_MS), apple) ?: found(better.by(LAST_MS), "BetterLyrics")
        } finally {
            work.cancel()
        }
    }
}

internal data class LyricsQuery(val title: String, val artist: String)

private val brackets = Regex("""\s*[(\[][^()\[\]]*[)\]]""")
private val packaging = Regex(
    """(?i)\b(official|video|audio|visuali[sz]er|lyrics?|m/?v|hd|hq|4k|explicit|clean|full\s*song|remaster(ed)?|clip|clipe|oficial|album version)\b""")
/** Another recording, whose words or timing can differ: never dropped from the name. */
private val otherTake = Regex("""(?i)\b(live|remix|mix|acoustic|unplugged|demo|cover|sped|slowed|nightcore|reprise|instrumental|karaoke|edit|version)\b""")

/**
 * The names a song may be listed under, likeliest first: as it is; by its first artist; without a second title in
 * brackets; and, for an upload by somebody else ("Artist - Song"), by the artist in the title.
 */
internal fun lyricsQueries(rawTitle: String, rawArtist: String): List<LyricsQuery> {
    val artist = MusicFilters.cleanArtistName(tidyArtist(rawArtist).artistForLyricsSearch())
    val lead = MusicFilters.splitArtistNames(artist).firstOrNull() ?: artist
    fun String.clean(): String = brackets.replace(this) { bracket ->
        val text = bracket.value
        if (packaging.containsMatchIn(text) && !otherTake.containsMatchIn(text.replace(Regex("(?i)album version"), ""))) " " else text
    }.substringBefore(" | ").forLyricsSearch()
    val title = titleWithoutArtist(rawTitle, artist).clean()
    val short = brackets.replace(title) { if (otherTake.containsMatchIn(it.value)) it.value else " " }.trim().ifBlank { title }
    val out = mutableListOf(LyricsQuery(title, artist), LyricsQuery(title, lead), LyricsQuery(short, lead))
    Regex("^\\s*(.+?)\\s+[-–—]\\s+(.+)$").find(rawTitle)?.takeIf { title.startsWith(it.groupValues[1].trim()) }?.let {
        out += LyricsQuery(it.groupValues[2].clean(), it.groupValues[1].trim())
    }
    return out.filter { it.title.isNotBlank() }.distinct()
}
