/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song

/** A song counts as just heard for this long. */
internal const val JUST_HEARD_MS = 12 * 3_600_000L

/** Autoplay looks for more songs once this few are left. */
internal const val TOP_UP_AT = 3
private const val TOP_UP_SONGS = 25
private const val PER_ARTIST = 3

/** The same for a song and its music video. */
internal fun Song.sameSong(): String = sameSongKey(title, artist).ifEmpty { videoId }

private fun Song.leadArtist(): String =
    MusicFilters.normalizeArtistName(MusicFilters.splitArtistNames(artist).firstOrNull() ?: artist)

/** Songs played or skipped lately, with when that was last. */
internal fun justHeard(log: List<MusicPlay>, now: Long): Map<String, Long> =
    log.takeLastWhile { now - it.at < JUST_HEARD_MS }.filter { it.before == 0 }.associate { it.toSong().sameSong() to it.at }

/**
 * What plays when song [start] of a row the app made is tapped: that song, then the rest of the row without what was
 * just [heard]. A row made mostly of heard songs (Recently played) keeps them, the longest ago first.
 */
internal fun mixFrom(songs: List<Song>, start: Int, heard: Map<String, Long>): List<Song> {
    val picked = songs.getOrNull(start) ?: return emptyList()
    val rest = (songs.drop(start + 1) + songs.take(start)).distinctBy { it.sameSong() }.filter { it.sameSong() != picked.sameSong() }
    val (old, fresh) = rest.partition { it.sameSong() in heard }
    return listOf(picked) + fresh + if (old.size > fresh.size) old.sortedBy { heard.getValue(it.sameSong()) } else emptyList()
}

/**
 * Songs to go on with, taken in turn from [radios]: none that is in the [queue], was just [heard] or keeps being
 * skipped, and only a few by one artist. When that leaves nothing, only the end of the queue is left out.
 */
internal fun moreSongs(queue: List<Song>, radios: List<List<Song>>, heard: Set<String>, unwanted: (Song) -> Boolean): List<Song> {
    val mixed = (0 until (radios.maxOfOrNull { it.size } ?: 0)).flatMap { i -> radios.mapNotNull { it.getOrNull(i) } }
        .filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }.distinctBy { it.sameSong() }
    fun without(known: List<Song>): List<Song> {
        val ids = known.mapTo(HashSet()) { it.videoId }
        val names = known.mapTo(HashSet()) { it.sameSong() }
        return mixed.filter { it.videoId !in ids && it.sameSong() !in names }
    }
    val artists = HashMap<String, Int>()
    return without(queue)
        .filter { it.sameSong() !in heard && !unwanted(it) }
        .filter { artists.merge(it.leadArtist(), 1, Int::plus)!! <= PER_ARTIST }
        .take(TOP_UP_SONGS)
        .ifEmpty { without(queue.takeLast(50)).take(TOP_UP_SONGS) }
}
