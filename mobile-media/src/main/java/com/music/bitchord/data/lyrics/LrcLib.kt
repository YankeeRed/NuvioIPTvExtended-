/*
 * BitChord by Kushagra Singh and contributors, via Nuvio One. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/music/bitchord/data/lyrics/LrcLib.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.music.bitchord.data.lyrics

import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Lyrics from LRCLIB — a free, key-less, community lyrics database.
 *
 * Asked by artist and title first, then by free text. Results are
 * line-synced `[mm:ss.xx]` LRC — LRCLIB has no word-level timing, so
 * highlighting is per line — or the plain words when nobody timed them.
 */
object LrcLib {

    private const val BASE = "https://lrclib.net/api"
    private const val AGENT = "BitChord (https://github.com/bitchord)"

    private val json = Json { ignoreUnknownKeys = true }

    /** A song on LRCLIB, as far as we need it. */
    internal data class Hit(val title: String, val artist: String, val seconds: Double, val synced: String?, val plain: String?)

    /** LRCLIB can take a while to answer, longer than the other sources are given. */
    private val client by lazy { Http.client.newBuilder().callTimeout(12, TimeUnit.SECONDS).build() }

    /** Lyrics for a track under any of its [names] (title to artist), or null when nothing usable is published. */
    suspend fun find(names: List<Pair<String, String>>, durationMs: Long): List<LyricLine>? = withContext(Dispatchers.IO) {
        val seconds = (durationMs / 1000).toInt()
        val hits = mutableListOf<Hit>()
        for ((title, artist) in names) {
            if (artist.isBlank()) continue
            val page = search("track_name" to title, "artist_name" to artist).filter { it.isFor(title, artist) }
            best(page, seconds)?.takeIf { it.first }?.let { return@withContext it.second }
            hits += page
        }
        // Any word may match here, so the song has to be recognised in the answer.
        val (title, artist) = names.lastOrNull() ?: return@withContext null
        hits += search("q" to "$artist $title".trim()).filter { hit -> names.any { hit.isFor(it.first, it.second) } }
        best(hits, seconds)?.second
    }

    /**
     * The best of [hits] and whether its lines are timed. Timings only fit a version of about the same length; from
     * another one (a video with a long intro) the words are shown without them.
     */
    internal fun best(hits: List<Hit>, seconds: Int): Pair<Boolean, List<LyricLine>>? {
        val near = hits.sortedBy { if (seconds > 0) abs(it.seconds - seconds) else 0.0 }
        near.filter { seconds <= 0 || abs(it.seconds - seconds) <= SAME_LENGTH_SECONDS }.forEach { hit ->
            hit.synced?.let(::parseLrc)?.takeIf { lines -> lines.any { it.text.isNotBlank() } }?.let { return true to it }
        }
        near.forEach { hit ->
            val words = hit.plain?.lineSequence()?.map { it.trim() }?.filter { it.isNotEmpty() }?.map { LyricLine(0L, it) }?.toList().orEmpty()
                .ifEmpty { hit.synced?.let(::parseLrc).orEmpty().filter { it.text.isNotBlank() }.map { LyricLine(0L, it.text) } }
            if (words.isNotEmpty()) return false to words
        }
        return null
    }

    /** The same title, with or without what's in brackets, by one of the same artists. */
    internal fun Hit.isFor(wantedTitle: String, wantedArtist: String): Boolean {
        val wantedBy = wantedArtist.words()
        return title.words().let { it.isNotEmpty() && (it == wantedTitle.words() || title.core() == wantedTitle.core()) } &&
            artist.words().any { it in wantedBy }
    }

    private fun String.core(): Set<String> = replace(BRACKETS, " ").words().ifEmpty { words() }

    private fun String.words(): Set<String> =
        lowercase().replace("'", "").replace("’", "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it != "the" }.toSet()

    private fun search(vararg query: Pair<String, String>): List<Hit> = runCatching {
        val url = "$BASE/search".toHttpUrl().newBuilder().apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }.build()
        parseHits(get(url.toString()) ?: return emptyList())
    }.getOrDefault(emptyList())

