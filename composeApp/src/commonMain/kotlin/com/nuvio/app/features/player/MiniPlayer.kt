package com.nuvio.app.features.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.data.VideoPlaying
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.isIos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.compose_action_pause
import nuvio.composeapp.generated.resources.mini_player_close
import nuvio.composeapp.generated.resources.mini_player_expand
import nuvio.composeapp.generated.resources.mini_player_failed
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Everything the floating player needs to carry on what the full player was showing. */
internal data class MiniPlayerSession(
    val id: Long,
    val launch: PlayerLaunch,
    val progress: WatchProgressPlaybackSession,
    val live: Boolean,
    val movieOrEpisode: Boolean,
    val engine: AndroidPlaybackEngine?,
    val clearKeys: String?,
    val audioTrack: Int,
    val subtitleTrack: Int,
    val speed: Float,
    val amplificationDb: Int,
    val centerMixDb: Int,
    val wasPlaying: Boolean,
)

/** The video that keeps playing in a small window while the app is used. One at a time. */
internal object MiniPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _session = MutableStateFlow<MiniPlayerSession?>(null)
    val session: StateFlow<MiniPlayerSession?> = _session.asStateFlow()

    private var nextId = 1L
    private var latest: PlayerPlaybackSnapshot? = null

    fun nextSessionId(): Long = nextId++

    fun show(session: MiniPlayerSession) {
        latest = null
        _session.value = session
    }

    fun update(session: MiniPlayerSession, snapshot: PlayerPlaybackSnapshot) {
        if (_session.value?.id == session.id && snapshot.canSaveProgress()) latest = snapshot
    }

    /** Saves how far it got, without telling the trackers: the video is still being watched. */
    fun saveTick() {
        val current = _session.value?.takeIf { !it.live } ?: return
        val snapshot = latest ?: return
        WatchProgressRepository.upsertPlaybackProgress(current.progress, snapshot, syncRemote = false)
    }

    /** Ends the floating player like leaving the full one: progress and trackers are updated. */
    fun close() {
        val current = _session.value ?: return
        val snapshot = latest
        _session.value = null
        latest = null
        if (current.live || snapshot == null) return
        scope.launch {
            recordExternalPlaybackProgress(
                result = ExternalPlaybackResult(
                    positionMs = snapshot.positionMs,
                    durationMs = snapshot.durationMs,
                    endedByUser = !snapshot.isEnded,
                    playbackSession = current.progress,
                ),
                fallbackSession = null,
                startPositionMs = current.launch.initialPositionMs,
            )
        }
    }

    /** Hands the video back: the launch the full player opens with, at the current position. */
    fun takeLaunch(): PlayerLaunch? {
        val current = _session.value ?: return null
        val snapshot = latest
        if (!current.live && snapshot != null) WatchProgressRepository.flushPlaybackProgress(current.progress, snapshot)
        _session.value = null
        latest = null
        return current.launch.resumedAt(snapshot?.positionMs.takeUnless { current.live })
    }
}

/** A video that never got going (or a "not available" clip) must not overwrite the saved position. */
internal fun PlayerPlaybackSnapshot.canSaveProgress(): Boolean =
    !isLoading && positionMs > 0L && durationMs > 0L && !isShortPlaceholderDuration(durationMs)

internal fun PlayerLaunch.resumedAt(positionMs: Long?): PlayerLaunch =
    if (positionMs == null || positionMs <= 0L) this
    else copy(initialPositionMs = positionMs, initialProgressFraction = null)

/**
 * Only plain links can be reopened in the small window. A torrent, a Usenet stream or another source
 * served from this device stops with the full player, and a portal's link works once.
 */
internal fun canPlayInMiniPlayer(sourceUrl: String, torrent: Boolean, singleUseLink: Boolean, party: Boolean): Boolean {
    if (torrent || singleUseLink || party) return false
    val host = sourceUrl.substringAfter("://", "").substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
    if (sourceUrl.startsWith("file:") || sourceUrl.startsWith("content:")) return true
    return host.isNotBlank() && host != "localhost" && !host.startsWith("[") && !host.startsWith("127.")
}

internal fun PlayerScreenRuntime.canMoveToMiniPlayer(party: Boolean): Boolean =
    !isIos && initialLoadCompleted && errorMessage == null && !playingSavedPlaylistDocument && canPlayInMiniPlayer(
        sourceUrl = activeSourceUrl,
        torrent = activeTorrentInfoHash != null,
        singleUseLink = activeStalkerMediaPolicy != null || ServerStreams.isServerSourceId(activeProviderAddonId),
        party = party,
    )

