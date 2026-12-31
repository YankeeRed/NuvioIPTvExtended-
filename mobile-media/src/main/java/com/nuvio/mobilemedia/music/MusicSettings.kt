/*
 * Nuvio One by zoga2o3-ops, samde and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicSettings.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Bitrate ceiling applied to the audio track selected from the stream. */
enum class MusicAudioQuality(
    val label: String,
    val detail: String,
    val maxKbps: Int,
    @androidx.annotation.StringRes val labelRes: Int,
) {
    LOW("Low", "~96 kbps · saves data", 96, com.nuvio.mobilemedia.R.string.mopt_low),
    MEDIUM("Medium", "~192 kbps", 192, com.nuvio.mobilemedia.R.string.mopt_medium),
    HIGH("High", "Best available", 320, com.nuvio.mobilemedia.R.string.mopt_high)
}

/** The equalizer curves the music player can apply. */
enum class MusicEqualizerPreset(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    OFF("Off", com.nuvio.mobilemedia.R.string.mopt_off),
    FLAT("Flat", com.nuvio.mobilemedia.R.string.mopt_eq_flat),
    BASS("Bass", com.nuvio.mobilemedia.R.string.mopt_eq_bass),
    VOCAL("Vocal", com.nuvio.mobilemedia.R.string.mopt_eq_vocal),
    ROCK("Rock", com.nuvio.mobilemedia.R.string.mopt_eq_rock)
}

/**
 * The Music section's playback preferences. These are deliberately separate from Nuvio's
 * video-player settings: the music player has its own queue, speed and audio effects.
 */
class MusicSettingsStore internal constructor(profile: Int) {
    private val prefsName = "nuvio_music_settings_p$profile"
    private val KEY_QUALITY = "audio_quality"
    private val KEY_AUTOPLAY = "autoplay"
    private val KEY_SKIP_SILENCE = "skip_silence"
    private val KEY_SPEED = "playback_speed"
    private val KEY_EPISODE_SPEED = "episode_speed"
    private val KEY_FADE = "fade_seconds"
    private val KEY_EVEN_VOLUME = "even_volume"
    private val KEY_FINISH_SONG = "sleep_finish_song"
    private val KEY_EQUALIZER = "equalizer_preset"
    private val KEY_DOWNLOAD_QUALITY = "download_quality"
    private val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private val KEY_PREFER_ADDON_SOURCES = "prefer_addon_sources"
    private val KEY_SONGS_NOT_VIDEOS = "songs_not_videos"
    private val KEY_LYRICS_SHIFT = "lyrics_shift:"

    private var prefs: SharedPreferences? = null

    private val _audioQuality = MutableStateFlow(MusicAudioQuality.HIGH)
    val audioQuality: StateFlow<MusicAudioQuality> = _audioQuality.asStateFlow()

    private val _autoplay = MutableStateFlow(true)
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    /** Podcasts have a speed of their own. */
    private val _episodeSpeed = MutableStateFlow(1.0f)
    val episodeSpeed: StateFlow<Float> = _episodeSpeed.asStateFlow()

    /** 0 = gapless, otherwise the fade-in/fade-out length in seconds. */
    private val _fadeSeconds = MutableStateFlow(0)
    val fadeSeconds: StateFlow<Int> = _fadeSeconds.asStateFlow()

    /** Brings songs to about the same loudness. */
    private val _evenVolume = MutableStateFlow(false)
    val evenVolume: StateFlow<Boolean> = _evenVolume.asStateFlow()

    /** The sleep timer lets the song that is on play to its end. */
    private val _finishSong = MutableStateFlow(true)
    val finishSong: StateFlow<Boolean> = _finishSong.asStateFlow()

    private val _equalizerPreset = MutableStateFlow(MusicEqualizerPreset.OFF)
    val equalizerPreset: StateFlow<MusicEqualizerPreset> = _equalizerPreset.asStateFlow()

    private val _downloadQuality = MutableStateFlow(MusicAudioQuality.HIGH)
    val downloadQuality: StateFlow<MusicAudioQuality> = _downloadQuality.asStateFlow()

    private val _wifiOnlyDownloads = MutableStateFlow(true)
    val wifiOnlyDownloads: StateFlow<Boolean> = _wifiOnlyDownloads.asStateFlow()

    /** Look for a matching addon recording before playing a YouTube track. */
    private val _preferAddonSources = MutableStateFlow(false)
    val preferAddonSources: StateFlow<Boolean> = _preferAddonSources.asStateFlow()

    /** Play the song itself when only its music video was picked or found. */
    private val _songsNotVideos = MutableStateFlow(true)
    val songsNotVideos: StateFlow<Boolean> = _songsNotVideos.asStateFlow()

