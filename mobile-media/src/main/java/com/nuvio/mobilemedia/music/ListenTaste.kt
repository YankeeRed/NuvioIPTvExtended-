/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlin.math.exp

/**
 * What the play log says about taste: a song heard to its end counts fully, one left halfway counts half, and one
 * skipped right away counts against it. Everything fades over about three weeks.
 */
internal class ListenTaste(log: List<MusicPlay>, private val now: Long, disliked: List<StoredSong> = emptyList()) {
    private val byId = HashMap<String, Double>()
    private val byName = HashMap<String, Double>()
    private val dislikes = Dislikes(disliked)
    /** Songs skipped more than they were enjoyed. */
    private val unwanted: Set<String>

    init {
        log.forEach { play ->
            val worth = when {
                play.skipped -> -0.6
                play.before > 0 -> play.before * 0.7
                else -> {
                    val length = play.toSong().durationMillis()
                    if (length <= 0L) (play.ms / 180_000.0).coerceIn(0.3, 1.0) else (play.ms.toDouble() / (length * 0.9)).coerceIn(0.1, 1.0)
                }
            } * fade(play.at)
            byId.merge(play.id, worth, Double::plus)
            sameSongKey(play.title, play.artist).takeIf { it.isNotEmpty() }?.let { byName.merge(it, worth, Double::plus) }
        }
        val skips = log.filter { it.skipped }.groupingBy { sameSongKey(it.title, it.artist).ifEmpty { it.id } }.eachCount()
        // One skip can be a mistake or a mood; two without liking it in between is an answer.
        unwanted = skips.filter { (key, times) -> times >= 2 && (byName[key] ?: byId[key] ?: 0.0) < 0.0 }.keys
    }

    private fun fade(at: Long): Double = exp(-(now - at).coerceAtLeast(0L) / 86_400_000.0 * 0.693 / 21.0)

    /** How much the song is enjoyed lately, or null when the log doesn't know it. Below zero: mostly skipped. */
    fun of(id: String): Double? = byId[id]

    fun isUnwanted(song: Song): Boolean = isDisliked(song) || (unwanted.isNotEmpty() &&
        (sameSongKey(song.title, song.artist).ifEmpty { song.videoId } in unwanted))

    fun isDisliked(song: Song): Boolean = song in dislikes

    /** What skipping its songs takes from an artist. */
    val skipped: List<MusicPlay> = log.filter { it.skipped }
    fun skipWeight(play: MusicPlay): Double = 0.6 * fade(play.at)
}
