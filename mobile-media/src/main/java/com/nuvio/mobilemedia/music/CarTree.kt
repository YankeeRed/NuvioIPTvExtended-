/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.net.Uri
import com.music.bitchord.data.model.Song

/** One line on the car's screen: a list to open, or something that plays. */
internal data class CarEntry(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val picture: String? = null,
    val opens: Boolean = false,
    /** The heading it stands under. */
    val group: String? = null,
)

/** What the lists are made of, read when they are asked for. */
internal interface CarMusic {
    fun recent(): List<Song>
    fun liked(): List<Song>
    fun downloaded(): List<Song>
    fun ownPlaylists(): List<StoredPlaylist>
    fun accountPlaylists(): List<MusicAccountPlaylist>
    /** Asks YouTube Music, so off the main thread. */
    suspend fun accountSongs(id: String): List<Song>
    suspend fun search(words: String): List<Song>
}

internal data class CarWords(
    val recent: String, val liked: String, val playlists: String, val downloaded: String,
    val shuffle: String, val yours: String, val youtube: String,
)

/** What a tap or a spoken request starts. */
internal data class CarQueue(val songs: List<Song>, val start: Int, val shuffle: Boolean)

/** Music as Android Auto shows it: four tabs, lists of songs, big "Shuffle all" on top. */
internal class CarTree(private val music: CarMusic, private val words: CarWords) {
    /** The songs of playlists on YouTube that were opened, so a tap doesn't ask for them again. */
    private val opened = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()

    suspend fun children(id: String): List<CarEntry> = when (id) {
        ROOT -> listOf(
            CarEntry(RECENT, words.recent, opens = true),
            CarEntry(LIKED, words.liked, opens = true),
            CarEntry(PLAYLISTS, words.playlists, opens = true),
            CarEntry(DOWNLOADED, words.downloaded, opens = true),
        )
        PLAYLISTS -> music.ownPlaylists().filter { it.songs.isNotEmpty() }.map {
            CarEntry(OWN + it.id, it.name, it.songs.size.toString(), it.songs.firstNotNullOfOrNull { s -> s.toSong().thumbnailUrl }, opens = true, group = words.yours)
        } + music.accountPlaylists().map { CarEntry(ACCOUNT + it.id, it.title, it.count?.toString(), it.thumbnailUrl, opens = true, group = words.youtube) }
        else -> {
            val songs = songs(id).take(MOST)
            val list = Uri.encode(id)
            (if (songs.size > 1) listOf(CarEntry("$SHUFFLE$list", words.shuffle)) else emptyList()) +
                songs.map { CarEntry("$SONG$list|${it.videoId}", it.title, it.artist, it.thumbnailUrl) }
        }
    }

    /** The queue for a tapped line, or null when it is gone. */
    suspend fun tapped(id: String): CarQueue? {
        if (id.startsWith(SHUFFLE)) return shuffled(songs(Uri.decode(id.removePrefix(SHUFFLE))))
        if (!id.startsWith(SONG)) return songs(id).takeIf { it.isNotEmpty() }?.let { CarQueue(it, 0, shuffle = false) }
        val (list, song) = id.removePrefix(SONG).split('|', limit = 2).takeIf { it.size == 2 } ?: return null
        val songs = songs(Uri.decode(list))
        val at = songs.indexOfFirst { it.videoId == song }
        return if (at < 0) null else CarQueue(songs, at, shuffle = false)
    }

    /** "Play … on Starfish": one of your playlists by its name, else what YouTube Music finds; nothing named plays your likes. */
    suspend fun spoken(said: String?): CarQueue? {
        val wanted = said.orEmpty().trim()
        if (wanted.isEmpty()) return shuffled(music.liked().ifEmpty { music.recent() }.ifEmpty { music.downloaded() })
        fun named(name: String) = plain(name).let { it.isNotEmpty() && (it == plain(wanted) || it == plain(wanted).removeSuffix(" playlist")) }
        if (named(words.liked)) return shuffled(music.liked())
        music.ownPlaylists().firstOrNull { named(it.name) && it.songs.isNotEmpty() }?.let { return CarQueue(it.songs.map { s -> s.toSong() }, 0, shuffle = false) }
        music.accountPlaylists().firstOrNull { named(it.title) }?.let { found ->
            songs(ACCOUNT + found.id).takeIf { it.isNotEmpty() }?.let { return CarQueue(it, 0, shuffle = false) }
        }
        return music.search(wanted).takeIf { it.isNotEmpty() }?.let { CarQueue(it, 0, shuffle = false) }
    }

    private fun shuffled(songs: List<Song>) = if (songs.isEmpty()) null else CarQueue(songs, songs.indices.random(), shuffle = true)

    private suspend fun songs(id: String): List<Song> = when {
        id == RECENT -> music.recent()
        id == LIKED -> music.liked()
        id == DOWNLOADED -> music.downloaded()
        id.startsWith(OWN) -> music.ownPlaylists().firstOrNull { it.id == id.removePrefix(OWN) }?.songs.orEmpty().map { it.toSong() }
        id.startsWith(ACCOUNT) -> opened[id] ?: music.accountSongs(id.removePrefix(ACCOUNT)).also { if (it.isNotEmpty()) opened[id] = it }
        else -> emptyList()
    }.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }

    companion object {
        const val ROOT = "music"
        const val RECENT = "recent"
        const val LIKED = "liked"
        const val PLAYLISTS = "playlists"
        const val DOWNLOADED = "downloaded"
        private const val OWN = "own:"
        private const val ACCOUNT = "account:"
        private const val SHUFFLE = "shuffle|"
        private const val SONG = "song|"
        /** Nobody scrolls further in a car, and a longer list takes long to hand over. */
        const val MOST = 300

        private fun plain(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }
}

/** The car's lists from what Music has open. */
internal object OpenMusic : CarMusic {
    override fun recent() = MusicLibrary.recents.value.map { it.toSong() }.filterNot { it.isEpisode }

    override fun liked(): List<Song> {
        val liked = MusicLibrary.liked.value.map { it.toSong() }
        val saved = MusicAccountRepository.savedLibrary()?.liked.orEmpty()
        val account = MusicAccountRepository.likedSongs.value.ifEmpty { saved }
        val sense = senseOf(liked, account, MusicAccountTaste.taste.value, emptyList())
        return mergeLiked(liked, account.filterNot(sense::isVideo), emptySet(), spotifyLikes(MusicLibrary.playlists.value).map { it.toSong() }).map { it.song }
    }

    override fun downloaded() = (MusicDownloads.state.value.completed.map { it.song } + MusicDownloads.shareableSongs()).filterNot { it.isEpisode }
    override fun ownPlaylists() = MusicLibrary.playlists.value
    override fun accountPlaylists() = MusicAccountRepository.savedLibrary()?.playlists.orEmpty()
    override suspend fun accountSongs(id: String) = MusicAccountRepository.playlistSongs(id).getOrNull().orEmpty()
    override suspend fun search(words: String) =
        com.music.bitchord.data.YtMusicRepository.search(words, com.music.bitchord.data.model.SearchFilter.SONGS).getOrNull().orEmpty().mapNotNull {
            when (it) {
                is com.music.bitchord.data.model.SearchResult.Track -> it.song
                is com.music.bitchord.data.model.SearchResult.TopTrack -> it.song
                is com.music.bitchord.data.model.SearchResult.Browse -> null
            }
        }
}
