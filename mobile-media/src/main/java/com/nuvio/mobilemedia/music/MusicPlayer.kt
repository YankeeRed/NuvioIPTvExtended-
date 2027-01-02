/*
 * Nuvio One by zoga2o3-ops, samde and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicPlayer.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.YtMusicRepository
import com.nuvio.mobilemedia.R
import com.nuvio.mobilemedia.youtube.HttpStreamRecovery
import com.nuvio.mobilemedia.youtube.mediaHttpStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Music section's player: one audio-only ExoPlayer owned by [MusicPlaybackService] and
 * observed directly by the music screens.
 *
 * The queue is kept here rather than in ExoPlayer because each track's stream URL has to be
 * resolved first. The player holds one item at a time and the queue decides what comes next.
 */
enum class RepeatMode { OFF, ALL, ONE }

/** Result of adding a song to the queue from outside the Music screens. */
enum class QueueAddResult { ADDED, STARTED, ALREADY_QUEUED, INVALID }

@UnstableApi
class MusicPlayerStore internal constructor(private val library: MusicRuntime) {
    data class State(
        val song: Song? = null,
        val queue: List<Song> = emptyList(),
        val index: Int = -1,
        val isPlaying: Boolean = false,
        val isBuffering: Boolean = false,
        /** Where the current stream came from: YouTube, an addon name, WebDAV, Navidrome, a download. */
        val playbackSource: String? = null,
        val audioCodec: String? = null,
        val audioSampleRateHz: Int? = null,
        val audioChannelCount: Int? = null,
        val audioBitrate: Int? = null,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val repeatMode: RepeatMode = RepeatMode.OFF,
        val shuffle: Boolean = false,
        val error: String? = null,
        val sleepTimerMinutes: Int? = null,
        val sleepTimerRemainingMs: Long? = null,
        /** The music stops when the song that is on ends. */
        val sleepAfterSong: Boolean = false,
        val videoAvailable: Boolean = false,
        val videoLoading: Boolean = false,
        val videoSong: Song? = null
    ) {
        val upNext: List<Song>
            get() = if (queue.isEmpty() || index < 0) emptyList()
            else queue.drop(index + 1).take(40)
    }