    /** By song id: how much later (or, below zero, earlier) its lyrics should show, set by hand. */
    private val _lyricsShift = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lyricsShift: StateFlow<Map<String, Long>> = _lyricsShift.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs = store
        _audioQuality.value = runCatching {
            MusicAudioQuality.valueOf(store.getString(KEY_QUALITY, null).orEmpty())
        }.getOrDefault(MusicAudioQuality.HIGH)
        _autoplay.value = store.getBoolean(KEY_AUTOPLAY, true)
        _skipSilence.value = store.getBoolean(KEY_SKIP_SILENCE, false)
        _playbackSpeed.value = store.getFloat(KEY_SPEED, 1.0f).coerceIn(0.5f, 2.0f)
        _episodeSpeed.value = store.getFloat(KEY_EPISODE_SPEED, 1.0f).coerceIn(0.5f, 2.5f)
        _fadeSeconds.value = store.getInt(KEY_FADE, 0).coerceIn(0, 10)
        _evenVolume.value = store.getBoolean(KEY_EVEN_VOLUME, false)
        _finishSong.value = store.getBoolean(KEY_FINISH_SONG, true)
        _equalizerPreset.value = runCatching {
            MusicEqualizerPreset.valueOf(store.getString(KEY_EQUALIZER, null).orEmpty())
        }.getOrDefault(MusicEqualizerPreset.OFF)
        _downloadQuality.value = runCatching {
            MusicAudioQuality.valueOf(store.getString(KEY_DOWNLOAD_QUALITY, null).orEmpty())
        }.getOrDefault(MusicAudioQuality.HIGH)
        _wifiOnlyDownloads.value = store.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
        _preferAddonSources.value = store.getBoolean(KEY_PREFER_ADDON_SOURCES, false)
        _songsNotVideos.value = store.getBoolean(KEY_SONGS_NOT_VIDEOS, true)
        _lyricsShift.value = store.all.filterKeys { it.startsWith(KEY_LYRICS_SHIFT) }
            .mapNotNull { (key, value) -> (value as? Long)?.let { key.removePrefix(KEY_LYRICS_SHIFT) to it } }.toMap()
    }

    fun setAudioQuality(value: MusicAudioQuality) {
        _audioQuality.value = value
        edit { putString(KEY_QUALITY, value.name) }
    }

    fun setAutoplay(value: Boolean) {
        _autoplay.value = value
        edit { putBoolean(KEY_AUTOPLAY, value) }
    }

    fun setSkipSilence(value: Boolean) {
        _skipSilence.value = value
        edit { putBoolean(KEY_SKIP_SILENCE, value) }
    }

    fun setPlaybackSpeed(value: Float) {
        val safe = value.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = safe
        edit { putFloat(KEY_SPEED, safe) }
    }

    fun setEpisodeSpeed(value: Float) {
        val safe = value.coerceIn(0.5f, 2.5f)
        _episodeSpeed.value = safe
        edit { putFloat(KEY_EPISODE_SPEED, safe) }
    }

    fun setFadeSeconds(value: Int) {
        val safe = value.coerceIn(0, 10)
        _fadeSeconds.value = safe
        edit { putInt(KEY_FADE, safe) }
    }

    fun setEvenVolume(value: Boolean) {
        _evenVolume.value = value
        edit { putBoolean(KEY_EVEN_VOLUME, value) }
    }

    fun setFinishSong(value: Boolean) {
        _finishSong.value = value
        edit { putBoolean(KEY_FINISH_SONG, value) }
    }

    fun setEqualizerPreset(value: MusicEqualizerPreset) {
        _equalizerPreset.value = value
        edit { putString(KEY_EQUALIZER, value.name) }
    }

    fun setDownloadQuality(value: MusicAudioQuality) {
        _downloadQuality.value = value
        edit { putString(KEY_DOWNLOAD_QUALITY, value.name) }
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        _wifiOnlyDownloads.value = value
        edit { putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value) }
    }

    fun setSongsNotVideos(value: Boolean) {
        _songsNotVideos.value = value
        edit { putBoolean(KEY_SONGS_NOT_VIDEOS, value) }
    }

    fun setLyricsShift(videoId: String, ms: Long) {
        if (videoId.isBlank()) return
        val safe = ms.coerceIn(-60_000L, 60_000L)
        _lyricsShift.value = if (safe == 0L) _lyricsShift.value - videoId else _lyricsShift.value + (videoId to safe)
        edit { if (safe == 0L) remove(KEY_LYRICS_SHIFT + videoId) else putLong(KEY_LYRICS_SHIFT + videoId, safe) }
    }

    fun setPreferAddonSources(value: Boolean) {
        _preferAddonSources.value = value
        edit { putBoolean(KEY_PREFER_ADDON_SOURCES, value) }
    }


    private inline fun edit(block: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs?.edit() ?: return
        editor.block()
        editor.apply()
    }
}