/** What the full player is showing now, for the floating one. */
internal fun PlayerScreenRuntime.miniPlayerSession(): MiniPlayerSession {
    val live = isContinuousLivePlayback
    val launch = PlayerLaunch(
        profileId = profileId,
        title = title,
        sourceUrl = activeSourceUrl,
        sourceAudioUrl = activeSourceAudioUrl,
        sourceHeaders = activeSourceHeaders,
        sourceResponseHeaders = activeSourceResponseHeaders,
        externalSubtitles = externalSubtitles,
        streamType = activeStreamType,
        logo = logo,
        poster = poster,
        background = background,
        seasonNumber = activeSeasonNumber,
        episodeNumber = activeEpisodeNumber,
        episodeTitle = activeEpisodeTitle,
        episodeThumbnail = activeEpisodeThumbnail,
        streamTitle = activeStreamTitle,
        streamSubtitle = activeStreamSubtitle,
        bingeGroup = currentStreamBingeGroup,
        pauseDescription = activePauseDescription,
        providerName = activeProviderName,
        providerAddonId = activeProviderAddonId,
        contentType = args.contentType,
        videoId = activeVideoId,
        parentMetaId = parentMetaId,
        parentMetaType = parentMetaType,
        contentLanguage = args.contentLanguage,
        subtitleExtras = activeSubtitleExtras,
        sourceFilename = activeSourceFilename,
        stream = activeStream,
    )
    return MiniPlayerSession(
        id = MiniPlayer.nextSessionId(),
        launch = launch.resumedAt(playbackSnapshot.positionMs.takeUnless { live }),
        progress = playbackSession,
        live = live,
        movieOrEpisode = !isLiveTv && (parentMetaType == "movie" || isSeries),
        engine = playerController?.playbackEngine,
        clearKeys = activeClearKeys,
        audioTrack = selectedAudioIndex,
        subtitleTrack = if (useCustomSubtitles) -1 else selectedSubtitleIndex,
        speed = playerController?.userPlaybackSpeed(playbackSnapshot.playbackSpeed) ?: playbackSnapshot.playbackSpeed,
        amplificationDb = audioAmplificationDb,
        centerMixDb = centerMixLevelDb,
        wasPlaying = shouldPlay,
    )
}

/**
 * The floating player over the app. [enabled] is false while a full player is still on screen, so
 * the two never open the same stream together. In Android's picture-in-picture it fills the window.
 */
