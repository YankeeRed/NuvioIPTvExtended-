/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.lyrics.LyricLine
import kotlin.math.abs

/** The line with every moment in it moved by [move], words and syllables included. */
internal fun LyricLine.retimed(move: (Long) -> Long): LyricLine = copy(
    timeMs = move(timeMs),
    words = words.map { word ->
        word.copy(startMs = move(word.startMs), endMs = move(word.endMs),
            syllables = word.syllables.map { it.copy(startMs = move(it.startMs), endMs = move(it.endMs)) })
    },
    sungUntilMs = sungUntilMs?.let(move),
    background = background?.retimed(move),
    timingSource = timingSource?.retimed(move),
)

private val notWord = Regex("[^\\p{L}\\p{N}' ]+")
private fun words(text: String): Set<String> =
    text.lowercase().replace('’', '\'').replace(notWord, " ").split(' ').filterTo(HashSet()) { it.length > 1 }

/**
 * How much later the words are sung in a video than in [lines], found by comparing them with the video's own
 * [captions]. Every line that also stands in the captions proposes a difference; a chorus proposes several, but only
 * the true one is proposed by most lines. Null when too few agree.
 */
internal fun captionShift(lines: List<LyricLine>, captions: List<LyricLine>): Long? {
    val sung = lines.filter { it.timeMs > 0L }.map { it.timeMs to words(it.text) }.filter { it.second.size >= 3 }
    val shown = captions.map { it.timeMs to words(it.text) }.filter { it.second.size >= 2 }
    if (sung.size < 4 || shown.size < 4) return null
    val votes = sung.flatMapIndexed { index, (at, text) ->
        shown.mapNotNull { (then, caption) ->
            val common = text.count { it in caption }
            if (common >= 2 && common >= 0.6 * minOf(text.size, caption.size) && common >= 0.4 * text.size) index to (then - at) else null
        }
    }.sortedBy { it.second }
    var best = emptyList<Pair<Int, Long>>()
    var agreeing = 0
    var from = 0
    votes.indices.forEach { to ->
        while (votes[to].second - votes[from].second > WINDOW_MS) from++
        val group = votes.subList(from, to + 1)
        val lineCount = group.distinctBy { it.first }.size
        if (lineCount > agreeing) { agreeing = lineCount; best = group.toList() }
    }
    if (agreeing < 4 || agreeing < sung.size * 0.25) return null
    return best[best.size / 2].second.takeIf { abs(it) <= 180_000L }
}

private const val WINDOW_MS = 1_600L