    internal fun parseHits(body: String): List<Hit> = (json.parseToJsonElement(body) as? JsonArray).orEmpty()
        .mapNotNull { it as? JsonObject }.map {
            fun text(name: String) = (it[name] as? JsonPrimitive)?.contentOrNull?.takeIf { value -> value.isNotBlank() }
            Hit(text("trackName") ?: text("name").orEmpty(), text("artistName").orEmpty(),
                (it["duration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0, text("syncedLyrics"), text("plainLyrics"))
        }

    private fun get(url: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    /**
     * `[mm:ss.xx] words`. Metadata tags carry no timestamp and fall out on
     * their own. A stamp with no words marks an instrumental break; those are
     * kept, but only where the silence is long enough to be worth showing —
     * otherwise the line would blink out between two sung phrases. A stamp
     * with nothing after it closes the final line, so it always survives.
     */
    fun parseLrc(lrc: String): List<LyricLine> {
        val all = lrc.lineSequence().mapNotNull { line ->
            val match = STAMP.find(line) ?: return@mapNotNull null
            val (minutes, seconds, fraction) = match.destructured
            // Two digits mean centiseconds, three mean milliseconds.
            val fractionMs = when (fraction.length) {
                2 -> fraction.toLong() * 10
                3 -> fraction.toLong()
                else -> 0L
            }
            val body = line.substring(match.range.last + 1)
            // Detect the RTL marker that was written by [toEnhancedLrc].
            val (text, alignment) = stripAlignmentMarker(body)
            LyricLine(
                timeMs = minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fractionMs,
                // Stripped rather than rebuilt from the runs below: the spacing
                // and punctuation between two words belong to the line, and
                // re-joining the words with single spaces would quietly rewrite
                // a line that never had them.
                text = text.replace(WORD_STAMP, "").trim(),
                words = parseWordRuns(text),
                alignment = alignment,
            )
        }.sortedBy { it.timeMs }.toList()

        val kept = all.filterIndexed { index, line ->
            if (!line.isGap) return@filterIndexed true
            // A trailing stamp closes off the last line — that's the outro.
            val next = all.getOrNull(index + 1) ?: return@filterIndexed true
            next.timeMs - line.timeMs >= MIN_GAP_MS
        }

        // Nothing stands for the intro — LRC files start at the first sung
        // word — so give the run-up its own break when it's long enough.
        val first = kept.firstOrNull() ?: return kept
        return if (!first.isGap && first.timeMs >= MIN_GAP_MS) {
            listOf(LyricLine(0L, "")) + kept
        } else {
            kept
        }
    }

    /**
     * Strip the alignment marker written by [toEnhancedLrc] and return the
     * clean body along with the recovered alignment.
     *
     * The marker is `<R>` — a word-stamp-looking token that never appears in
     * genuine A2 output (word stamps use `<mm:ss.xx>`, not bare `<R>`). It sits
     * at the very start of the body, before the first real stamp.
     */
    private fun stripAlignmentMarker(body: String): Pair<String, LyricAlignment> {
        if (body.startsWith(ALIGNMENT_MARKER)) {
            return body.substringAfter(ALIGNMENT_MARKER) to LyricAlignment.End
        }
        return body to LyricAlignment.Start
    }

    private const val ALIGNMENT_MARKER = "<R>"
    private const val SAME_LENGTH_SECONDS = 8

    /**
     * The `<mm:ss.xx>` runs of an "enhanced" A2 line, as words.
     *
     * Each run ends where the next one starts, which is why a line written by
     * [toEnhancedLrc] closes with a bare stamp: that last one names no word, it
     * just states where the previous one stopped. A run with no text is
     * therefore a terminator rather than a word, here and in the files other
     * A2 writers produce.
     *
     * Empty for a plain line, which is what keeps [LyricLine.isWordSynced]
     * honest — a line-synced source stays line-synced through this.
     */
    private fun parseWordRuns(body: String): List<LyricWord> {
        val marks = WORD_STAMP.findAll(body).toList()
        if (marks.isEmpty()) return emptyList()
        val runs = marks.mapIndexed { index, mark ->
            val until = marks.getOrNull(index + 1)?.range?.first ?: body.length
            msOf(mark) to body.substring(mark.range.last + 1, until)
        }
        // The next run's stamp is this one's end — including when that run is
        // the closing terminator, which is the only thing that gives the last
        // word of a line an end at all. A run with no space after it is one
        // syllable of a word that carries on, which is how [toEnhancedLrc]
        // writes a word whose syllables were timed apart.
        return wordsFromRuns(
            runs.mapIndexed { index, (startMs, text) ->
                TimedRun(startMs, runs.getOrNull(index + 1)?.first ?: startMs, text)
            },
        )
    }

    private fun msOf(mark: MatchResult): Long {
        val (minutes, seconds, fraction) = mark.destructured
        val fractionMs = when (fraction.length) {
            2 -> fraction.toLong() * 10
            3 -> fraction.toLong()
            else -> 0L
        }
        return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fractionMs
    }

    private val BRACKETS = Regex("""[(\[][^)\]]*[)\]]""")
    private val STAMP = Regex("""\[(\d{1,2}):(\d{2})[.:](\d{2,3})]""")
    private val WORD_STAMP = Regex("""<(\d{1,3}):(\d{2})[.:](\d{2,3})>""")
}
