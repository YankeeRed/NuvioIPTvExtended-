/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.lyrics.forLyricsSearch
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Asking Alexandria • 42M views" is the line under a card, not an artist: keep the name only. */
internal fun tidyArtist(artist: String): String = if (" • " in artist) InnertubeParser.artistFromSubtitle(artist) else artist

internal fun Song.tidy(): Song = tidyArtist(artist).let { if (it == artist) this else copy(artist = it) }

/** A music video rather than the song itself, also when YouTube doesn't mark it as one. */
internal fun Song.isMusicVideo(): Boolean = !isEpisode && localUri == null && youTubeId.matches(videoId) && (isVideo || musicTitle.containsMatchIn(title))

private val youTubeId = Regex("[A-Za-z0-9_-]{11}")

private val spaces = Regex("[^\\p{L}\\p{N}]+")
private val leadingArtist = Regex("^\\s*(.+?)\\s+[-–—]\\s+(.+)$")

/** The title without the artist in front of it, when that is the artist of the song. */
internal fun titleWithoutArtist(title: String, artist: String): String {
    val match = leadingArtist.find(title) ?: return title
    val wanted = MusicFilters.normalizeArtistName(artist)
    val left = MusicFilters.normalizeArtistName(match.groupValues[1])
    return if (wanted.isNotBlank() && (left == wanted || left.startsWith("$wanted ") || wanted.startsWith("$left "))) match.groupValues[2] else title
}

/**
 * The same for the song and its music video, which YouTube gives different ids. A live take, a remix or an acoustic
 * version keeps its own. Empty when the artist isn't known, so such a song is only itself.
 */
internal fun sameSongKey(title: String, artist: String): String {
    val clean = tidyArtist(artist)
    val lead = MusicFilters.normalizeArtistName(MusicFilters.splitArtistNames(clean).firstOrNull() ?: clean)
    val name = titleWithoutArtist(title, clean).forLyricsSearch().lowercase().replace(spaces, " ").trim()
    return if (lead.isBlank() || name.isBlank()) "" else "$lead|$name"
}

/** Everything liked: on this phone, on the YouTube account and on Spotify. */
internal class Likes(private val local: List<StoredSong>, private val account: List<Song>, private val spotify: List<StoredSong> = emptyList()) {
    private val ids = HashSet<String>().apply { local.mapTo(this) { it.videoId }; account.mapTo(this) { it.videoId }; spotify.mapTo(this) { it.videoId } }
    private val keys = HashSet<String>().apply {
        local.mapTo(this) { sameSongKey(it.title, it.artist) }
        account.mapTo(this) { sameSongKey(it.title, it.artist) }
        spotify.mapTo(this) { sameSongKey(it.title, it.artist) }
        remove("")
    }

    operator fun contains(song: Song): Boolean = song.videoId in ids || sameSongKey(song.title, song.artist) in keys

    /** The liked entries that are [song], in whichever version they were liked. */
    fun onPhone(song: Song): List<StoredSong> = same(local, song)

    fun fromSpotify(song: Song): List<StoredSong> = same(spotify, song)

    private fun same(songs: List<StoredSong>, song: Song): List<StoredSong> = sameSongKey(song.title, song.artist).let { key ->
        songs.filter { it.videoId == song.videoId || (key.isNotEmpty() && sameSongKey(it.title, it.artist) == key) }
    }

    fun onAccount(song: Song): List<Song> = sameSongKey(song.title, song.artist).let { key ->
        account.filter { it.videoId == song.videoId || (key.isNotEmpty() && sameSongKey(it.title, it.artist) == key) }
    }
}

internal fun currentLikes() = Likes(MusicLibrary.liked.value, MusicAccountRepository.likedSongs.value, spotifyLikes(MusicLibrary.playlists.value))

/** The heart: likes [song] here and on its service, or takes the like away everywhere. Returns true when it is liked now. */
internal fun toggleLike(song: Song, scope: CoroutineScope): Boolean {
    if (song.videoId.isBlank()) return false
    val likes = currentLikes()
    val disliked = MusicLibrary.disliked.value.versionsOf(song)
    // A song disliked here can still be among the account's likes when YouTube didn't take the dislike.
    val on = disliked.isNotEmpty() || song !in likes
    if (disliked.isNotEmpty()) {
        MusicLibrary.takeDislikeBack(disliked.mapTo(HashSet()) { it.videoId })
        // Liking takes it back on YouTube as well; that leaves the other versions.
        disliked.filter { it.videoId != song.videoId }.map { it.toSong() }.filter { MusicFilters.run { it.isYouTubeTrack() } }
            .forEach { MusicAccountRepository.syncDislike(it, false) }
    }
    val phone = likes.onPhone(song)
    if (on) MusicLibrary.like(song) else {
        MusicLibrary.unlike(phone.mapTo(HashSet()) { it.videoId })
        // Only the copy here; nothing is changed on Spotify.
        val gone = likes.fromSpotify(song).mapTo(HashSet()) { it.videoId }
        if (gone.isNotEmpty()) MusicLibrary.removeSpotifyLikes(gone)
    }
    when {
        song.videoId.startsWith("navidrome:") -> scope.launch(Dispatchers.IO) { MusicNavidrome.setStarred(song, on) }
        !song.localUri.isNullOrBlank() -> Unit
        on -> MusicAccountRepository.syncLike(song, true)
        else -> (likes.onAccount(song) + phone.map { it.toSong() }).distinctBy { it.videoId }
            .filter { MusicFilters.run { it.isYouTubeTrack() } }
            .forEach { MusicAccountRepository.syncLike(it, false) }
    }
    return on
}
