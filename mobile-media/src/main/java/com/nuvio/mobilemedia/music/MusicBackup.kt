/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import com.nuvio.mobilemedia.music.MusicFilters.isYouTubeTrack
import com.nuvio.mobilemedia.youtube.AccountScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What Music keeps on the phone only: hearts given here, playlists, follows and recently played. */
@Serializable
internal data class SavedMusicLibrary(
    val liked: List<StoredSong> = emptyList(),
    val recents: List<StoredSong> = emptyList(),
    val playlists: List<StoredPlaylist> = emptyList(),
    val albums: List<SavedLibraryItem> = emptyList(),
    val artists: List<SavedLibraryItem> = emptyList(),
    val shows: List<SavedLibraryItem> = emptyList(),
    val disliked: List<StoredSong> = emptyList(),
)

@Serializable
internal data class MusicBackup(
    val library: SavedMusicLibrary = SavedMusicLibrary(),
    val listening: MusicListeningPayload = MusicListeningPayload(),
    val plays: List<MusicPlay> = emptyList(),
    val episodes: List<EpisodePlace> = emptyList(),
)

/** What is here comes first; a playlist in both gets the songs it misses. */
internal fun SavedMusicLibrary.plus(saved: SavedMusicLibrary) = SavedMusicLibrary(
    // What this phone says about a song counts more than what the backup says.
    liked = (liked + saved.liked.filter { song -> disliked.none { it.videoId == song.videoId } }).distinctBy { it.videoId },
    disliked = (disliked + saved.disliked.filter { song -> liked.none { it.videoId == song.videoId } }).distinctBy { it.videoId },
    recents = (recents + saved.recents).distinctBy { it.videoId },
    playlists = playlists.map { own ->
        val same = saved.playlists.firstOrNull { it.id == own.id } ?: return@map own
        own.copy(songs = (own.songs + same.songs).distinctBy { it.videoId })
    } + saved.playlists.filter { other -> playlists.none { it.id == other.id } },
    albums = (albums + saved.albums).distinctBy { it.browseId },
    artists = (artists + saved.artists).distinctBy { it.browseId },
    shows = (shows + saved.shows).distinctBy { it.browseId },
)

/** Songs that are files on the phone the backup came from can't be played anywhere else; those of the Internet Archive and Jamendo can. */
internal fun SavedMusicLibrary.withoutLocalFiles(): SavedMusicLibrary {
    fun List<StoredSong>.online() = filter { it.toSong().run { isYouTubeTrack() || isFree() } }.map { it.copy(localPath = null) }
    return copy(liked = liked.online(), disliked = disliked.online(), recents = recents.online(), playlists = playlists.map { it.copy(songs = it.songs.online()) })
}

/** Reads and adds to a profile's music, whether Music is open or not. */
internal object MusicBackups {
    private val json = Json { ignoreUnknownKeys = true }

    /** Null when there is nothing to keep. */
    suspend fun read(app: Context, profile: Int): String? {
        val music = open(app, profile)
        val backup = MusicBackup(music.musicLibrary.saved().withoutLocalFiles(), music.musicListeningStore.saved(),
            music.musicPlays.saved().filter { it.uri == null && it.path == null }, music.musicEpisodes.saved())
        return if (backup == MusicBackup()) null else json.encodeToString(backup)
    }

    suspend fun restore(app: Context, profile: Int, text: String): Boolean {
        val backup = json.decodeFromString<MusicBackup>(text)
        val music = open(app, profile)
        val library = music.musicLibrary.add(backup.library)
        val listening = music.musicListeningStore.add(backup.listening)
        val plays = music.musicPlays.add(backup.plays)
        val episodes = music.musicEpisodes.add(backup.episodes)
        return library || listening || plays || episodes
    }

    /** The open session, so its pages show what was added; or one just for this, which is never made the current one. */
    private fun open(app: Context, profile: Int): MusicRuntime =
        (MusicRuntime.current?.takeIf { it.profile == profile } ?: MusicRuntime(profile, AccountScope(Any()))).also {
            it.musicLibrary.init(app)
            it.musicListeningStore.init(app)
            it.musicPlays.init(app)
            it.musicEpisodes.init(app)
        }
}
