package com.nuvio.app.features.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.compose_action_pause
import nuvio.composeapp.generated.resources.mini_player_close
import nuvio.composeapp.generated.resources.mini_player_expand
import nuvio.composeapp.generated.resources.mini_player_failed
import nuvio.composeapp.generated.resources.tv_back_closes
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** A video in the floating player: its running engine, and what the app knows about it. */
internal class MiniPlayerSession(
    val id: Long,
    val launch: PlayerLaunch,
    val progress: WatchProgressPlaybackSession,
    val live: Boolean,
    val surface: SharedPlayerSurface,
    val source: PlayerSurfaceSource,
    val state: PlayerCarriedState,
    playing: Boolean,
    snapshot: PlayerPlaybackSnapshot,
) {
    var playing by mutableStateOf(playing)

    /** The engine's last word, so the player taking the video over starts from it and not from "loading". */
    var snapshot by mutableStateOf(snapshot)
}

/** The video that keeps playing in a small window while the app is used. One at a time. */
internal object MiniPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Compose state, not a flow: the engine changes hands in one frame, and is released if the
     * floating player only appears a frame later.
     */
    var session: MiniPlayerSession? by mutableStateOf(null)
        private set

    /** On its way back to the full player, and still shown here until that one is ready for it. */
    var expanding: MiniPlayerSession? by mutableStateOf(null)
        private set

    private var nextId = 1L
    private var latest: PlayerPlaybackSnapshot? = null

    fun nextSessionId(): Long = nextId++

    fun show(session: MiniPlayerSession) {
        latest = session.snapshot.takeIf { it.canSaveProgress() }
        expanding = null
        this.session = session
        session.surface.owner = this
    }

    fun update(session: MiniPlayerSession, snapshot: PlayerPlaybackSnapshot) {
        session.snapshot = snapshot
        if (this.session?.id == session.id && snapshot.canSaveProgress()) latest = snapshot
    }

    /** Saves how far it got, without telling the trackers: the video is still being watched. */
    fun saveTick() {
        val current = session?.takeIf { !it.live } ?: return
        val snapshot = latest ?: return
        WatchProgressRepository.upsertPlaybackProgress(current.progress, snapshot, syncRemote = false)
    }

    /** Ends the floating player like leaving the full one: progress and trackers are updated. */
    fun close() {
        val current = session ?: return
        val snapshot = latest
        session = null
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
        val current = session ?: return null
        val snapshot = latest
        if (!current.live && snapshot != null) WatchProgressRepository.flushPlaybackProgress(current.progress, snapshot)
        session = null
        latest = null
        expanding = current
        return current.launch.resumedAt(snapshot?.positionMs.takeUnless { current.live })
    }

    /** The video being handed back, if [args] open it. */
    fun expandingFor(args: PlayerScreenArgs): MiniPlayerSession? = expanding?.takeIf {
        it.launch.sourceUrl == args.sourceUrl && it.launch.videoId == args.videoId && it.launch.profileId == args.profileId
    }

    fun expanded(session: MiniPlayerSession) {
        if (expanding === session) expanding = null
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

/** Playing, or on its way to: pausing from a headset or the notification counts as paused. */
internal fun isPlayingForBack(snapshot: PlayerPlaybackSnapshot, shouldPlay: Boolean): Boolean =
    !snapshot.isEnded && (snapshot.isPlaying || (snapshot.isLoading && shouldPlay))

/** Back leaves a video that is playing in the small window; a paused one is closed. */
internal fun PlayerScreenRuntime.goesToMiniPlayerOnBack(party: Boolean): Boolean =
    // With a remote, Back means out of the video; the small window has its own button.
    !com.nuvio.app.tv.TvMode.on && isPlayingForBack(playbackSnapshot, shouldPlay) && canMoveToMiniPlayer(party)

internal fun PlayerScreenRuntime.leavePlayer(party: Boolean) {
    flushWatchProgress()
    if (goesToMiniPlayerOnBack(party)) miniPlayerSession()?.let(MiniPlayer::show)
    args.onBack()
}

/** What the full player is showing now, for the floating one. */
internal fun PlayerScreenRuntime.miniPlayerSession(): MiniPlayerSession? {
    val surface = surface ?: return null
    val source = surface.source ?: return null
    val live = isContinuousLivePlayback
    return MiniPlayerSession(
        id = MiniPlayer.nextSessionId(),
        launch = launchNow().resumedAt(playbackSnapshot.positionMs.takeUnless { live }),
        progress = playbackSession,
        live = live,
        surface = surface,
        source = source,
        state = PlayerCarriedState(this),
        playing = shouldPlay,
        snapshot = playbackSnapshot,
    )
}

/** What is playing, as it would be opened again. Without where it is, and without its torrent. */
internal fun PlayerScreenRuntime.launchNow(): PlayerLaunch = PlayerLaunch(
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

/**
 * The floating player over the app. [fullPlayerGone] is false while a full player is still closing;
 * the video is already here then, but picture-in-picture still belongs to that player.
 * In Android's picture-in-picture it fills the window.
 */
@Composable
internal fun MiniPlayerHost(
    fullPlayerGone: Boolean,
    activeProfileId: Int?,
    onExpand: (PlayerLaunch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = MiniPlayer.session ?: MiniPlayer.expanding ?: return
    LaunchedEffect(session.id, activeProfileId) {
        if (activeProfileId != null && activeProfileId != session.launch.profileId) MiniPlayer.close()
    }
    val expanding = MiniPlayer.expanding === session
    LaunchedEffect(session.id, expanding) {
        if (!expanding) return@LaunchedEffect
        // The full player normally takes it within a few frames.
        delay(ExpandTimeoutMs)
        MiniPlayer.expanded(session)
    }
    key(session.id) { FloatingPlayer(session, fullPlayerGone, onExpand, modifier) }
}

@Composable
private fun FloatingPlayer(
    session: MiniPlayerSession,
    fullPlayerGone: Boolean,
    onExpand: (PlayerLaunch) -> Unit,
    modifier: Modifier,
) {
    val launch = session.launch
    val isInPip = rememberIsInPictureInPicture()
    val failedText = stringResource(Res.string.mini_player_failed)
    val snapshot = session.snapshot
    var dragged by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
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
    LaunchedEffect(session.id) {
        SleepTimer.stops.collect {
            session.playing = false
            session.surface.controller?.pause()
            showSleepTimerStopped()
        }
    }
    LaunchedEffect(snapshot.isEnded) {
        if (!snapshot.isEnded) return@LaunchedEffect
        SleepTimer.onEnded(launch.videoId)
        MiniPlayer.close()
    }
    if (fullPlayerGone) ManagePlayerPictureInPicture(
        isPlaying = snapshot.isPlaying,
        videoSize = IntSize(snapshot.videoWidth, snapshot.videoHeight),
    )

    // No BoxWithConstraints: its content is composed during layout, too late to receive the engine
    // in the frame the full player lets go of it.
    Box(
        modifier = modifier.fillMaxSize()
            .onSizeChanged { bounds = it }
            .then(if (isInPip) Modifier.background(Color.Black) else Modifier),
    ) {
        val density = LocalDensity.current
        val margin = 12.dp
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
                .layout { measurable, constraints ->
                    val width = minOf((constraints.maxWidth * CardWidthFraction).roundToInt(), MaxCardWidth.roundToPx())
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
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
                session.surface.Content(MiniPlayer, PlayerSurfaceView(
                    source = session.source,
                    lifecycleOwner = appLifecycleOwner(),
                    modifier = Modifier.fillMaxSize(),
                    playWhenReady = session.playing,
                    resizeMode = PlayerResizeMode.Fit,
                    onInitialPositionHandled = { _, _ -> },
                    onControllerReady = { session.surface.controller = it },
                    onSnapshot = { MiniPlayer.update(session, it) },
                    onError = { message ->
                        if (message != null) {
                            NuvioToastController.show(failedText)
                            MiniPlayer.close()
                        }
                    },
                ))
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
                val playing = snapshot.isPlaying || (snapshot.isLoading && session.playing)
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
                        if (com.nuvio.app.tv.TvMode.on) Text(stringResource(Res.string.tv_back_closes), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
                        else if (line.isNotBlank()) Text(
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
                            session.playing = !playing
                            if (session.playing) session.surface.controller?.play() else session.surface.controller?.pause()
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

private const val CardWidthFraction = 0.56f
private val MaxCardWidth = 260.dp
private const val ExpandTimeoutMs = 5_000L
private const val ProgressSaveIntervalMs = 10_000L
