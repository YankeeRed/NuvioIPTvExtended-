/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.nuvio.mobilemedia.music.MusicEpisodes
import com.nuvio.mobilemedia.music.MusicPlayer
import com.nuvio.mobilemedia.music.MusicRuntime
import com.nuvio.mobilemedia.music.savedEpisodes
import com.nuvio.mobilemedia.music.unfinished
import com.nuvio.mobilemedia.youtube.YouTubeProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A podcast episode or video that was begun and not finished, for the app's Home. */
data class UnfinishedMedia(
    val id: String, val title: String, val maker: String?, val picture: String?, val positionMs: Long, val durationMs: Long, val at: Long, val podcast: Boolean,
)

/** Reads what [profile] left unfinished, the last one first, without starting Music or Free-Tube. */
suspend fun MobileMedia.unfinished(context: Context, profile: Int, music: Boolean, videos: Boolean): List<UnfinishedMedia> = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    // An episode that was watched is a video to the one who watched it, and Home has only what is listened to.
    val podcasts = if (!music) emptyList() else savedEpisodes(app, profile).unfinished().filter { !it.watched }.take(MOST).map {
        UnfinishedMedia(it.song.videoId, it.song.title, it.song.artist.takeIf(String::isNotBlank), it.song.thumbnailUrl, it.positionMs, it.durationMs, it.at, podcast = true)
    }
    val begun = if (!videos) emptyList() else YouTubeProgress.unfinished(app, profile).take(MOST).map {
        UnfinishedMedia(it.videoId, it.title, it.channel?.takeIf(String::isNotBlank), it.posterOrStill, it.positionMs, it.durationMs, it.lastWatched, podcast = false)
    }
    // A podcast watched as a video is known to both.
    (podcasts + begun).sortedByDescending { it.at }.distinctBy { it.id }
}

/** Goes on with a podcast episode where it was left. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
suspend fun MobileMedia.playEpisode(context: Context, profile: Int, id: String): Boolean {
    if (!ensureMusic(context.applicationContext, profile)) return false
    val song = MusicEpisodes.places.value[id]?.song?.toSong() ?: return false
    MusicPlayer.playQueue(listOf(song))
    return true
}

/** Takes it off Home. The place in it is forgotten too. */
suspend fun MobileMedia.forgetUnfinished(context: Context, profile: Int, id: String) {
    val app = context.applicationContext
    withContext(Dispatchers.IO) { YouTubeProgress.forget(app, profile, id) }
    if (withContext(Dispatchers.IO) { id in savedEpisodes(app, profile) } && ensureMusic(app, profile)) {
        MusicEpisodes.places.value[id]?.let { MusicEpisodes.mark(it.song.toSong(), heard = false) }
    }
}

/** Whether a song or podcast is playing right now. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun musicIsOn(): Boolean {
    val live = MusicRuntime.live.collectAsState().value ?: return false
    return live.musicPlayer.state.collectAsState().value.isPlaying
}

private const val MOST = 12