    private val scope = CoroutineScope(SupervisorJob(library.job) + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var appContext: Context? = null
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var controls: ListenableFuture<MediaController>? = null
    private var ratingJob: Job? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var resolutionJob: Job? = null
    private var recovery = HttpStreamRecovery("Music")
    private var onlineTrack: ResolvedMusicStream? = null
    private var prefetchJob: Job? = null
    private var videoJob: Job? = null
    private var tickerJob: Job? = null
    private var fadeJob: Job? = null
    private var fadeOutStarted = false
    private var evenVolume: EvenVolume = EvenVolume(null) { false }
    /** Makes the player for the end of the song that is on: its volume in dB and where it starts. */
    private var tail: ((Float, Long) -> ExoPlayer)? = null
    private var ending: Ending? = null
    @Volatile private var fastProgress = false
    private var listenVideoId: String? = null
    private var listenPlayedMs = 0L
    private var listenRecorded = false
    private var lastListenTickMs = 0L
    private var sleepTimerEndsAt: Long? = null
    /** The queue before shuffle; used to restore the original order. */
    private var originalQueue: List<Song> = emptyList()
    /** Counts the lists started, so songs looked up for one aren't added to the next. */
    private var queueGeneration = 0
    private var topUpJob: Job? = null
    private var resolvedVideoSong: Song? = null
    private var videoPreparedFor: String? = null

    /** Playhead to restore when the persisted queue is started again. */
    private var resumeVideoId: String? = null
    private var resumePositionMs: Long = 0L
    /** Prepare the next track without starting audio (used while its music video is open). */
    private var startPaused = false
    /** The song played from one's own server in place of YouTube. */
    private var ownPlaying: String? = null

    /** Songs in a row that couldn't be played; a song that plays for a moment sets it back. */
    private var failures = 0
    /** Tries to pick the current song up again after the connection dropped. */
    private var connectionTries = 0
    /** The song whose kept link was already looked up again after YouTube refused it at the start. */
    private var relookedUp: String? = null
    /** Keeps the phone awake between two songs, when the player itself holds nothing (screen off). */
    private var gapLock: android.os.PowerManager.WakeLock? = null

    /** Headers for the track currently being resolved, read when each data source is opened. */
    @Volatile
    private var currentHeaders: Map<String, String> = emptyMap()

    val mediaSession: MediaSession? get() = session
    val isPlayingNow: Boolean get() = player?.isPlaying == true

    /** Lyrics and the seek bar run at 5 Hz while the player screen is open. */
    fun setFastProgress(enabled: Boolean) {
        fastProgress = enabled
    }

    /** Safe to call from the service and from the screens; only builds the player once. */
    @Synchronized
    fun init(context: Context) {
        if (player != null) return
        val app = context.applicationContext
        appContext = app
        MusicLibrary.init(app)
        MusicListeningStore.init(app)
        MusicPlays.init(app)
        MusicEpisodes.init(app)
        MusicStreamResolver.init(app)
        MusicSettings.init(app)
        MusicDownloads.init(app)
        MusicWebDav.init(app)
        MusicScrobbler.init(app)
        MusicAddonRegistry.init(app)
        MusicNavidrome.init(app)
        MusicNavidromeSync.init(app)
        InternetArchive.init(app)
        restoreQueue(app)

        val selector = DefaultTrackSelector(app).apply {
            setParameters(
                buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setMaxAudioBitrate(MusicSettings.audioQuality.value.maxKbps * 1000)
            )
        }
        trackSelector = selector

        val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioSessionId = audioManager.generateAudioSessionId()

        val httpFactory = OkHttpDataSource.Factory(
            okhttp3.OkHttpClient.Builder().dns(com.nuvio.mobilemedia.core.network.IPv4FirstDns()).build()
        ).apply {
            setUserAgent(
                "Mozilla/5.0 (Linux; Android 13; Android TV) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
            )
            setTransferListener(com.nuvio.mobilemedia.MediaDataListener(com.nuvio.mobilemedia.MediaData.MUSIC))
        }
        // Every data source reads the current track's headers, since they change from one
        // YouTube client fallback to the next.
        val headerAwareFactory = object : DataSource.Factory {
            override fun createDataSource(): DataSource {
                val dataSource = httpFactory.createDataSource()
                val headers = currentHeaders
                if (dataSource is HttpDataSource) {
                    headers.forEach { (name, value) ->
                        dataSource.setRequestProperty(name, value)
                    }
                }
                return dataSource
            }
        }

        evenVolume = EvenVolume(SongLevels.open(app)) { MusicSettings.evenVolume.value }
        val exoPlayer = sound(app, selector, headerAwareFactory, evenVolume, focus = true).apply { addListener(playerListener) }
        tail = { volume, start ->
            // The end of a song that blends into the next one, at the same volume and with the same sound.
            val quality = DefaultTrackSelector(app).apply { trackSelector?.let { setParameters(it.parameters) } }
            sound(app, quality, headerAwareFactory, EvenVolume(null) { true }.apply { startAt(volume) }, focus = false).apply {
                setPlaybackSpeed(exoPlayer.playbackParameters.speed)
                this.volume = 0f
                exoPlayer.currentMediaItem?.let { setMediaItem(it, start) }
                prepare()
            }
        }

        player = exoPlayer
        // The lock screen, headphones and watch ask this player for Next and Previous, which move through our queue.
        val sessionPlayer = MusicSessionPlayer(exoPlayer, onNext = { next() }, onPrevious = { previous() }, onPause = { pause() }, onPlay = {
            when {
                // The song is being looked up already and starts by itself.
                _state.value.isBuffering && resolutionJob?.isActive == true -> true
                exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED -> { toggle(); true }
                else -> false
            }
        })
        session = MediaSession.Builder(app, sessionPlayer)
            .setId("music-" + library.profile)
            .setCallback(mediaSessionCallback)
            .setMediaButtonPreferences(ratingButtons(app, SongRating.NONE, episode = false))
            .build()
            .also { ratedSession(app, it) }
        MusicEqualizer.attach(audioSessionId)
        MusicEqualizer.apply(MusicSettings.equalizerPreset.value)
        ensureTicker()
    }

    /** A player for sound only, on Music's audio session. */
    private fun sound(app: Context, selector: DefaultTrackSelector, source: DataSource.Factory, level: EvenVolume, focus: Boolean): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(level)).build()
        }
        return ExoPlayer.Builder(app, renderers)
            .setTrackSelector(selector)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    MusicDownloads.cacheDataSourceFactory(
                        DefaultDataSource.Factory(app) {
                            com.nuvio.mobilemedia.youtube.VideoSource(source.createDataSource(), allowLocalMusic = true)
                        }
                    )
                )
            )
            .build()
            .apply {
                setAudioSessionId(this@MusicPlayerStore.audioSessionId)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    focus
                )
                setHandleAudioBecomingNoisy(focus)
                setWakeMode(C.WAKE_MODE_NETWORK)
                setSkipSilenceEnabled(MusicSettings.skipSilence.value)
                setPlaybackSpeed(MusicSettings.playbackSpeed.value)
            }
    }

    /** Like and dislike in the phone's media controls, always as the song that is on is rated. */
    private fun ratedSession(app: Context, session: MediaSession) {
        controls = notificationController(app, session)
        ratingJob?.cancel()
        ratingJob = scope.launch {
            combine(ratingNow(), _state.map { it.song?.isEpisode == true }.distinctUntilChanged()) { rating, episode -> ratingButtons(app, rating, episode) }
                .collect { session.setMediaButtonPreferences(it) }
        }
    }

    /** Plays a row the app put together, without the songs of it that were just heard. */
    fun playMix(songs: List<Song>, startIndex: Int = 0) =
        playQueue(Dislikes(MusicLibrary.disliked.value).let { disliked ->
            mixFrom(songs, startIndex, justHeard(MusicPlays.plays.value, System.currentTimeMillis())).filterIndexed { index, song -> index == 0 || song !in disliked }
        })

    /** Plays [songs] from [startIndex]. The list becomes the up-next queue. */
    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        if (player == null) appContext?.let { init(it) }
        val playable = songs.filter { it.videoId.isNotBlank() }.map { it.tidy() }
        if (playable.isEmpty()) return
        resumeVideoId = null
        resumePositionMs = 0L
        queueGeneration++
        topUpJob?.cancel()
        originalQueue = playable
        val safeStart = startIndex.coerceIn(0, playable.lastIndex)
        // Episodes are heard in their order.
        val shuffled = _state.value.shuffle && playable.none { it.isEpisode }
        val queue = if (shuffled) {
            val picked = playable[safeStart]
            listOf(picked) + playable.filterNot { it.videoId == picked.videoId }.shuffled()
        } else {
            playable
        }
        _state.update {
            it.copy(
                queue = queue,
                index = if (shuffled) 0 else safeStart,
                error = null
            )
        }
        playCurrent()
    }

    fun toggle() {
        if (player == null) appContext?.let { init(it) }
        val p = player ?: return
        when {
            p.isPlaying -> { dropEnding(); p.pause() }
            _state.value.isBuffering && (p.playerError != null || resolutionJob?.isActive == true) -> pause()
            p.playerError != null -> {
                // The link that failed is no use again: look the song up fresh.
                _state.value.song?.let { MusicStreamResolver.forget(it.videoId) }
                failures = 0
                resumeVideoId = _state.value.song?.videoId
                resumePositionMs = p.currentPosition.coerceAtLeast(0L)
                playCurrent()
            }
            p.playbackState == Player.STATE_ENDED || p.playbackState == Player.STATE_IDLE || p.mediaItemCount == 0 -> playCurrent()
            else -> { com.nuvio.mobilemedia.MobileMedia.beforeMusic(); p.play() }
        }
    }

    /**
     * Stops audio without throwing away the queue. Canceling an in-flight resolve matters:
     * without it, leaving the app while a track is buffering would still start playback when
     * the stream comes back.
     */
    fun pause() {
        recovery.cancel()
        dropEnding()
        resolutionJob?.cancel()
        prefetchJob?.cancel()
        fadeJob?.cancel()
        fadeOutStarted = false
        stayAwake(false)
        player?.volume = 1f
        noteEpisode()
        player?.pause()
        _state.update { it.copy(isBuffering = false, isPlaying = false) }
        persistQueue()
    }

    fun pauseForVideo() {
        if (_state.value.isPlaying || _state.value.isBuffering) pause()
    }

    /** The song that is on was just disliked: goes on when something comes after it. A paused song stays paused. */
    fun leaveDisliked() {
        val now = _state.value
        val more = now.index < now.queue.lastIndex || (now.repeatMode == RepeatMode.ALL && now.queue.size > 1) ||
            (MusicSettings.autoplay.value && now.song.canSeedRadio())
        if (more && (now.isPlaying || now.isBuffering)) next()
    }

    fun like() { _state.value.song?.takeIf { !it.isEpisode }?.let { toggleLike(it, scope) } }

    fun dislike() { if (_state.value.song?.let { toggleDislike(it, scope) } == true) leaveDisliked() }

    fun next(auto: Boolean = false) {
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (auto) current.song?.let { MusicEpisodes.finished(it, current.durationMs) } else { noteEpisode(); noteSkip() }
        if (auto && current.sleepAfterSong) {
            resetListenTracking()
            player?.pause()
            stayAwake(false)
            _state.update { it.copy(isPlaying = false, positionMs = it.durationMs, sleepAfterSong = false) }
            persistQueue()
            return
        }
        // Repeat-one only applies when the track ends on its own; pressing Next still moves on.
        if (auto && current.repeatMode == RepeatMode.ONE) {
            resetListenTracking()
            player?.seekTo(0)
            player?.play()
            _state.update { it.copy(positionMs = 0L) }
            persistQueue()
            return
        }
        when {
            current.index < current.queue.lastIndex -> {
                _state.update { it.copy(index = it.index + 1) }
                playCurrent()
            }
            current.repeatMode == RepeatMode.ALL -> {
                _state.update { it.copy(index = 0) }
                playCurrent()
            }
            // Next on the last song goes on too, instead of starting the same list again.
            MusicSettings.autoplay.value && current.song.canSeedRadio() -> continueWithRadio(auto)
            auto -> {
                player?.pause()
                _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                persistQueue()
            }
            else -> {
                _state.update { it.copy(index = 0) }
                playCurrent()
            }
        }
    }

    fun previous() {
        val p = player
        if (p != null && p.currentPosition > 3_000L) {
            p.seekTo(0)
            persistQueue()
            return
        }
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (current.index > 0) {
            _state.update { it.copy(index = it.index - 1) }
            playCurrent()
        } else {
            p?.seekTo(0)
        }
    }

    /**
     * Jumps to a track already in the queue. [startPositionMs] is where playback begins;
     * [play] false prepares the track without starting its audio (used while its video plays).
     */
    fun jumpTo(index: Int, startPositionMs: Long = 0L, play: Boolean = true) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val song = current.queue[index]
        val target = startPositionMs.coerceAtLeast(0L)
        // Already prepared: seek in place. This is the video-to-audio hand-back, where
        // re-resolving the stream would leave a gap between the two players.
        val p = player
        if (p != null && index == current.index && current.song?.videoId == song.videoId &&
            current.error == null && p.playerError == null && p.mediaItemCount > 0
        ) {
            runCatching { p.seekTo(target) }
            if (play) {
                if (!p.isPlaying) {
                    p.play()
                    startFadeIn()
                }
            } else if (p.isPlaying) {
                p.pause()
            }
            return
        }
        _state.update { it.copy(index = index) }
        resumeVideoId = song.videoId
        resumePositionMs = target
        startPaused = !play
        playCurrent()
    }

    /** Plays the song of now from one's own server or from YouTube, where it is. */
    internal fun pickOwn(own: Boolean) {
        val now = _state.value
        val song = now.song ?: return
        OwnSongs.pick(song, own)
        startPaused = !now.isPlaying && !now.isBuffering && now.error == null
        replay(now.positionMs)
    }

    private fun replay(positionMs: Long) {
        resumeVideoId = _state.value.song?.videoId
        resumePositionMs = positionMs.coerceAtLeast(0L)
        // A look-up cancels the work it runs in, so it starts on its own.
        scope.launch { playCurrent() }
    }

    /** Plays [song], another recording or form of the one playing, in its place in the queue. */
    /** A free song that is saved plays from its file, unless another form of it was picked. */
    private fun savedFree(song: Song): Boolean {
        if (!song.isFree()) return false
        val file = MusicDownloads.songFiles.finished(song.videoId) ?: return false
        val picked = if (song.fromArchive()) InternetArchive.picked(song) else JamendoMusic.picked(song)
        return picked == null || picked.ending == file.extension
    }

    internal fun switchVersion(song: Song, startPositionMs: Long = 0L) {
        val now = _state.value
        val old = now.queue.getOrNull(now.index) ?: return
        _state.update { it.copy(song = song, queue = it.queue.toMutableList().apply { set(now.index, song) }) }
        originalQueue = originalQueue.map { if (it.videoId == old.videoId) song else it }
        resumeVideoId = song.videoId
        resumePositionMs = startPositionMs.coerceAtLeast(0L)
        startPaused = !now.isPlaying && !now.isBuffering && now.error == null
        playCurrent()
    }

    /** Select a video queue entry without also resolving its audio stream (Nuvio One M). */
    internal fun selectPaused(index: Int) {
        val song = _state.value.queue.getOrNull(index) ?: return
        pause()
        videoJob?.cancel()
        resolvedVideoSong = null
        videoPreparedFor = null
        // A return to audio must not seek in the previous track.
        player?.clearMediaItems()
        _state.update {
            it.copy(
                index = index, song = song, positionMs = 0L, durationMs = song.durationMillis(),
                error = null, videoAvailable = false, videoLoading = false, videoSong = null,
                playbackSource = null, audioCodec = null, audioSampleRateHz = null,
                audioChannelCount = null, audioBitrate = null
            )
        }
        persistQueue()
    }

    /** Maps a moment in [videoId] back to the current audio track for a seamless switch. */
    fun audioPositionForVideo(videoId: String, videoPositionMs: Long): Long {
        val audio = _state.value.song ?: return videoPositionMs.coerceAtLeast(0L)
        if (videoId == audio.videoId) return videoPositionMs.coerceAtLeast(0L)
        val map = YtMusicRepository.versionTimeMap(videoId, audio.videoId)
            ?: return videoPositionMs.coerceAtLeast(0L)
        return map.map(videoPositionMs.coerceAtLeast(0L))
    }

    /**
     * Appends a song to the shared queue, starting playback when nothing is queued yet.
     * Used by Party Mode, where additions arrive from phones rather than the TV screen.
     */
    fun enqueue(song: Song): QueueAddResult {
        if (song.videoId.isBlank()) return QueueAddResult.INVALID
        if (player == null) appContext?.let { init(it) }
        val current = _state.value
        if (current.queue.any { it.videoId == song.videoId }) {
            return QueueAddResult.ALREADY_QUEUED
        }
        if (current.queue.isEmpty() || current.index !in current.queue.indices) {
            playQueue(listOf(song))
            return QueueAddResult.STARTED
        }
        val queue = current.queue + song
        _state.update { it.copy(queue = queue) }
        originalQueue = if (originalQueue.isEmpty()) queue else originalQueue + song
        persistQueue()
        return QueueAddResult.ADDED
    }

    /** Puts [song] right after the one playing (moving it there when it's already coming up). */
    fun playNext(song: Song): QueueAddResult {
        if (song.videoId.isBlank()) return QueueAddResult.INVALID
        if (player == null) appContext?.let { init(it) }
        val current = _state.value
        if (current.queue.isEmpty() || current.index !in current.queue.indices) {
            playQueue(listOf(song))
            return QueueAddResult.STARTED
        }
        if (current.queue[current.index].videoId == song.videoId) return QueueAddResult.ALREADY_QUEUED
        val (queue, index) = queueWithNext(current.queue, current.index, song)
        _state.update { it.copy(queue = queue, index = index) }
        val at = originalQueue.indexOfFirst { it.videoId == queue[index].videoId }
        originalQueue = if (current.shuffle && at >= 0) queueWithNext(originalQueue, at, song).first else queue
        prefetchNext()
        persistQueue()
        return QueueAddResult.ADDED
    }

    /** Moves a coming-up song to another place after the one playing. */
    fun moveUpcoming(from: Int, to: Int) {
        val current = _state.value
        val queue = queueWithMove(current.queue, current.index, from, to) ?: return
        _state.update { it.copy(queue = queue) }
        if (!current.shuffle) originalQueue = queue
        prefetchNext()
        persistQueue()
    }

    /** Removes an upcoming track; the playing track cannot be removed this way. */
    fun removeUpcoming(videoId: String): Boolean {
        val current = _state.value
        val at = current.queue.indexOfFirst { it.videoId == videoId }
        if (at < 0 || at == current.index) return false
        val queue = current.queue.toMutableList().apply { removeAt(at) }
        val newIndex = if (at < current.index) current.index - 1 else current.index
        _state.update { it.copy(queue = queue, index = newIndex) }
        originalQueue = originalQueue.filterNot { it.videoId == videoId }
        persistQueue()
        return true
    }

    /** Drops everything after the current track, keeping playback untouched. */
    fun clearUpcoming() {
        val current = _state.value
        val song = current.queue.getOrNull(current.index) ?: return
        queueGeneration++
        topUpJob?.cancel()
        _state.update { it.copy(queue = listOf(song), index = 0) }
        originalQueue = listOf(song)
        persistQueue()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        persistQueue()
    }

    fun setRepeatMode(mode: RepeatMode) {
        _state.update { it.copy(repeatMode = mode) }
        persistQueue()
    }

    /** Off -> all -> one -> off, for the single remote button. */
    fun cycleRepeat() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        persistQueue()
    }

    /**
     * Shuffles the rest of the queue while keeping the current track. Turning it off restores
     * the order the queue was started in.
     */
    fun setShuffle(enabled: Boolean) {
        val current = _state.value
        val song = current.song
        if (song == null) {
            _state.update { it.copy(shuffle = enabled) }
            return
        }
        if (enabled == current.shuffle) return
        if (enabled) {
            val source = originalQueue.ifEmpty { current.queue }
            val rest = source.filterNot { it.videoId == song.videoId }.shuffled()
            _state.update {
                it.copy(shuffle = true, queue = listOf(song) + rest, index = 0)
            }
        } else {
            val restored = originalQueue.ifEmpty { current.queue }
            val at = restored.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0)
            _state.update {
                it.copy(shuffle = false, queue = restored, index = at)
            }
        }
        prefetchNext()
        persistQueue()
    }

    fun setAudioQuality(quality: MusicAudioQuality) {
        MusicSettings.setAudioQuality(quality)
        applyAudioQuality(quality)
    }

    fun setAutoplay(enabled: Boolean) {
        MusicSettings.setAutoplay(enabled)
    }

    fun setSkipSilence(enabled: Boolean) {
        MusicSettings.setSkipSilence(enabled)
        player?.setSkipSilenceEnabled(enabled)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.0f)
        MusicSettings.setPlaybackSpeed(safe)
        applySpeed()
    }

    fun setEpisodeSpeed(speed: Float) {
        MusicSettings.setEpisodeSpeed(speed)
        applySpeed()
    }

    private fun applySpeed() {
        player?.setPlaybackSpeed(if (_state.value.song?.isEpisode == true) MusicSettings.episodeSpeed.value else MusicSettings.playbackSpeed.value)
    }

    /** Keeps the place in the podcast episode that is on. */
    private fun noteEpisode() {
        val song = _state.value.song?.takeIf { it.isEpisode } ?: return
        val p = player ?: return
        if (p.mediaItemCount > 0 && p.currentMediaItem?.mediaId == song.videoId) MusicEpisodes.note(song, p.currentPosition, p.duration)
    }

    fun setFadeSeconds(seconds: Int) {
        MusicSettings.setFadeSeconds(seconds)
        dropEnding()
        fadeJob?.cancel()
        fadeOutStarted = false
        player?.volume = 1f
    }

    fun setEqualizerPreset(preset: MusicEqualizerPreset) {
        MusicSettings.setEqualizerPreset(preset)
        MusicEqualizer.apply(preset)
    }

    /** [minutes] null or zero clears the timer; otherwise playback pauses when it expires. */
    fun setSleepTimer(minutes: Int?) {
        if (minutes == null || minutes <= 0) {
            sleepTimerEndsAt = null
            _state.update {
                it.copy(sleepTimerMinutes = null, sleepTimerRemainingMs = null, sleepAfterSong = false)
            }
        } else {
            sleepTimerEndsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
            _state.update {
                it.copy(
                    sleepTimerMinutes = minutes,
                    sleepTimerRemainingMs = minutes * 60_000L,
                    sleepAfterSong = false
                )
            }
        }
    }

    /** Stops the music when the song that is on ends. */
    fun sleepAfterSong() {
        sleepTimerEndsAt = null
        dropEnding()
        _state.update { it.copy(sleepTimerMinutes = null, sleepTimerRemainingMs = null, sleepAfterSong = true) }
    }

    fun startRadio(seed: Song) {
        if (seed.videoId.isBlank() || MusicAddonRegistry.isAddonTrack(seed.videoId)) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                YtMusicRepository.radio(seed.videoId)
            }
            result.fold(
                onSuccess = { songs ->
                    if (songs.isEmpty()) {
                        _state.update { it.copy(error = appContext?.getString(R.string.music_player_no_radio) ?: "No radio tracks were found.") }
                    } else {
                        val disliked = Dislikes(MusicLibrary.disliked.value)
                        playQueue(songs.filterIndexed { index, song -> index == 0 || song !in disliked }, 0)
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(error = error.message ?: appContext?.getString(R.string.music_player_radio_failed) ?: "Couldn't start the radio.")
                    }
                }
            )
        }
    }

    private fun Song?.canSeedRadio(): Boolean =
        this != null && !isEpisode && localUri == null && videoId.isNotBlank() && !MusicAddonRegistry.isAddonTrack(videoId)

    /**
     * Songs to go on with after the queue: like its last song, like another one of it and like something enjoyed
     * before, so it doesn't circle around one song.
     */
    private suspend fun songsAfterQueue(): List<Song> = withContext(Dispatchers.Default) {
        val queue = _state.value.queue
        val now = System.currentTimeMillis()
        val log = MusicPlays.plays.value
        val taste = ListenTaste(log, now, MusicLibrary.disliked.value)
        val other = queue.dropLast(1).filter { it.canSeedRadio() }.randomOrNull()
        val enjoyed = log.filter { !it.skipped }.takeLast(300).map { it.toSong() }
            .filter { it.canSeedRadio() && !taste.isUnwanted(it) }.randomOrNull()
        val seeds = listOfNotNull(queue.lastOrNull { it.canSeedRadio() }, other, enjoyed).distinctBy { it.videoId }
        val radios = seeds.map { seed -> async(Dispatchers.IO) { YtMusicRepository.radio(seed.videoId).getOrNull().orEmpty().filterNot(taste::isDisliked) } }.awaitAll()
        moreSongs(queue, radios, justHeard(log, now).keys, taste::isUnwanted)
    }

    /** Adds songs while the last few of the queue are still to come, so Up next shows what follows. */
    private fun topUpQueue() {
        val state = _state.value
        if (!MusicSettings.autoplay.value || state.repeatMode != RepeatMode.OFF || state.queue.size - 1 - state.index > TOP_UP_AT ||
            state.queue.none { it.canSeedRadio() } || state.queue.lastOrNull()?.isEpisode == true || topUpJob?.isActive == true || !online()
        ) return
        val generation = queueGeneration
        topUpJob = scope.launch {
            val more = songsAfterQueue()
            val now = _state.value
            // Another list was started, or repeat turned on, while looking.
            if (more.isEmpty() || generation != queueGeneration || now.repeatMode != RepeatMode.OFF) return@launch
            val known = now.queue.mapTo(HashSet()) { it.videoId }
            val added = more.filter { it.videoId !in known }
            originalQueue = originalQueue + added
            _state.update { it.copy(queue = it.queue + added) }
            persistQueue()
            prefetchNext()
        }
    }

    /** Autoplay when the queue is over and nothing could be added earlier. Without songs, Next ([auto] false) starts the list again. */
    private fun continueWithRadio(auto: Boolean) {
        topUpJob?.cancel()
        _state.update { it.copy(isBuffering = true) }
        stayAwake(true)
        resolutionJob?.cancel()
        resolutionJob = scope.launch {
            val more = songsAfterQueue()
            if (more.isEmpty()) {
                if (!auto) {
                    _state.update { it.copy(index = 0) }
                    playCurrent()
                    return@launch
                }
                stayAwake(false)
                _state.update {
                    it.copy(isPlaying = false, isBuffering = false, positionMs = it.durationMs,
                        error = appContext?.getString(R.string.music_player_no_radio))
                }
                persistQueue()
                return@launch
            }
            originalQueue = originalQueue + more
            _state.update { it.copy(queue = it.queue + more, index = it.index + 1) }
            playCurrent()
        }
    }

    /** Looks up the official video for the current track once Now Playing is open. */
    fun prepareVideoForCurrentTrack() {
        val song = _state.value.song ?: return
        if (videoPreparedFor == song.videoId) return
        videoJob?.cancel()
        videoPreparedFor = song.videoId
        resolvedVideoSong = null
        _state.update {
            it.copy(videoAvailable = false, videoLoading = false, videoSong = null)
        }
        if (song.localUri != null ||
            song.videoId.startsWith("local:") ||
            song.videoId.startsWith("webdav:") ||
            song.videoId.startsWith("navidrome:") ||
            MusicAddonRegistry.isAddonTrack(song.videoId)
        ) {
            return
        }
        // An episode is its own video: the same upload with its picture.
        if (song.isVideo || song.isEpisode) {
            resolvedVideoSong = song
            _state.update { it.copy(videoAvailable = true, videoSong = song) }
            return
        }
        _state.update { it.copy(videoLoading = true) }
        videoJob = scope.launch {
            val video = withContext(Dispatchers.IO) {
                runCatching { YtMusicRepository.resolveVideo(song) }.getOrNull()
            }
            if (_state.value.song?.videoId != song.videoId) return@launch
            resolvedVideoSong = video
            _state.update {
                it.copy(
                    videoAvailable = video != null,
                    videoLoading = false,
                    videoSong = video
                )
            }
        }
    }

    /** Where to start the video so it lands on the moment the song is at. */
    fun videoStartPositionMs(): Long {
        val current = _state.value
        val song = current.song ?: return 0L
        val video = resolvedVideoSong ?: return current.positionMs
        if (video.videoId == song.videoId) return current.positionMs
        val map = YtMusicRepository.versionTimeMap(song.videoId, video.videoId)
        return map?.map(current.positionMs) ?: current.positionMs
    }

    fun stop() {
        recovery.cancel()
        dropEnding()
        onlineTrack = null
        resolutionJob?.cancel()
        prefetchJob?.cancel()
        videoJob?.cancel()
        fadeJob?.cancel()
        fadeOutStarted = false
        sleepTimerEndsAt = null
        stayAwake(false)
        MusicPlays.finish()
        player?.volume = 1f
        player?.stop()
        player?.clearMediaItems()
        _state.value = State()
        persistQueue()
    }

    fun release() {
        MusicPlays.finish()
        dropEnding()
        tail = null
        recovery.cancel()
        onlineTrack = null
        persistQueue()
        resolutionJob?.cancel()
        prefetchJob?.cancel()
        videoJob?.cancel()
        tickerJob?.cancel()
        fadeJob?.cancel()
        tickerJob = null
        sleepTimerEndsAt = null
        stayAwake(false)
        MusicEqualizer.release()
        ratingJob?.cancel()
        controls?.let { MediaController.releaseFuture(it) }
        controls = null
        runCatching { session?.release() }
        session = null
        runCatching { player?.release() }
        player = null
        trackSelector = null
        audioSessionId = C.AUDIO_SESSION_ID_UNSET
        _state.value = State()
    }

    // ---- playback ----

    private fun playCurrent() {
        recovery.cancel()
        // The end of the song before plays on only when that song went over into this one by itself.
        if (ending?.handing != true) dropEnding()
        onlineTrack = null
        ownPlaying = null
        recovery = HttpStreamRecovery("Music")
        val chosen = _state.value.queue.getOrNull(_state.value.index) ?: return
        val p = player ?: return
        topUpQueue()
        val paused = startPaused
        if (!paused) {
            com.nuvio.mobilemedia.MobileMedia.beforeMusic()
            stayAwake(true)
        }
        startPaused = false
        connectionTries = 0
        if (relookedUp != chosen.videoId) relookedUp = null
        resetListenTracking()
        videoJob?.cancel()
        resolvedVideoSong = null
        videoPreparedFor = null
        if (resumeVideoId != null && resumeVideoId != chosen.videoId) {
            resumeVideoId = null
            resumePositionMs = 0L
        }
        if (chosen.isEpisode && resumePositionMs <= 0L) {
            resumeVideoId = chosen.videoId
            resumePositionMs = MusicEpisodes.resumeAt(chosen.videoId)
        }
        resolutionJob?.cancel()
        prefetchJob?.cancel()
        // Stop the previous track straight away; otherwise it keeps playing while the new
        // stream is looked up, which reads as the wrong song being selected.
        runCatching { p.stop() }
        resolutionJob = scope.launch {
            _state.update {
                it.copy(
                    song = chosen,
                    audioCodec = null,
                    audioSampleRateHz = null,
                    audioChannelCount = null,
                    audioBitrate = null,
                    isBuffering = true,
                    isPlaying = false,
                    playbackSource = sourceLabel(chosen),
                    positionMs = 0L,
                    durationMs = chosen.durationMillis(),
                    error = null,
                    videoAvailable = false,
                    videoLoading = false,
                    videoSong = null
                )
            }
            applySpeed()
            persistQueue()
            val song = songVersion(chosen)
            evenVolume.song(song.videoId)
            // Local files skip YouTube lookup entirely.
            val localUri = song.localUri
            if (!localUri.isNullOrBlank() && !savedFree(song)) {
                currentHeaders = MusicWebDav.headersFor(localUri)
                appContext?.let { MusicPlaybackService.start(it) }
                p.setMediaItem(song.toMediaItem(if (song.fromArchive()) InternetArchive.playFrom(song) else if (song.fromJamendo()) JamendoMusic.playFrom(song) else localUri))
                p.prepare()
                applyResumePosition(p, song)
                if (paused) p.playWhenReady = false else {
                    p.play()
                    startFadeIn()
                    MusicLibrary.recordPlayed(song)
                }
                _state.update {
                    it.copy(isBuffering = false, playbackSource = sourceLabel(song))
                }
                prefetchNext()
                return@launch
            }
            // The same recording on one's own server sounds better than YouTube's.
            val own = if (online() && !song.isFree()) OwnSongs.instead(song) else null
            if (own != null) {
                ownPlaying = song.videoId
                currentHeaders = emptyMap()
                appContext?.let { MusicPlaybackService.start(it) }
                p.setMediaItem(song.toMediaItem(own.song.localUri.orEmpty()))
                p.prepare()
                applyResumePosition(p, song)
                if (paused) p.playWhenReady = false else {
                    p.play()
                    startFadeIn()
                    MusicLibrary.recordPlayed(song)
                }
                _state.update { it.copy(isBuffering = false, playbackSource = "Navidrome") }
                prefetchNext()
                return@launch
            }
            // A completed download is a cache-backed copy, so this also works with no network.
            val downloaded = MusicDownloads.downloadedMediaItem(song)
            if (downloaded != null) {
                currentHeaders = emptyMap()
                appContext?.let { MusicPlaybackService.start(it) }
                p.setMediaItem(downloaded)
                p.prepare()
                applyResumePosition(p, song)
                if (paused) p.playWhenReady = false else {
                    p.play()
                    startFadeIn()
                    MusicLibrary.recordPlayed(song)
                }
                _state.update {
                    it.copy(isBuffering = false, playbackSource = "Download")
                }
                prefetchNext()
                return@launch
            }
            val result = resolveTrackStream(song)
            result.fold(
                onSuccess = { stream ->
                    onlineTrack = stream.takeIf { it.refreshable }
                    currentHeaders = stream.headers
                    appContext?.let { MusicPlaybackService.start(it) }
                    p.setMediaItem(song.toMediaItem(stream.url, stream.mimeType))
                    p.prepare()
                    applyResumePosition(p, song)
                    if (paused) p.playWhenReady = false else {
                        p.play()
                        startFadeIn()
                        MusicLibrary.recordPlayed(song)
                    }
                    _state.update {
                        it.copy(isBuffering = false, playbackSource = sourceLabel(song, stream))
                    }
                    prefetchNext()
                },
                onFailure = { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    val message = error.message ?: "This track couldn't be played."
                    when {
                        paused -> showError(message)
                        !online() -> waitForConnection(song, resumePositionMs.takeIf { resumeVideoId == song.videoId } ?: 0L, message)
                        else -> skipFailed(song, message)
                    }
                }
            )
        }
    }

    private fun showError(message: String) {
        stayAwake(false)
        _state.update { it.copy(isPlaying = false, isBuffering = false, error = message) }
    }

    /** A song that can't be played makes way for the next one, instead of ending the music. */
    private fun skipFailed(song: Song, message: String) {
        MusicStreamResolver.forget(song.videoId)
        val now = _state.value
        val next = nextAfterFailure(now.index, now.queue.size, now.repeatMode, failures)
        if (next == null) {
            failures = 0
            showError(message)
            return
        }
        failures++
        com.nuvio.mobilemedia.MobileMedia.report("Music: a song couldn't be played, going to the next one")
        appContext?.let {
            android.widget.Toast.makeText(it, it.getString(R.string.music_player_skipped, song.title), android.widget.Toast.LENGTH_SHORT).show()
        }
        resolutionJob?.cancel()
        resolutionJob = scope.launch {
            // Leave the player's own error callback first.
            kotlinx.coroutines.yield()
            _state.update { it.copy(index = next) }
            playCurrent()
        }
    }

    /**
     * No internet: goes on with the next downloaded song if there is one, else waits for the connection and
     * picks [song] up where it was.
     */
    private fun waitForConnection(song: Song, positionMs: Long, message: String) {
        val now = _state.value
        val saved = MusicDownloads.state.value.completed.mapTo(HashSet()) { it.videoId }
        val offline = (now.index + 1..now.queue.lastIndex).firstOrNull { now.queue[it].localUri != null && !now.queue[it].isFree() || now.queue[it].videoId in saved }
        resumeVideoId = song.videoId
        resumePositionMs = positionMs
        _state.update { it.copy(isPlaying = false, isBuffering = true, error = null) }
        stayAwake(true, CONNECTION_WAIT_MS + 10_000L)
        resolutionJob?.cancel()
        resolutionJob = scope.launch {
            kotlinx.coroutines.yield()
            if (offline != null) {
                _state.update { it.copy(index = offline) }
                playCurrent()
                return@launch
            }
            _state.update { it.copy(error = appContext?.getString(R.string.music_player_waiting)) }
            val until = SystemClock.elapsedRealtime() + CONNECTION_WAIT_MS
            while (!online()) {
                if (SystemClock.elapsedRealtime() > until) { showError(message); return@launch }
                delay(2_000L)
            }
            delay(1_000L)
            playCurrent()
        }
    }

    private fun online(): Boolean = appContext?.let { com.nuvio.mobilemedia.SharedDownloadRules.online(it) } != false

    /** The player lets the phone sleep while nothing plays, so the look-up of the next song holds it awake itself. */
    private fun stayAwake(on: Boolean, atMostMs: Long = 90_000L) {
        runCatching {
            if (on) {
                val lock = gapLock ?: (appContext?.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)
                    ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Nuvio:MusicNextSong")
                    ?.apply { setReferenceCounted(false) }?.also { gapLock = it }
                lock?.acquire(atMostMs)
            } else gapLock?.takeIf { it.isHeld }?.release()
        }
    }

    /**
     * Resolves a YouTube row, optionally preferring a matching addon recording.
     *
     * The addon search runs beside the YouTube lookup and only gets a short window: if it has not
     * found a confident match by then, YouTube starts as usual. Setting is off by default.
     */
    /** The real source of the current stream, for the Now Playing tagline. */
    private fun sourceLabel(song: Song, stream: ResolvedMusicStream? = null): String {
        stream?.sourceName?.takeIf { it.isNotBlank() }?.let { return it }
        val id = song.videoId
        return when {
            id.startsWith("webdav:") -> "WebDAV"
            id.startsWith("navidrome:") -> "Navidrome"
            song.fromArchive() -> "Internet Archive"
            song.fromJamendo() -> "Jamendo"
            id.startsWith("local:") || song.localUri != null -> "This device"
            MusicAddonRegistry.isAddonTrack(id) -> MusicAddonRegistry.sourceName(id) ?: "Addon"
            else -> "YouTube"
        }
    }

    private suspend fun resolveTrackStream(song: Song): Result<ResolvedMusicStream> =
        withContext(Dispatchers.IO) {
            if (!MusicSettings.preferAddonSources.value ||
                song.isVideo || song.isEpisode ||
                MusicAddonRegistry.isAddonTrack(song.videoId)
            ) {
                return@withContext runCatching { MusicStreamResolver.resolve(song.videoId) }
            }
            // Keep both lookups on the player's scope: cancelling a slow addon search must not
            // make the playback coroutine wait for its blocking HTTP call to unwind.
            val youtube = scope.async(Dispatchers.IO) {
                runCatching { MusicStreamResolver.resolve(song.videoId) }
            }
            val addon = scope.async(Dispatchers.IO) {
                runCatching { MusicAddonRegistry.substitute(song) }.getOrNull()
            }
            val substitute = withTimeoutOrNull(ADDON_SUBSTITUTION_BUDGET_MS) { addon.await() }
            if (substitute != null) {
                youtube.cancel()
                Result.success(
                    ResolvedMusicStream(
                        videoId = song.videoId,
                        url = substitute.url,
                        mimeType = substitute.resolvedMimeType(),
                        sourceName = substitute.sourceName
                    )
                )
            } else {
                addon.cancel()
                youtube.await()
            }
        }

    private fun applyAudioQuality(quality: MusicAudioQuality) {
        val selector = trackSelector ?: return
        selector.setParameters(
            selector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .setMaxAudioBitrate(quality.maxKbps * 1000)
                .build()
        )
    }

    /** Ramps the new track up when a fade transition is selected; otherwise leaves it at full. */
    private fun startFadeIn() {
        fadeJob?.cancel()
        fadeOutStarted = false
        val p = player ?: return
        val seconds = MusicSettings.fadeSeconds.value
        if (seconds <= 0) {
            p.volume = 1f
            return
        }
        p.volume = 0f
        fadeJob = scope.launch {
            val steps = seconds * 20
            for (step in 0..steps) {
                player?.volume = fadeIn(step / steps.toFloat())
                delay(50L)
            }
            player?.volume = 1f
        }
    }

    /** The last seconds of a song on a player of their own, while the next one starts. [over]: the music went on to that one. */
    private class Ending(val player: ExoPlayer, val songId: String, val startMs: Long) {
        var over = false
        /** Right now going on to the next song, which must not stop this one. */
        var handing = false
        var job: Job? = null
    }

    private fun dropEnding() {
        val old = ending ?: return
        ending = null
        old.job?.cancel()
        runCatching { old.player.release() }
    }

    /**
     * Blends the song that is on into the next one: a second player gets its last seconds ready, takes over and fades out while the next song
     * fades in. False when that can't be done, then the song just fades out.
     */
    private fun blend(p: ExoPlayer, remaining: Long, window: Long): Boolean {
        val now = _state.value
        val song = now.song ?: return false
        val hasNext = now.index < now.queue.lastIndex || (now.repeatMode == RepeatMode.ALL && now.queue.size > 1)
        if (!hasNext || now.repeatMode == RepeatMode.ONE || now.sleepAfterSong || song.isEpisode || p.duration < window * 3) {
            if (ending?.over == false) dropEnding()
            return false
        }
        val old = ending
        // The song before is still fading out.
        if (old != null && old.over) return remaining > window
        if (old != null && (old.songId != song.videoId || remaining > window + ENDING_AHEAD_MS + 2_000L)) dropEnding()
        if (remaining > window + ENDING_AHEAD_MS) return true
        val mine = ending ?: run {
            if (remaining <= window) return false
            val start = p.duration - window
            Ending(runCatching { tail?.invoke(evenVolume.gainDb, start) }.getOrNull() ?: return false, song.videoId, start).also { ending = it }
        }
        if (mine.job == null && remaining <= window + 700L) mine.job = scope.launch {
            delay(((mine.startMs - p.currentPosition) / p.playbackParameters.speed.coerceAtLeast(.1f)).toLong().coerceAtLeast(0L))
            val still = p.isPlaying && _state.value.song?.videoId == mine.songId && kotlin.math.abs(p.currentPosition - mine.startMs) < 1_500L
            if (!still || mine.player.playbackState != Player.STATE_READY || !_state.value.canBlend()) { ending = null; mine.player.release(); return@launch }
            mine.player.play()
            for (step in 1..4) { delay(20L); mine.player.volume = step / 4f; p.volume = 1f - step / 4f }
            mine.over = true
            mine.handing = true
            next(auto = true)
            mine.handing = false
            val steps = (window / 50L).toInt()
            for (step in 0..steps) { mine.player.volume = fadeIn(1f - step / steps.toFloat()); delay(50L) }
            if (ending === mine) ending = null
            mine.player.release()
        }
        return true
    }

    private fun State.canBlend() = !sleepAfterSong && repeatMode != RepeatMode.ONE && (index < queue.lastIndex || (repeatMode == RepeatMode.ALL && queue.size > 1))

    /** Starts the fade-out once the current track is inside the chosen transition window. */
    private fun maybeFadeOut() {
        val p = player ?: return
        val seconds = MusicSettings.fadeSeconds.value
        if (seconds <= 0 || !p.isPlaying) return
        val duration = p.duration
        if (duration <= 0L) return
        val remaining = duration - p.currentPosition
        val window = seconds * 1000L
        if (blend(p, remaining, window)) return
        if (fadeOutStarted && remaining > window) {
            fadeOutStarted = false
            fadeJob?.cancel()
            p.volume = 1f
            return
        }
        if (!fadeOutStarted && remaining in 1..window) {
            fadeOutStarted = true
            fadeJob?.cancel()
            fadeJob = scope.launch {
                val steps = (remaining / 50L).toInt().coerceAtLeast(1)
                for (step in steps downTo 0) {
                    player?.volume = step / steps.toFloat()
                    delay(50L)
                }
            }
        }
    }

    /** The song of [video] on YouTube Music, or null when there is none. */
    private suspend fun audioVersion(video: Song): Song? {
        if (!MusicSettings.songsNotVideos.value || !video.isMusicVideo() || !online() ||
            MusicDownloads.state.value.entry(video.videoId)?.status == MusicDownloadStatus.COMPLETE
        ) return null
        val found = withTimeoutOrNull(AUDIO_VERSION_BUDGET_MS) {
            withContext(Dispatchers.IO) { runCatching { YtMusicRepository.resolveAudio(video.copy(isVideo = true)) }.getOrNull() }
        } ?: return null
        return found.takeIf { it.videoId != video.videoId && !it.isVideo }?.tidy()
            ?.let { it.copy(artist = it.artist.ifBlank { video.artist }, thumbnailUrl = it.thumbnailUrl ?: video.thumbnailUrl) }
    }

    /**
     * A music video in the queue makes way for the song itself: the album recording, without the video's intro and
     * with the words in time. The video stays a tap away under Video.
     */
    private suspend fun songVersion(chosen: Song): Song {
        val song = audioVersion(chosen) ?: return chosen
        if (_state.value.queue.getOrNull(_state.value.index)?.videoId != chosen.videoId) return chosen
        _state.update { state ->
            state.copy(song = song, durationMs = song.durationMillis(), queue = state.queue.toMutableList().apply { set(state.index, song) })
        }
        originalQueue = originalQueue.map { if (it.videoId == chosen.videoId) song else it }
        if (resumeVideoId == chosen.videoId) {
            resumeVideoId = song.videoId
            resumePositionMs = YtMusicRepository.versionTimeMap(chosen.videoId, song.videoId)?.map(resumePositionMs) ?: resumePositionMs
        }
        persistQueue()
        return song
    }

    /** Resolves the next track while this one is still playing, so skipping is immediate. */
    private fun prefetchNext() {
        val current = _state.value
        if (current.repeatMode == RepeatMode.ONE) return
        val next: Song = current.queue.getOrNull(current.index + 1)
            ?: (if (current.repeatMode == RepeatMode.ALL) current.queue.firstOrNull() else null)
            ?: return
        if (next.localUri != null || MusicDownloads.state.value.entry(next.videoId)?.status == MusicDownloadStatus.COMPLETE) return
        if (MusicStreamResolver.cached(next.videoId) != null) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            val song = audioVersion(next) ?: next
            if (OwnSongs.instead(song) != null) return@launch
            runCatching { MusicStreamResolver.resolve(song.videoId) }
        }
    }

    private fun Song.toMediaItem(url: String, mimeType: String? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumName)
            .setArtworkUri(thumbnailUrl?.artworkAt(1080)?.let(Uri::parse))
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .build()
        return MediaItem.Builder()
            .setMediaId(videoId)
            .setUri(url)
            .setMediaMetadata(metadata)
            .apply { mimeType?.let { setMimeType(it) } }
            .build()
    }

    private val playerListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) = updateSignalPath(tracks)

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    stayAwake(false)
                    player?.audioSessionId?.takeIf { it > 0 }?.let { MusicEqualizer.attach(it) }
                    val duration = player?.duration?.takeIf { it > 0L }
                        ?: _state.value.song?.durationMillis()
                        ?: 0L
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = player?.isPlaying == true,
                            durationMs = duration
                        )
                    }
                }
                Player.STATE_ENDED -> next(auto = true)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) dropEnding() }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val p = player ?: return
            val song = _state.value.song
            val stream = onlineTrack
            // One's own server stopped answering or can't give this song: YouTube goes on from here.
            if (song != null && ownPlaying == song.videoId && online()) {
                OwnSongs.pick(song, false)
                startPaused = !p.playWhenReady
                replay(p.currentPosition)
                return
            }
            if (song != null && p.playWhenReady && error.isConnectionError()) {
                val at = p.currentPosition.coerceAtLeast(0L)
                if (!online()) { waitForConnection(song, at, errorText(error)); return }
                // Wi-Fi to mobile data, or a short drop: carry on from the same spot.
                if (connectionTries < 3) {
                    val pause = 1_000L * ++connectionTries
                    _state.update { it.copy(isPlaying = false, isBuffering = true, error = null) }
                    stayAwake(true)
                    resolutionJob?.cancel()
                    resolutionJob = scope.launch {
                        delay(pause)
                        p.prepare()
                    }
                    return
                }
            }
            // YouTube refused a link kept from earlier before a second of it played: look it up again once.
            if (song != null && stream != null && p.playWhenReady && p.currentPosition <= 0L && relookedUp != song.videoId &&
                error.mediaHttpStatus() in setOf(403, 410) && SystemClock.elapsedRealtime() - stream.lookedUpAt > 60_000L
            ) {
                relookedUp = song.videoId
                MusicStreamResolver.forget(song.videoId)
                resolutionJob?.cancel()
                resolutionJob = scope.launch { kotlinx.coroutines.yield(); playCurrent() }
                return
            }
            if (song != null && stream != null && p.currentMediaItem?.mediaId == song.videoId &&
                stream.videoId == song.videoId && p.playWhenReady
            ) {
                if (recovery.attempt(
                    scope, error, p.currentPosition, eligible = true,
                    refresh = { library.musicStreamResolver.refreshPlayback(stream) },
                    current = { player === p && onlineTrack === stream && _state.value.song?.videoId == song.videoId },
                    resume = { fresh, position ->
                        currentHeaders = fresh.headers
                        p.setMediaItem(song.toMediaItem(fresh.url, fresh.mimeType), position)
                        p.prepare()
                        onlineTrack = fresh
                    },
                    failed = { showPlaybackError(error) }
                )) {
                    _state.update { it.copy(isPlaying = false, isBuffering = true, error = null) }
                    return
                }
            } else {
                error.mediaHttpStatus()?.let {
                    com.nuvio.mobilemedia.MobileMedia.report("Music: HTTP $it at ${p.currentPosition}ms, no automatic refresh")
                }
            }
            showPlaybackError(error)
        }

        private fun errorText(error: PlaybackException): String {
            val what = error.mediaHttpStatus()?.let { "HTTP $it" } ?: error.errorCodeName
            return appContext?.getString(R.string.music_player_playback_failed, what) ?: "Playback failed: $what"
        }

        private fun showPlaybackError(error: PlaybackException) {
            val song = _state.value.song
            if (song != null && player?.playWhenReady == true) skipFailed(song, errorText(error)) else showError(errorText(error))
        }
    }

    /** Saves the current queue and playhead without waiting for the next tick. */
    fun persistNow() {
        persistQueue()
    }

    private fun persistQueue() {
        val app = appContext ?: return
        runCatching { MusicQueueStore.save(app, _state.value) }
    }

    /**
     * Restores only the queue and playhead, never playback. The first press of Play starts the
     * saved track at the saved position; opening the app does not make noise on its own.
     */
    private fun restoreQueue(app: Context) {
        if (_state.value.queue.isNotEmpty()) return
        val restored = MusicQueueStore.restore(app) ?: return
        val index = restored.index.coerceIn(0, restored.songs.lastIndex)
        val song = restored.songs[index]
        val duration = song.durationMillis().takeIf { it > 0L } ?: restored.durationMs
        val savedPosition = restored.positionMs.coerceAtLeast(0L)
        // Treat a track that was effectively finished as starting from the top.
        val resumeAt = if (duration > 0L && savedPosition >= duration - 3_000L) 0L else savedPosition
        _state.value = State(
            song = song,
            queue = restored.songs,
            index = index,
            positionMs = resumeAt,
            durationMs = duration,
            repeatMode = restored.repeatMode,
            shuffle = restored.shuffle
        )
        originalQueue = restored.songs
        resumeVideoId = song.videoId
        resumePositionMs = resumeAt
    }

    private fun applyResumePosition(p: ExoPlayer, song: Song) {
        val id = resumeVideoId ?: return
        if (id != song.videoId) return
        val position = resumePositionMs
        resumeVideoId = null
        resumePositionMs = 0L
        if (position > 0L) runCatching { p.seekTo(position) }
    }

    /** Hardware Next/Previous keys. The session's own Next and Previous go through [MusicSessionPlayer]. */
    /** The car's screen talks to the player through this. */
    internal fun sessionToken(): android.media.session.MediaSession.Token? = session?.platformToken

    private val mediaSessionCallback = object : MediaSession.Callback {
        /**
         * A line tapped on the car's screen, or something said to the Assistant. The queue is Music's own, which looks the
         * song up and starts it, so the session itself is given nothing to play.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val asked = mediaItems.firstOrNull()
            val app = appContext
            if (asked != null && app != null && (controller.isTrusted || CarMusicService.mayLook(app, controller.packageName, controller.uid))) scope.launch {
                val queue = runCatching {
                    withContext(Dispatchers.IO) {
                        val tree = CarMusicService.tree(app)
                        if (asked.mediaId.isNotBlank()) tree.tapped(asked.mediaId) else tree.spoken(asked.requestMetadata.searchQuery)
                    }
                }.getOrNull() ?: return@launch
                if (_state.value.shuffle != queue.shuffle) setShuffle(queue.shuffle)
                playQueue(queue.songs, queue.start)
            }
            return Futures.immediateFailedFuture(UnsupportedOperationException("Music plays its own queue"))
        }

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo) = withRatings(session, controller)

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_LIKE -> like()
                COMMAND_DISLIKE -> dislike()
                else -> return Futures.immediateFuture(done(false))
            }
            return Futures.immediateFuture(done(true))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            return when (event?.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    if (event.action == KeyEvent.ACTION_DOWN) next()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    if (event.action == KeyEvent.ACTION_DOWN) previous()
                    true
                }
                else -> super.onMediaButtonEvent(session, controller, intent)
            }
        }
    }

    // Signal path for the mobile Now Playing panel, adapted from Nuvio One M 4039fe24.
    fun refreshSignalPath() {
        player?.currentTracks?.let(::updateSignalPath)
    }

    private fun updateSignalPath(tracks: Tracks) {
        val format = tracks.groups
            .asSequence()
            .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .flatMap { group ->
                (0 until group.length).asSequence()
                    .filter(group::isTrackSelected)
                    .map(group::getTrackFormat)
            }
            .firstOrNull()
        _state.update {
            it.copy(
                audioCodec = format?.codecs?.substringBefore(',')?.takeIf(String::isNotBlank)
                    ?: format?.sampleMimeType?.substringAfter('/')?.takeIf(String::isNotBlank),
                audioSampleRateHz = format?.sampleRate?.takeIf { rate -> rate > 0 },
                audioChannelCount = format?.channelCount?.takeIf { channels -> channels > 0 },
                audioBitrate = format?.bitrate?.takeIf { bitrate -> bitrate > 0 },
            )
        }
    }

    private fun resetListenTracking() {
        MusicPlays.finish()
        listenVideoId = null
        listenPlayedMs = 0L
        listenRecorded = false
        lastListenTickMs = 0L
    }

    /** Next was pressed before the song counted as a play: the recommendations learn from it. */
    private fun noteSkip() {
        val song = _state.value.song?.takeUnless { it.isEpisode } ?: return
        if (!listenRecorded && listenVideoId == song.videoId && listenPlayedMs in 2_000L until 30_000L) MusicPlays.skipped(song, listenPlayedMs)
    }

    /** Counts only time the track is actually playing, not pauses or buffering. */
    private fun trackListening() {
        val p = player ?: return
        val song = _state.value.song ?: return
        if (!p.isPlaying) {
            lastListenTickMs = 0L
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (listenVideoId != song.videoId) {
            listenVideoId = song.videoId
            listenPlayedMs = 0L
            listenRecorded = false
            lastListenTickMs = now
            return
        }
        if (lastListenTickMs > 0L) {
            listenPlayedMs += (now - lastListenTickMs).coerceIn(0L, 2_000L)
        }
        lastListenTickMs = now
        if (listenPlayedMs >= 3_000L) { failures = 0; connectionTries = 0 }
        if (listenRecorded) {
            if (!song.isEpisode) MusicPlays.heard(listenPlayedMs)
            return
        }
        val duration = p.duration.takeIf { it > 0L } ?: song.durationMillis()
        val threshold = if (duration > 0L) minOf(30_000L, duration / 2) else 30_000L
        if (listenPlayedMs >= threshold) {
            listenRecorded = true
            // What a podcast says about taste in music is nothing.
            if (song.isEpisode) return
            MusicListeningStore.record(song)
            MusicPlays.start(song, listenPlayedMs)
        }
    }

    /** The video player already counted this track; don't count it again when audio resumes. */
    @Synchronized
    fun markListened(videoId: String) {
        if (videoId.isBlank()) return
        listenVideoId = videoId
        listenPlayedMs = 0L
        listenRecorded = true
        lastListenTickMs = 0L
    }

    private fun ensureTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            var lastPersistMs = 0L
            while (isActive) {
                val p = player
                if (p != null && p.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = p.currentPosition.coerceAtLeast(0L),
                            durationMs = p.duration.takeIf { duration -> duration > 0L }
                                ?: it.durationMs
                        )
                    }
                    trackListening()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPersistMs >= 5_000L) {
                        lastPersistMs = now
                        noteEpisode()
                        // Only the place in the song changed: the queue itself is saved when it changes.
                        appContext?.let { app -> runCatching { MusicQueueStore.savePosition(app, _state.value) } }
                    }
                    maybeFadeOut()
                }
                val end = sleepTimerEndsAt
                if (end != null) {
                    val remaining = (end - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    val playing = _state.value
                    val left = playing.durationMs - playing.positionMs
                    if (remaining == 0L && MusicSettings.finishSong.value && playing.isPlaying && playing.song?.isEpisode == false && left in 1..LONGEST_LAST_SONG_MS) {
                        sleepAfterSong()
                    } else if (remaining == 0L) {
                        sleepTimerEndsAt = null
                        // Also stops a song that's still being looked up, or it would start after the timer ended.
                        pause()
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                sleepTimerMinutes = null,
                                sleepTimerRemainingMs = null
                            )
                        }
                        persistQueue()
                    } else {
                        _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                    }
                }
                delay(if (fastProgress) 200L else 500L)
            }
        }
    }
}

