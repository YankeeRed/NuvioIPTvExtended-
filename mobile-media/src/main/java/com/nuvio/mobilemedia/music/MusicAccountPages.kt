/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.music.MusicFilters.isUsable

/** Everything read from a list that comes in pages. [whole] is false when YouTube stopped answering before its end. */
internal class ReadPages<T>(val items: List<T>, val whole: Boolean)

/** The waits before a page that didn't come is asked for again. */
internal val PAGE_RETRIES = listOf(1_000L, 3_000L, 6_000L)

/**
 * Reads [first] and every page after it. A page that doesn't come is asked for again a few times: taking its absence
 * for the end of the list would silently leave out all songs after it.
 */
internal fun <P : Any, T> readPages(
    first: P, items: (P) -> List<T>, next: (P) -> String?, more: (P) -> P?, maxPages: Int, onMore: (List<T>) -> Unit = {},
    retries: List<Long> = PAGE_RETRIES, wait: (Long) -> Unit = Thread::sleep,
): ReadPages<T> {
    val all = mutableListOf<T>()
    val seen = HashSet<String>()
    var page = first
    while (true) {
        all += items(page)
        val cursor = next(page)
        if (cursor.isNullOrBlank() || cursor in seen) return ReadPages(all, true)
        if (seen.size >= maxPages) return ReadPages(all, false)
        seen += cursor
        onMore(all)
        var following = runCatching { more(page) }.getOrNull()
        for (pause in retries) {
            if (following != null) break
            wait(pause)
            following = runCatching { more(page) }.getOrNull()
        }
        page = following ?: return ReadPages(all, false)
    }
}

/** What was [read] this time, and the songs known from before that come after the point where YouTube stopped. */
internal fun keepKnown(read: List<Song>, known: List<Song>): List<Song> {
    val ids = read.mapTo(HashSet()) { it.videoId }
    return read + known.filter { it.videoId !in ids }
}

/** YouTube's own lists that aren't somebody's music: liked videos, Watch later and endless mixes. */
internal fun isMusicList(id: String): Boolean =
    id.isNotBlank() && id !in VIDEO_LISTS && id != LIKED_MUSIC_ID && !id.startsWith("RD")

/** The songs of a YouTube playlist, or only what surely is music when it is mostly other videos. */
internal fun musicOfList(songs: List<Song>, artists: Set<String>): List<Song> {
    val sure = songsIn(songs, artists)
    return if (sure.size * 3 >= songs.size) songs.filter { it.isUsable() && !isClearlyVideo(it) }.distinctBy { it.videoId } else sure
}
