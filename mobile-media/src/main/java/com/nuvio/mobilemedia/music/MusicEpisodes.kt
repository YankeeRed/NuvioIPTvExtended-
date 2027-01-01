/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** How far a podcast episode was listened to or watched. [watched]: last on as a video. */
@Serializable
internal data class EpisodePlace(val song: StoredSong, val positionMs: Long, val durationMs: Long, val at: Long, val done: Boolean = false, val watched: Boolean = false) {
    val fraction: Float get() = if (done) 1f else if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val leftMs: Long get() = (durationMs - positionMs).coerceAtLeast(0L)
}

/** The place in an episode after [positionMs]; null when nothing worth keeping was played yet. */
internal fun placeIn(song: StoredSong, positionMs: Long, durationMs: Long, now: Long): EpisodePlace? {
    // The last minute or two are thanks and adverts.
    val end = if (durationMs > 0L) durationMs - minOf(90_000L, durationMs / 20) else Long.MAX_VALUE
    return when {
        positionMs >= end -> EpisodePlace(song, 0L, durationMs, now, done = true)
        positionMs < 5_000L -> null
        else -> EpisodePlace(song, positionMs, durationMs.coerceAtLeast(0L), now)
    }
}

/** Remembers the place in each podcast episode, so it goes on there: as sound or as video. */
internal class MusicEpisodesStore(private val library: MusicRuntime) {
    private val json = Json { ignoreUnknownKeys = true }
    private var prefs: SharedPreferences? = null
    private val _places = MutableStateFlow<Map<String, EpisodePlace>>(emptyMap())
    val places: StateFlow<Map<String, EpisodePlace>> = _places.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(library.name("nuvio_music_episodes"), Context.MODE_PRIVATE)
        prefs = store
        _places.value = runCatching { json.decodeFromString<List<EpisodePlace>>(store.getString(KEY, null) ?: return) }
            .getOrDefault(emptyList()).associateBy { it.song.videoId }
    }

    /** Where [id] goes on; 0 for a new episode and one heard to its end. */
    fun resumeAt(id: String): Long = _places.value[id]?.takeUnless { it.done }?.let { (it.positionMs - 3_000L).coerceAtLeast(0L) } ?: 0L

    @Synchronized
    fun note(song: Song, positionMs: Long, durationMs: Long, now: Long = System.currentTimeMillis(), watched: Boolean = false) {
        if (!song.isEpisode || library.removed) return
        val place = placeIn(song.toStoredSong().copy(localUri = null, localPath = null), positionMs, durationMs, now)?.copy(watched = watched) ?: return
        keep(_places.value + (song.videoId to place))
    }

    @Synchronized
    fun finished(song: Song, durationMs: Long) {
        if (song.isEpisode) note(song, durationMs.coerceAtLeast(1L), durationMs.coerceAtLeast(1L))
    }

    /** Marks an episode as heard, or as new again. */
    @Synchronized
    fun mark(song: Song, heard: Boolean, now: Long = System.currentTimeMillis()) =
        keep(if (heard) _places.value + (song.videoId to EpisodePlace(song.toStoredSong(), 0L, 0L, now, done = true)) else _places.value - song.videoId)

    internal fun saved(): List<EpisodePlace> = _places.value.values.sortedByDescending { it.at }

    /** Adds what a backup knows; the newer place of an episode counts. */
    @Synchronized
    internal fun add(saved: List<EpisodePlace>): Boolean {
        val next = _places.value.toMutableMap()
        saved.forEach { if ((next[it.song.videoId]?.at ?: -1L) < it.at) next[it.song.videoId] = it }
        if (next == _places.value) return false
        keep(next)
        return true
    }

    private fun keep(next: Map<String, EpisodePlace>) {
        _places.value = if (next.size <= MAX) next else next.values.sortedByDescending { it.at }.take(MAX).associateBy { it.song.videoId }
        prefs?.edit()?.putString(KEY, json.encodeToString(saved()))?.apply()
    }

    private companion object {
        const val KEY = "places"
        const val MAX = 400
    }
}

/** The places [profile] has, read without starting Music. */
internal fun savedEpisodes(context: Context, profile: Int): Map<String, EpisodePlace> {
    val text = context.getSharedPreferences("nuvio_music_episodes_p$profile", Context.MODE_PRIVATE).getString("places", null) ?: return emptyMap()
    return runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<List<EpisodePlace>>(text) }.getOrDefault(emptyList()).associateBy { it.song.videoId }
}

/** The episodes that were begun and not finished, the last one first. */
internal fun Map<String, EpisodePlace>.unfinished(): List<EpisodePlace> = values.filter { !it.done }.sortedByDescending { it.at }