/** How long a music video may wait for its song before the video's own sound plays. */
private const val AUDIO_VERSION_BUDGET_MS = 7_000L

/** How long before the end of a song its last seconds are made ready. */
private const val ENDING_AHEAD_MS = 8_000L
/** The sleep timer doesn't wait for the end of an hour long mix. */
private const val LONGEST_LAST_SONG_MS = 10 * 60_000L

/** Two songs that fade like this sound as loud together as one. */
internal fun fadeIn(at: Float): Float = kotlin.math.sin(at.coerceIn(0f, 1f) * Math.PI / 2).toFloat()

/** Songs in a row that may fail before the music stops with the error. */
private const val MAX_FAILURES = 5
/** How long a song waits for the internet to come back. */
private const val CONNECTION_WAIT_MS = 5 * 60_000L

private fun PlaybackException.isConnectionError() =
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

/** Where to go when the song at [index] can't be played; null when the music should stop. */
internal fun nextAfterFailure(index: Int, size: Int, repeat: RepeatMode, failures: Int): Int? = when {
    failures >= MAX_FAILURES || failures >= size - 1 -> null
    index < size - 1 -> index + 1
    repeat == RepeatMode.ALL -> 0
    else -> null
}

/** The queue with [song] right after [index], and where the playing song is then. */
internal fun queueWithNext(queue: List<Song>, index: Int, song: Song): Pair<List<Song>, Int> {
    val playing = queue[index].videoId
    if (playing == song.videoId) return queue to index
    val rest = queue.filterIndexed { i, it -> i == index || it.videoId != song.videoId }
    val at = index - queue.take(index).count { it.videoId == song.videoId }
    return rest.toMutableList().apply { add(at + 1, song) } to at
}

/** The queue with a coming-up song moved; null when either place isn't after the playing song. */
internal fun queueWithMove(queue: List<Song>, index: Int, from: Int, to: Int): List<Song>? {
    if (from == to || from !in index + 1..queue.lastIndex || to !in index + 1..queue.lastIndex) return null
    return queue.toMutableList().apply { add(to, removeAt(from)) }
}
