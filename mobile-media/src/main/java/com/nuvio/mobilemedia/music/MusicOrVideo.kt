/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis

/** YouTube's own lists of videos: liked videos, Watch later and the history. The liked songs have their own list here. */
internal val VIDEO_LISTS = setOf("LL", "WL", "HL")

private const val LONGEST_SONG_MS = 15 * 60_000L

private val videoTitle = Regex(
    """\b(?:full (?:movie|episode)|episode\s*\d+|ep\.?\s?\d{1,4}|s\d{1,2}\s?e\d{1,3}|gameplay|walkthrough|let'?s play|speedrun|vlog|unboxing|podcast|interview|""" +
        """reacts? to|reaction (?:to|video)|(?:official |movie |season \d+ )trailer|trailer \d|teaser trailer|movie clip|tutorial|review|explained|documentary|highlights|""" +
        """eng(?:lish)? (?:sub|dub)(?:bed|title[sd]?)?|how to (?:make|build|fix|get|install|use|play)|top \d+)\b|#shorts?\b|第\s*\d+\s*[集话話回]""",
    RegexOption.IGNORE_CASE,
)
/** An hour of these is still music. */
private val longMusic = Regex("""\b(?:full (?:album|ep)|albums?|mix|mixtape|megamix|concert|live|session|playlist|compilation|soundtrack|ost|greatest hits|best of|hours? of)\b""", RegexOption.IGNORE_CASE)
private val artistAndTitle = Regex("""^\s*(.+?)\s+[-–—]\s+\S""")

private fun fromMusicChannel(song: Song): Boolean =
    song.artist.trim().let { it.endsWith(" - Topic", ignoreCase = true) || it.endsWith("VEVO", ignoreCase = true) }

/** Clearly no song: too long for one, or called an episode, a trailer, a review and so on. An unknown upload is not clear. */
internal fun isClearlyVideo(song: Song): Boolean = when {
    song.localUri != null || !song.albumId.isNullOrBlank() || fromMusicChannel(song) -> false
    song.durationMillis() > LONGEST_SONG_MS -> !longMusic.containsMatchIn(song.title)
    musicTitle.containsMatchIn(song.title) -> false
    else -> videoTitle.containsMatchIn(song.title)
}

/**
 * Tells songs from other videos in what comes from the YouTube account. [links] is what YouTube Music says about the
 * tracks, [followed] the artists somebody follows, and [songs] those whose artists are known by them.
 */
internal class MusicSense(songs: List<Song>, private val links: Map<String, SongLinks>, followed: List<SavedLibraryItem> = emptyList()) {
    /** Normalized names of whoever surely makes music. */
    val artists: Set<String> = buildSet {
        followed.forEach { if (it.browseId.isNotBlank()) add(MusicFilters.normalizeArtistName(it.title)) }
        songs.forEach { if (isByItsArtist(it)) add(nameOf(it)) }
        remove("")
    }

    private fun nameOf(song: Song) = MusicFilters.normalizeArtistName(leadArtist(song))

    fun isVideo(song: Song): Boolean = links[song.videoId].let { link ->
        link?.official != true && isClearlyVideo(song.with(link))
    }

    /** Sure of both: it is music, and the name on it is the artist's, not that of somebody who uploaded it. */
    private fun isByItsArtist(song: Song): Boolean {
        val link = links[song.videoId]
        if (link?.official == true || !(song.albumId ?: link?.albumId).isNullOrBlank() || fromMusicChannel(song)) return true
        if (isClearlyVideo(song)) return false
        val named = artistAndTitle.find(song.title)?.let { MusicFilters.normalizeArtistName(leadArtist(song.copy(artist = it.groupValues[1]))) }
        return if (named != null) named == nameOf(song) else musicTitle.containsMatchIn(song.title)
    }

    /** False for the channel of a video. True as well while YouTube Music hasn't been asked about the song yet. */
    fun givesArtist(song: Song): Boolean =
        !isVideo(song) && (isByItsArtist(song) || nameOf(song) in artists || links[song.videoId]?.official != false)

    /** For a song out of a playlist: an upload nobody vouches for needs at least a title like that of a song. */
    fun isSongOfList(song: Song): Boolean =
        !isVideo(song) && (givesArtist(song) || artistAndTitle.containsMatchIn(song.title))
}