@Composable
internal fun MiniPlayerHost(
    enabled: Boolean,
    activeProfileId: Int?,
    onExpand: (PlayerLaunch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by MiniPlayer.session.collectAsStateWithLifecycle()
    val session = current ?: return
    LaunchedEffect(session.id, activeProfileId) {
        if (activeProfileId != null && activeProfileId != session.launch.profileId) MiniPlayer.close()
    }
    if (enabled) key(session.id) { FloatingPlayer(session, onExpand, modifier) }
}

@Composable
private fun FloatingPlayer(session: MiniPlayerSession, onExpand: (PlayerLaunch) -> Unit, modifier: Modifier) {
    val launch = session.launch
    val isInPip = rememberIsInPictureInPicture()
    val failedText = stringResource(Res.string.mini_player_failed)
    var controller by remember { mutableStateOf<PlayerEngineController?>(null) }
    var snapshot by remember { mutableStateOf(PlayerPlaybackSnapshot()) }
    var shouldPlay by remember { mutableStateOf(session.wasPlaying) }
    var tracksApplied by remember { mutableStateOf(false) }
    var dragged by remember { mutableStateOf(Offset.Zero) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnExpand by rememberUpdatedState(onExpand)

    DisposableEffect(Unit) {
        VideoPlaying.opened()
        onDispose { VideoPlaying.closed() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ProgressSaveIntervalMs)
            MiniPlayer.saveTick()
        }
    }
    LaunchedEffect(controller) {
        controller?.setAudioAmplificationDb(session.amplificationDb)
        controller?.setCenterMixLevelDb(session.centerMixDb)
    }
    LaunchedEffect(controller, snapshot.isLoading) {
        val engine = controller ?: return@LaunchedEffect
        if (snapshot.isLoading || tracksApplied) return@LaunchedEffect
        tracksApplied = true
        if (session.speed != 1f) engine.setPlaybackSpeed(session.speed)
        if (session.audioTrack >= 0 && engine.getAudioTracks().any { it.index == session.audioTrack && !it.isSelected }) {
            engine.selectAudioTrack(session.audioTrack)
        }
        engine.selectSubtitleTrack(session.subtitleTrack)
    }
    LaunchedEffect(snapshot.isEnded) {
        if (snapshot.isEnded) MiniPlayer.close()
    }
    ManagePlayerPictureInPicture(
        isPlaying = snapshot.isPlaying,
        videoSize = IntSize(snapshot.videoWidth, snapshot.videoHeight),
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize().then(if (isInPip) Modifier.background(Color.Black) else Modifier)) {
        val density = LocalDensity.current
        val cardWidth = minOf(maxWidth * 0.56f, MaxCardWidth)
        val margin = 12.dp
        val bounds = with(density) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val marginPx = with(density) { margin.roundToPx() }
        val position = clampMiniPlayerOffset(dragged, bounds, cardSize, marginPx)
        val colors = MaterialTheme.nuvio.colors
        // One tree for both sizes: only the modifiers change, so the video never restarts.
        Column(
            modifier = if (isInPip) Modifier.fillMaxSize() else Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
                .padding(margin)
                .offset { position }
                .width(cardWidth)
                .onSizeChanged { cardSize = it }
                .shadow(12.dp, RoundedCornerShape(12.dp))
                .background(colors.surfaceCard, RoundedCornerShape(12.dp))
                .pointerInput(bounds, cardSize) {
                    detectDragGestures(
                        onDragStart = { dragged = clampMiniPlayerOffset(dragged, bounds, cardSize, marginPx).toOffset() },
                    ) { change, amount ->
                        change.consume()
                        dragged += amount
                    }
                },
        ) {
            Box(
                modifier = (if (isInPip) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                PlatformPlayerSurface(
                    sourceUrl = launch.sourceUrl,
                    sourceAudioUrl = launch.sourceAudioUrl,
                    sourceHeaders = launch.sourceHeaders,
                    sourceResponseHeaders = launch.sourceResponseHeaders,
                    clearKeys = session.clearKeys,
                    externalSubtitles = launch.externalSubtitles,
                    streamType = launch.streamType,
                    continuousLive = session.live,
                    movieOrEpisode = session.movieOrEpisode,
                    useYoutubeChunkedPlayback = !launch.sourceAudioUrl.isNullOrBlank() &&
                        launch.sourceUrl.substringAfter("://").substringBefore('/').endsWith("googlevideo.com", ignoreCase = true),
                    modifier = Modifier.fillMaxSize(),
                    playWhenReady = shouldPlay,
                    initialPositionMs = launch.initialPositionMs.takeIf { it > 0L },
                    initialPositionRequestKey = "mini:${session.id}",
                    resizeMode = PlayerResizeMode.Fit,
                    playbackEngine = session.engine,
                    onControllerReady = { controller = it },
                    onSnapshot = {
                        snapshot = it
                        MiniPlayer.update(session, it)
                    },
                    onError = { message ->
                        if (message != null) {
                            NuvioToastController.show(failedText)
                            MiniPlayer.close()
                        }
                    },
                )
                if (!isInPip) {
                    Box(
                        Modifier.fillMaxSize().clickable(onClickLabel = stringResource(Res.string.mini_player_expand)) {
                            MiniPlayer.takeLaunch()?.let(currentOnExpand)
                        },
                    )
                    if (snapshot.isLoading) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                }
            }
            if (!isInPip) {
                // Picture-in-picture and headphone buttons pause the engine directly.
                val playing = snapshot.isPlaying || (snapshot.isLoading && shouldPlay)
                val fraction = if (snapshot.durationMs > 0L && !session.live) {
                    (snapshot.positionMs.toFloat() / snapshot.durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val animatedFraction by animateFloatAsState(fraction, label = "miniPlayerProgress")
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxWidth(animatedFraction).fillMaxHeight().background(colors.accent))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = launch.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val code = localizedSeasonEpisodeCode(launch.seasonNumber, launch.episodeNumber)
                        val line = listOfNotNull(code, launch.episodeTitle?.takeIf { it.isNotBlank() }).joinToString(" · ")
                        if (line.isNotBlank()) Text(
                            text = line,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        modifier = Modifier.size(40.dp),
                        onClick = {
                            shouldPlay = !playing
                            if (shouldPlay) controller?.play() else controller?.pause()
                        },
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (playing) Res.string.compose_action_pause else Res.string.action_play),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(modifier = Modifier.size(40.dp), onClick = MiniPlayer::close) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(Res.string.mini_player_close),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Keeps the card on screen. It rests at the top end, so it only moves toward the start and down. */
internal fun clampMiniPlayerOffset(offset: Offset, bounds: IntSize, card: IntSize, margin: Int): IntOffset {
    val left = -(bounds.width - card.width - 2 * margin).coerceAtLeast(0)
    val down = (bounds.height - card.height - 6 * margin).coerceAtLeast(0)
    return IntOffset(offset.x.roundToInt().coerceIn(left, 0), offset.y.roundToInt().coerceIn(0, down))
}

private fun IntOffset.toOffset() = Offset(x.toFloat(), y.toFloat())

private val MaxCardWidth = 260.dp
private const val ProgressSaveIntervalMs = 10_000L
