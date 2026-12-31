/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.os.Bundle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.ListenableFuture
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** What the listener thinks of a song. */
internal enum class SongRating { NONE, LIKED, DISLIKED }

/** The disliked entries that are [song], in whichever version they were disliked. */
internal fun List<StoredSong>.versionsOf(song: Song): List<StoredSong> = if (isEmpty()) this else sameSongKey(song.title, song.artist).let { key ->
    filter { it.videoId == song.videoId || (key.isNotEmpty() && sameSongKey(it.title, it.artist) == key) }
}

/** Disliked songs count also when they are met as a video or in another upload. */
internal class Dislikes(songs: List<StoredSong>) {
    private val ids = songs.mapTo(HashSet()) { it.videoId }
    private val keys = songs.mapTo(HashSet()) { sameSongKey(it.title, it.artist) }.apply { remove("") }

    operator fun contains(song: Song): Boolean = ids.isNotEmpty() && (song.videoId in ids || sameSongKey(song.title, song.artist) in keys)
}

/**
 * The thumb down: tells YouTube too, and takes away a like. A second time takes it back. Returns true when the song is
 * disliked now; the caller then goes on to the next one.
 */
internal fun toggleDislike(song: Song, scope: CoroutineScope): Boolean {
    if (song.videoId.isBlank() || song.isEpisode) return false
    val before = MusicLibrary.disliked.value.versionsOf(song)
    if (before.isNotEmpty()) {
        MusicLibrary.takeDislikeBack(before.mapTo(HashSet()) { it.videoId })
        before.map { it.toSong() }.filter { MusicFilters.run { it.isYouTubeTrack() } }.forEach { MusicAccountRepository.syncDislike(it, false) }
        return false
    }
    if (song in currentLikes()) toggleLike(song, scope)
    MusicLibrary.dislike(song)
    if (song.localUri.isNullOrBlank() && MusicFilters.run { song.isYouTubeTrack() }) MusicAccountRepository.syncDislike(song, true)
    return true
}

/** How the song that is on is rated, for the notification and the lock screen. */
internal fun ratingNow(): Flow<SongRating> {
    val song = MusicPlayer.state.map { it.song }.distinctUntilChanged { a, b -> a?.videoId == b?.videoId && a?.title == b?.title }
    val likes = combine(MusicLibrary.liked, MusicAccountRepository.likedSongs, MusicLibrary.playlists) { phone, account, playlists -> Likes(phone, account, spotifyLikes(playlists)) }
    return combine(song, likes, MusicLibrary.disliked) { now, liked, disliked ->
        when {
            now == null || now.isEpisode -> SongRating.NONE
            now in Dislikes(disliked) -> SongRating.DISLIKED
            now in liked -> SongRating.LIKED
            else -> SongRating.NONE
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
}

internal const val COMMAND_LIKE = "com.nuvio.mobilemedia.music.LIKE"
internal const val COMMAND_DISLIKE = "com.nuvio.mobilemedia.music.DISLIKE"
private val likeCommand = SessionCommand(COMMAND_LIKE, Bundle.EMPTY)
private val dislikeCommand = SessionCommand(COMMAND_DISLIKE, Bundle.EMPTY)

/** The two buttons beside Previous, Play and Next. An episode has none. */
@UnstableApi
internal fun ratingButtons(context: Context, rating: SongRating, episode: Boolean): List<CommandButton> = if (episode) emptyList() else listOf(
    CommandButton.Builder(if (rating == SongRating.DISLIKED) CommandButton.ICON_THUMB_DOWN_FILLED else CommandButton.ICON_THUMB_DOWN_UNFILLED)
        .setDisplayName(context.getString(if (rating == SongRating.DISLIKED) R.string.music_disliked else R.string.touch_youtube_ui_dislike))
        .setSessionCommand(dislikeCommand).setSlots(CommandButton.SLOT_OVERFLOW).build(),
    CommandButton.Builder(if (rating == SongRating.LIKED) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
        .setDisplayName(context.getString(if (rating == SongRating.LIKED) R.string.touch_youtube_ui_liked else R.string.touch_music_ui_like))
        .setSessionCommand(likeCommand).setSlots(CommandButton.SLOT_OVERFLOW).build(),
)

/** Lets the phone's own controls use the two buttons. */
@UnstableApi
internal fun withRatings(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
    val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
    if (session.isMediaNotificationController(controller) || controller.isTrusted) {
        result.setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(likeCommand).add(dislikeCommand).build())
    }
    return result.build()
}

/**
 * Since Android 13 the media controls take their buttons from the session, and Media3 only hands them over while a
 * controller marked as the notification's is connected. Its own service does that by itself; ours is a plain one.
 */
@UnstableApi
internal fun notificationController(context: Context, session: MediaSession): ListenableFuture<MediaController> =
    MediaController.Builder(context, session.token)
        .setConnectionHints(Bundle().apply { putBoolean(MediaController.KEY_MEDIA_NOTIFICATION_CONTROLLER_FLAG, true) })
        .buildAsync()

internal fun done(ok: Boolean) = SessionResult(if (ok) SessionResult.RESULT_SUCCESS else androidx.media3.session.SessionError.ERROR_NOT_SUPPORTED)
