package com.nuvio.app.features.streams

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.ui.ArtworkBackdrop
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.LocalOnBackdrop
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioBottomSheetActionRow
import com.nuvio.app.core.ui.NuvioBottomSheetDivider
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.backdropControlColor
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.featherArtwork
import com.nuvio.app.core.ui.rememberArtworkBackdrop
import com.nuvio.app.features.downloads.DownloadSource
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.isSupportedDownloadUrl
import com.nuvio.app.features.downloads.resolveDownloadSource
import com.nuvio.app.features.livetv.ondemand.OnDemandStreams
import com.nuvio.app.features.livetv.ondemand.rememberPlaylistDownloadAction
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.shimmer
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.centeredVerticalBarPadding
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DebridMagnetBuilder
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.p2p.P2pVpnCover
import com.nuvio.app.features.p2p.P2pVpnWarning
import com.nuvio.app.features.p2p.P2pVpnWarningDialog
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.watchedItemKeys
import com.nuvio.app.navigation.LocalUseNativeNavigation
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.i18n.localizedEpisodeTitle

// ---------------------------------------------------------------------------
// Streams Screen
// ---------------------------------------------------------------------------

@Composable
fun StreamsScreen(
    type: String,
    videoId: String,
    parentMetaId: String,
    parentMetaType: String,
    title: String,
    logo: String? = null,
    poster: String? = null,
    background: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeThumbnail: String? = null,
    resumePositionMs: Long? = null,
    resumeProgressFraction: Float? = null,
    manualSelection: Boolean = false,
    startFromBeginning: Boolean = false,
    showLoadingScreen: Boolean = false,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit = { _, _, _ -> },
    onStreamActionOpen: (
        stream: StreamItem,
        openExternally: Boolean,
        resumePositionMs: Long?,
        resumeProgressFraction: Float?,
    ) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    downloadMode: Boolean = false,
    onDownloadSourcePicked: ((StreamItem) -> Unit)? = null,
) {
    val useNativeNavigation = LocalUseNativeNavigation.current
    val repositoryState by StreamsRepository.uiState.collectAsStateWithLifecycle()
    val manualRequest = manualSelection || downloadMode
    val streamDisplaySettings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val playerSettings by remember {
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val debridSettings by remember {
        DebridSettingsRepository.ensureLoaded()
        DebridSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchProgressUiState by remember {
        WatchProgressRepository.ensureLoaded()
        WatchProgressRepository.uiState
    }.collectAsStateWithLifecycle()
    val metaScreenSettings by remember {
        MetaScreenSettingsRepository.ensureLoaded()
        MetaScreenSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedUiState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    remember {
        DownloadsRepository.ensureLoaded()
    }
    val isEpisode = seasonNumber != null && episodeNumber != null
    val clipboardManager = LocalClipboardManager.current
    val streamLinkCopiedText = stringResource(Res.string.streams_link_copied)
    val noDirectStreamLinkText = stringResource(Res.string.streams_no_direct_link)
    var streamActionsTarget by remember(videoId) { mutableStateOf<StreamItem?>(null) }
    val downloadScope = rememberCoroutineScope()
    val downloadProfileId = remember(videoId) { ProfileRepository.activeProfileId }
    val playlistDownload = rememberPlaylistDownloadAction(videoId, title, poster)
    val playlistDownloadUnavailable = stringResource(Res.string.playlist_download_unavailable)
    val uiState = if (downloadMode) {
        val request = StreamsRepository.requestToken(type, videoId, seasonNumber, episodeNumber, manualRequest)
        if (repositoryState.requestToken != request) {
            StreamsUiState(isAnyLoading = true)
        } else {
            val canDownloadPlaylist = playlistDownload != null
            remember(repositoryState, canDownloadPlaylist, debridSettings) {
                repositoryState.copy(groups = repositoryState.groups.map { group ->
                    group.copy(streams = group.streams.filter { stream ->
                        if (OnDemandStreams.isOnDemandGroup(stream.addonId)) {
                            canDownloadPlaylist && stream.playlistDownloadUid != null &&
                                (!isEpisode || stream.playlistDownloadEpisodeId != null) &&
                                (stream.playableDirectUrl?.isSupportedDownloadUrl() == true ||
                                    (stream.stalkerStream != null && com.nuvio.app.features.livetv.ondemand.playlistPortalDownloadsSupported()))
                        } else {
                            stream.playableDirectUrl?.isSupportedDownloadUrl() == true ||
                                DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)
                        }
                    })
                })
            }
        }
    } else {
        repositoryState
    }
    val episodeProgress = watchProgressUiState.progressForVideo(
        videoId = videoId,
        parentMetaId = parentMetaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
    )
    val resumeState = resolveStreamResumeState(
        progress = episodeProgress,
        initialPositionMs = resumePositionMs,
        initialProgressFraction = resumeProgressFraction,
        startFromBeginning = startFromBeginning,
    )
    val effectiveResumePositionMs = resumeState.positionMs.takeUnless { downloadMode }
    val effectiveResumeProgressFraction = resumeState.progressFraction.takeUnless { downloadMode }

    LaunchedEffect(type, videoId, seasonNumber, episodeNumber, manualRequest, downloadMode) {
        com.nuvio.app.features.livetv.ondemand.OnDemandStreams.rememberTitle(parentMetaId, videoId, title)
        StreamsRepository.load(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            season = seasonNumber,
            episode = episodeNumber,
            manualSelection = manualRequest,
        )
        if (downloadMode) StreamsRepository.selectFilter(null)
    }

    val heroArtwork = episodeThumbnail?.takeIf { isEpisode && it.isNotBlank() }
        ?: background?.takeIf { it.isNotBlank() }
        ?: poster?.takeIf { it.isNotBlank() }
    val isEpisodeWatched = episodeProgress?.isEffectivelyCompleted == true || watchedItemKeys(
        type = parentMetaType,
        id = parentMetaId,
        season = seasonNumber,
        episode = episodeNumber,
    ).any(watchedUiState.watchedKeys::contains)
    val blurEpisodeThumbnail = metaScreenSettings.blurUnwatchedEpisodes &&
        isEpisode &&
        !isEpisodeWatched &&
        !episodeThumbnail.isNullOrBlank()
    val reloadStreams: () -> Unit = {
        StreamsRepository.reload(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            season = seasonNumber,
            episode = episodeNumber,
            manualSelection = manualRequest,
        )
    }

    if (showLoadingScreen) return

    var vpnWarning by remember { mutableStateOf<Pair<P2pVpnCover, () -> Unit>?>(null) }

    /** Runs [start] at once, or after the VPN warning when [torrent] and no VPN covers it. */
    fun warnFirst(torrent: Boolean, start: () -> Unit) {
        P2pSettingsRepository.ensureLoaded()
        val allowed = P2pSettingsRepository.isVisible && P2pSettingsRepository.uiState.value.p2pEnabled
        val reason = if (torrent && allowed) P2pVpnWarning.reason(isAutoPlay = false) else null
        if (reason == null) start() else vpnWarning = reason to start
    }

    vpnWarning?.let { (reason, start) ->
        P2pVpnWarningDialog(
            reason = reason,
            onContinue = {
                vpnWarning = null
                start()
            },
            onDismiss = { vpnWarning = null },
        )
    }

    fun enqueueDownload(stream: StreamItem) {
        if (ProfileRepository.activeProfileId != downloadProfileId) return
        val result = DownloadsRepository.enqueueFromStream(
            contentType = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            parentMetaType = parentMetaType,
            title = title,
            logo = logo,
            poster = poster,
            background = background,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            episodeThumbnail = episodeThumbnail,
            stream = stream,
        )
        NuvioToastController.show(result.toastMessage())
    }

    fun downloadStream(stream: StreamItem) {
        if (ProfileRepository.activeProfileId != downloadProfileId) return
        if (playlistDownload != null && OnDemandStreams.isOnDemandGroup(stream.addonId)) {
            val uid = stream.playlistDownloadUid
            if (uid == null) NuvioToastController.show(playlistDownloadUnavailable)
            else playlistDownload(uid, stream.playlistDownloadEpisodeId)
        } else {
            downloadScope.launch {
                when (val source = resolveDownloadSource(stream, seasonNumber, episodeNumber)) {
                    is DownloadSource.Ready -> warnFirst(
                        torrent = source.stream.playableDirectUrl == null && source.stream.p2pInfoHash != null,
                    ) { enqueueDownload(source.stream) }
                    is DownloadSource.Failed -> source.message?.let { NuvioToastController.show(it) }
                }
            }
        }
    }

    val selectStream: (StreamItem, Long?, Float?) -> Unit = if (downloadMode) {
        { stream, _, _ ->
            // A playlist's file asks for a folder first, so it can't wait in the list of picks.
            if (onDownloadSourcePicked == null || OnDemandStreams.isOnDemandGroup(stream.addonId)) downloadStream(stream)
            else warnFirst(
                torrent = !debridSettings.canResolvePlayableLinks &&
                    stream.playableDirectUrl == null && stream.p2pInfoHash != null,
            ) { onDownloadSourcePicked(stream) }
        }
    } else {
        { stream, positionMs, fraction ->
            com.nuvio.app.features.streams.useful.AddonUsefulness.picked(ProfileRepository.activeProfileId, stream)
            onStreamSelected(stream, positionMs, fraction)
        }
    }

    TicketStreamsTheme(listOf(background, poster, heroArtwork)) { BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isTabletLayout = maxWidth >= 768.dp

        if (isTabletLayout) {
            TabletStreamsLayout(
                isEpisode = isEpisode,
                title = title,
                logo = logo,
                poster = poster,
                background = background,
                episodeThumbnail = episodeThumbnail,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                uiState = uiState,
                debridEnabled = debridSettings.canResolvePlayableLinks,
                appendInstantServiceToDefaultName = debridSettings.canResolvePlayableLinks && !debridSettings.hasCustomStreamFormatting,
                resumePositionMs = effectiveResumePositionMs,
                resumeProgressFraction = effectiveResumeProgressFraction,
                onStreamSelected = selectStream,
                onStreamLongPress = { stream -> streamActionsTarget = stream },
                onRefresh = reloadStreams,
                downloadMode = downloadMode,
            )
        } else {
            MobileStreamsLayout(
                facts = if (LocalTicketLook.current) rememberSourceFacts(parentMetaType, parentMetaId, seasonNumber, episodeNumber) else null,
                durationMs = episodeProgress?.durationMs?.takeIf { it > 0L },
                isEpisode = isEpisode,
                backgroundMode = streamDisplaySettings.backgroundMode,
                title = title,
                logo = logo,
                heroArtwork = heroArtwork,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                blurEpisodeThumbnail = blurEpisodeThumbnail,
                uiState = uiState,
                debridEnabled = debridSettings.canResolvePlayableLinks,
                appendInstantServiceToDefaultName = debridSettings.canResolvePlayableLinks && !debridSettings.hasCustomStreamFormatting,
                resumePositionMs = effectiveResumePositionMs,
                resumeProgressFraction = effectiveResumeProgressFraction,
                onStreamSelected = selectStream,
                onStreamLongPress = { stream -> streamActionsTarget = stream },
                onRefresh = reloadStreams,
                downloadMode = downloadMode,
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(LocalVerticalBarPadding.current)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(start = 12.dp, top = if (useNativeNavigation) 52.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NuvioBackButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp),
                containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                contentColor = MaterialTheme.colorScheme.onBackground,
            )
        }


        StreamActionsSheet(
            stream = streamActionsTarget,
            externalPlayerEnabled = playerSettings.externalPlayerEnabled,
            onDismiss = { streamActionsTarget = null },
            onCopyLink = { stream ->
                val directUrl = stream.playableDirectUrl ?: stream.externalOpenUrl
                if (!directUrl.isNullOrBlank()) {
                    clipboardManager.setText(AnnotatedString(directUrl))
                    NuvioToastController.show(streamLinkCopiedText)
                } else if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
                    downloadScope.launch {
                        val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                            stream = stream,
                            season = seasonNumber,
                            episode = episodeNumber,
                        )
                        when (resolved) {
                            is DirectDebridPlayableResult.Success -> {
                                val resolvedUrl = resolved.stream.playableDirectUrl
                                if (!resolvedUrl.isNullOrBlank()) {
                                    clipboardManager.setText(AnnotatedString(resolvedUrl))
                                    NuvioToastController.show(streamLinkCopiedText)
                                } else {
                                    NuvioToastController.show(noDirectStreamLinkText)
                                }
                            }
                            else -> {
                                val message = resolved.toastMessage()
                                if (message != null) {
                                    NuvioToastController.show(message)
                                }
                            }
                        }
                    }
                } else {
                    NuvioToastController.show(noDirectStreamLinkText)
                }
            },
            onDownload = ::downloadStream,
            onOpen = { stream, openExternally ->
                onStreamActionOpen(
                    stream,
                    openExternally,
                    effectiveResumePositionMs,
                    effectiveResumeProgressFraction,
                )
            },
        )
    } }
}

@Composable
internal fun DownloadSourceHeading() {
    if (LocalTicketLook.current) return TicketTitle(stringResource(Res.string.streams_download_choose_source), 25.sp, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
    Text(
        text = stringResource(Res.string.streams_download_choose_source),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun MobileStreamsLayout(
    isEpisode: Boolean,
    backgroundMode: StreamBackgroundMode,
    title: String,
    logo: String?,
    heroArtwork: String?,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    blurEpisodeThumbnail: Boolean,
    uiState: StreamsUiState,
    debridEnabled: Boolean,
    appendInstantServiceToDefaultName: Boolean,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit,
    onStreamLongPress: (StreamItem) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    downloadMode: Boolean = false,
    facts: String? = null,
    durationMs: Long? = null,
) {
    val ticket = LocalTicketLook.current
    val cinematic = backgroundMode == StreamBackgroundMode.Cinematic && heroArtwork != null
    Box(modifier = modifier.fillMaxSize()) {
        if (cinematic) {
            ArtworkBackdrop(image = rememberArtworkBackdrop(heroArtwork))
        }

        CompositionLocalProvider(LocalOnBackdrop provides cinematic) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (ticket) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        EpisodeHeaderArtwork(heroArtwork, cinematic = cinematic, blurred = blurEpisodeThumbnail, modifier = Modifier.matchParentSize())
                        TicketStreamsHeader(
                            season = seasonNumber, episode = episodeNumber, show = title, logo = logo, facts = facts,
                            name = (episodeTitle ?: title).let { localizedEpisodeTitle(it, episodeNumber) ?: it },
                        )
                    }
                } else if (isEpisode && seasonNumber != null && episodeNumber != null) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        EpisodeHeaderArtwork(
                            imageUrl = heroArtwork,
                            cinematic = cinematic,
                            blurred = blurEpisodeThumbnail,
                            modifier = Modifier.matchParentSize(),
                        )
                        EpisodeHeroBlock(
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            episodeTitle = episodeTitle ?: title,
                            showTitle = title,
                        )
                    }
                } else {
                    MovieHeroBlock(
                        title = title,
                        logo = logo,
                    )
                }
                if ((resumePositionMs != null && resumePositionMs > 0L) || (resumeProgressFraction != null && resumeProgressFraction > 0f)) {
                    ResumeBanner(
                        positionMs = resumePositionMs,
                        progressFraction = resumeProgressFraction,
                        durationMs = durationMs,
                        modifier = Modifier.padding(horizontal = if (ticket) 16.dp else 12.dp, vertical = 4.dp),
                    )
                }
                if (downloadMode) DownloadSourceHeading()
                ProviderFilterRow(
                    groups = uiState.groups,
                    selectedFilter = uiState.selectedFilter,
                    onFilterSelected = { addonId -> StreamsRepository.selectFilter(addonId) },
                    onRefresh = onRefresh,
                )
                StreamList(
                    uiState = uiState,
                    debridEnabled = debridEnabled,
                    appendInstantServiceToDefaultName = appendInstantServiceToDefaultName,
                    onStreamSelected = onStreamSelected,
                    onStreamLongPress = onStreamLongPress,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = resumeProgressFraction,
                    modifier = Modifier.weight(1f),
                    downloadMode = downloadMode,
                )
            }
        }
    }
}

internal data class StreamResumeState(
    val positionMs: Long? = null,
    val progressFraction: Float? = null,
)

internal fun resolveStreamResumeState(
    progress: WatchProgressEntry?,
    initialPositionMs: Long?,
    initialProgressFraction: Float?,
    startFromBeginning: Boolean,
): StreamResumeState {
    if (startFromBeginning || progress?.isResumable == false) return StreamResumeState()
    val fraction = (if (progress != null) progress.progressPercent?.div(100f) else initialProgressFraction)
        ?.takeIf { it > 0f }?.coerceIn(0f, 1f)
    val position = if (fraction != null) null
        else (progress?.lastPositionMs ?: initialPositionMs)?.takeIf { it > 0L }
    return StreamResumeState(positionMs = position, progressFraction = fraction)
}

@Composable
internal fun ResumeBanner(
    positionMs: Long?,
    progressFraction: Float? = null,
    modifier: Modifier = Modifier,
    durationMs: Long? = null,
) {
    val resumeText = when {
        progressFraction != null && progressFraction > 0f -> stringResource(
            Res.string.streams_resume_from_percent,
            (progressFraction * 100f).roundToInt(),
        )
        positionMs != null && positionMs > 0L -> stringResource(
            Res.string.streams_resume_from_time,
            positionMs.toPlaybackClock(),
        )
        else -> null
    } ?: return

    if (LocalTicketLook.current) {
        val done = progressFraction?.takeIf { it > 0f } ?: if (positionMs != null && durationMs != null) positionMs.toFloat() / durationMs else null
        val left = if (done == null || durationMs == null) null else ((1f - done.coerceIn(0f, 1f)) * durationMs / 60_000f).roundToInt().coerceAtLeast(1)
        return TicketResume(resumeText, done, left, modifier)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(backdropControlColor(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = resumeText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------------------
// Movie Hero
// ---------------------------------------------------------------------------

@Composable
private fun MovieHeroBlock(
    title: String,
    logo: String?,
    modifier: Modifier = Modifier,
) {
    var logoLoadError by remember(logo) { mutableStateOf(false) }
    val logoUrl = logo?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(centeredVerticalBarPadding())
            .height(140.dp)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        contentAlignment = Alignment.Center,
    ) {
        if (logoUrl != null && !logoLoadError) {
            AsyncImage(
                model = logoUrl,
                contentDescription = title,
                modifier = Modifier
                    .height(80.dp)
                    .fillMaxWidth(0.85f),
                contentScale = ContentScale.Fit,
                onError = { logoLoadError = true },
            )
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun EpisodeHeaderArtwork(
    imageUrl: String?,
    cinematic: Boolean,
    blurred: Boolean,
    modifier: Modifier,
) {
    val ticket = LocalTicketLook.current
    val scope = rememberCoroutineScope()
    if (cinematic && blurred) return
    Box(modifier = if (cinematic) modifier.featherArtwork() else modifier) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                onSuccess = { state -> if (ticket) scope.launch { HomeTicketColors.learn(imageUrl, state.result.image) } },
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurred) Modifier.blur(18.dp) else Modifier),
                contentScale = ContentScale.Crop,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (cinematic) 0.34f else 0.1f)),
        )

        if (!cinematic) {
            val background = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.58f to Color.Transparent,
                            0.8f to Color.Black.copy(alpha = 0.42f),
                            0.93f to background.copy(alpha = 0.84f),
                            1.0f to background,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun EpisodeHeroBlock(
    seasonNumber: Int,
    episodeNumber: Int,
    episodeTitle: String,
    showTitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(LocalVerticalBarPadding.current)
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text = stringResource(Res.string.streams_episode_badge, seasonNumber, episodeNumber),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = localizedEpisodeTitle(episodeTitle, episodeNumber) ?: episodeTitle,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = showTitle,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Stream List
// ---------------------------------------------------------------------------

@Composable
internal fun StreamList(
    uiState: StreamsUiState,
    debridEnabled: Boolean,
    appendInstantServiceToDefaultName: Boolean,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit,
    onStreamLongPress: (StreamItem) -> Unit,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    modifier: Modifier = Modifier,
    downloadMode: Boolean = false,
) {
    // Sort sources › Best quality first: every link ranked by the Quality rules (one list for all
    // sources, or within the source picked).
    val qualityState by com.nuvio.app.features.streams.quality.QualitySettings.state.collectAsStateWithLifecycle()
    val bestFirstLabel = stringResource(Res.string.stream_sort_best_first)
    val filters = StreamFilters.picked
    val foundGroups = uiState.filteredGroups
    val sourceGroups = remember(foundGroups, filters) { StreamFilters.applyToGroups(foundGroups, filters) }
    var showBigger by rememberSaveable { mutableStateOf(false) }
    val smallGroups = rememberSmallEnough(sourceGroups, showBigger)
    val tooBig = if (smallGroups === sourceGroups) 0 else sourceGroups.sumOf { it.streams.size } - smallGroups.sumOf { it.streams.size }
    val filteredGroups = remember(smallGroups, qualityState, uiState.selectedFilter) {
        if (qualityState.listSort != com.nuvio.app.features.streams.quality.StreamListSort.BEST_QUALITY_FIRST) smallGroups
        else com.nuvio.app.features.streams.quality.StreamQualityRank.sortGroups(smallGroups, combined = uiState.selectedFilter == null, label = bestFirstLabel, settings = qualityState)
    }
    val hasGroups = filteredGroups.isNotEmpty()
    val hasAnyStreams = filteredGroups.any { it.streams.isNotEmpty() }
    val anyLoading = filteredGroups.any { it.isLoading }
    val torrentNotSupportedText = stringResource(Res.string.streams_torrent_not_supported)
    val markBad = rememberBadSourceMark()
    val fetchingText = stringResource(Res.string.streams_fetching)
    val findingStreamsText = stringResource(Res.string.streams_finding_streams)
    val checkingMoreAddonsText = stringResource(Res.string.streams_checking_more_addons)
    val formatStreamSize = rememberStreamSizeLabelFormat()
    val ticket = LocalTicketLook.current
    val best = if (ticket) rememberBestSource(filteredGroups, uiState.isAnyLoading || anyLoading, qualityState) else null
    val sharedStream = LocalSharedStream.current.takeUnless { downloadMode }
    val streamBadgeSettings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    // As on TV, picking another addon filter starts at the top of its results. Only a change of
    // filter does it, so the position kept when coming back from the player stays.
    var shownFilter by remember { mutableStateOf(uiState.selectedFilter) }
    LaunchedEffect(uiState.selectedFilter) {
        if (uiState.selectedFilter == shownFilter) return@LaunchedEffect
        shownFilter = uiState.selectedFilter
        listState.scrollToItem(0)
    }
    var shownWith by remember { mutableStateOf(filters) }
    LaunchedEffect(filters) {
        if (filters == shownWith) return@LaunchedEffect
        shownWith = filters
        listState.scrollToItem(0)
    }

    CompositionLocalProvider(LocalStreamSizeLabelFormat provides formatStreamSize) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = if (ticket) 16.dp else 12.dp,
            vertical = if (ticket) 4.dp else 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        sharedStream?.let { shared ->
            item(key = "shared_stream") {
                Column {
                    StreamSectionHeader(
                        addonName = shared.label,
                        isLoading = false,
                        fetchingText = fetchingText,
                    )
                    if (ticket) TicketStreamCard(shared.stream, outlined = true, showAddonLogo = streamBadgeSettings.showAddonLogo, badgePlacement = streamBadgeSettings.badgePlacement, onClick = { onStreamSelected(shared.stream, resumePositionMs, resumeProgressFraction) })
                    else StreamCard(
                        stream = shared.stream,
                        enabled = true,
                        appendInstantServiceToDefaultName = false,
                        showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                        showAddonLogo = streamBadgeSettings.showAddonLogo,
                        badgePlacement = streamBadgeSettings.badgePlacement,
                        onClick = { onStreamSelected(shared.stream, resumePositionMs, resumeProgressFraction) },
                        outlined = true,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
        when {
            !hasAnyStreams && ((hasGroups && anyLoading) || (downloadMode && uiState.isAnyLoading)) -> {
                item {
                    LoadingStateBlock(findingStreamsText = findingStreamsText)
                }
            }

            !hasAnyStreams && foundGroups.any { it.streams.isNotEmpty() } -> {
                item(key = "filters-hide-all") { StreamFiltersHideAll() }
            }

            !hasAnyStreams && !uiState.isAnyLoading -> {
                item {
                    EmptyStateBlock(reason = uiState.emptyStateReason, downloadMode = downloadMode)
                }
            }

            else -> {
                uiState.sourceNotice?.let { notice ->
                    item(key = "source-notice") {
                        Text(
                            text = stringResource(
                                if (notice == StreamsSourceNotice.AddonsRetrying) Res.string.streams_notice_addons_retrying
                                else Res.string.streams_notice_addons_failed
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                }
                if (tooBig > 0) item(key = "mobile-data-limit") { BiggerSourcesHidden(tooBig) { showBigger = true } }
                filteredGroups.forEachIndexed { groupIndex, group ->
                    streamSection(
                        sectionKey = streamSectionRenderKey(groupIndex = groupIndex, group = group),
                        group = group,
                        showHeader = uiState.selectedFilter == null,
                        debridEnabled = debridEnabled,
                        appendInstantServiceToDefaultName = appendInstantServiceToDefaultName,
                        showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                        showAddonLogo = streamBadgeSettings.showAddonLogo,
                        badgePlacement = streamBadgeSettings.badgePlacement,
                        torrentNotSupportedText = torrentNotSupportedText,
                        markBad = markBad,
                        fetchingText = fetchingText,
                        onStreamSelected = onStreamSelected,
                        onStreamLongPress = onStreamLongPress,
                        resumePositionMs = resumePositionMs,
                        resumeProgressFraction = resumeProgressFraction,
                        downloadMode = downloadMode,
                        best = best,
                    )
                }
                if (anyLoading) {
                    item {
                        FooterLoadingBlock(checkingMoreAddonsText = checkingMoreAddonsText)
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(nuvioSafeBottomPadding(80.dp)))
                }
            }
        }
    }
    }
}

private fun LazyListScope.streamSection(
    sectionKey: String,
    group: AddonStreamGroup,
    showHeader: Boolean,
    debridEnabled: Boolean,
    appendInstantServiceToDefaultName: Boolean,
    showFileSizeBadges: Boolean,
    showAddonLogo: Boolean,
    badgePlacement: StreamBadgePlacement,
    torrentNotSupportedText: String,
    markBad: (StreamItem) -> Unit,
    fetchingText: String,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit,
    onStreamLongPress: (StreamItem) -> Unit,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    downloadMode: Boolean,
    best: StreamItem?,
) {
    if (group.streams.isEmpty() && !group.isLoading) return

    if (showHeader) {
        item(key = "header_$sectionKey") {
            StreamSectionHeader(
                addonName = group.addonName,
                isLoading = group.isLoading,
                fetchingText = fetchingText,
                streams = group.streams,
            )
        }
    }

    val streamsBySource = group.streams.groupBy { stream ->
        stream.sourceName?.takeIf { it.isNotBlank() } ?: stream.addonName
    }
    val sortedSources = streamsBySource.keys.sortedBy { it.lowercase() }
    val showSourceHeaders = sortedSources.size > 1

    sortedSources.forEachIndexed { sourceIndex, sourceName ->
        val sourceStreams = streamsBySource[sourceName].orEmpty()
        if (showSourceHeaders) {
            item(key = "source_${sectionKey}_$sourceIndex") {
                StreamSourceHeader(sourceName = sourceName)
            }
        }

        itemsIndexed(
            items = sourceStreams,
            key = { index, stream ->
                streamCardRenderKey(
                    sectionKey = sectionKey,
                    sourceIndex = sourceIndex,
                    itemIndex = index,
                    stream = stream,
                )
            },
        ) { _, stream ->
            val isSelectable = downloadMode || stream.isSelectableForPlayback(debridEnabled)
            val isUnsupportedTorrentStream =
                stream.needsLocalDebridResolve &&
                    !AppFeaturePolicy.p2pEnabled &&
                    !(debridEnabled && stream.isAddonDebridCandidate)
            StreamCard(
                stream = stream,
                ticket = LocalTicketLook.current,
                best = best != null && stream == best,
                enabled = isSelectable || isUnsupportedTorrentStream,
                appendInstantServiceToDefaultName = appendInstantServiceToDefaultName,
                showFileSizeBadges = showFileSizeBadges,
                showAddonLogo = showAddonLogo,
                badgePlacement = badgePlacement,
                onClick = {
                    if (isSelectable) {
                        onStreamSelected(stream, resumePositionMs, resumeProgressFraction)
                    } else if (isUnsupportedTorrentStream) {
                        NuvioToastController.show(torrentNotSupportedText)
                    }
                },
                onLongClick = if (downloadMode) ({ markBad(stream) }) else {
                    {
                        if (stream.playableDirectUrl != null || stream.shouldOpenExternally || stream.isAddonDebridCandidate || stream.cloudFileKey != null) {
                            onStreamLongPress(stream)
                        } else {
                            markBad(stream)
                        }
                    }
                },
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

internal fun streamSectionRenderKey(
    groupIndex: Int,
    group: AddonStreamGroup,
): String = "$groupIndex:${group.addonId}"

internal fun streamCardRenderKey(
    sectionKey: String,
    sourceIndex: Int,
    itemIndex: Int,
    stream: StreamItem,
): String = buildString {
    append(sectionKey)
    append(':')
    append(sourceIndex)
    append(':')
    append(itemIndex)
    append(':')
    append(stream.url ?: stream.infoHash ?: stream.clientResolve?.infoHash ?: stream.streamLabel)
    stream.externalUrl?.let {
        append(':')
        append(it)
    }
}

// ---------------------------------------------------------------------------
// Stream Section Header
// ---------------------------------------------------------------------------

@Composable
private fun StreamSectionHeader(
    addonName: String,
    isLoading: Boolean,
    fetchingText: String,
    modifier: Modifier = Modifier,
    streams: List<StreamItem> = emptyList(),
) {
    if (LocalTicketLook.current) return TicketSourcesHeading(addonName, streams, modifier) {
        if (isLoading) Text(fetchingText, Modifier.shimmer(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = addonName,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
        )
        AnimatedVisibility(visible = isLoading, enter = fadeIn(), exit = fadeOut()) {
            Text(
                text = fetchingText,
                modifier = Modifier.shimmer(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun StreamSourceHeader(
    sourceName: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = sourceName,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StreamActionsSheet(
    stream: StreamItem?,
    externalPlayerEnabled: Boolean,
    onDismiss: () -> Unit,
    onCopyLink: (StreamItem) -> Unit,
    onDownload: (StreamItem) -> Unit,
    onOpen: (StreamItem, openExternally: Boolean) -> Unit,
) {
    if (stream == null) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    NuvioModalBottomSheet(
        onDismissRequest = {
            coroutineScope.launch {
                dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
            }
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = nuvioSafeBottomPadding(16.dp)),
        ) {
            if (LocalTicketLook.current) TicketStreamCard(stream, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp), outlined = true)
            else Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stream.streamLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                stream.streamSubtitle
                    ?.takeIf { it.isNotBlank() }
                    ?.let { subtitle ->
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
            }

            NuvioBottomSheetDivider()
            val markBad = rememberBadSourceMark()
            val bad = remember(stream) { BadSources.isBad(stream) }
            NuvioBottomSheetActionRow(
                icon = if (bad) Icons.Rounded.ThumbUp else Icons.Rounded.Block,
                title = stringResource(if (bad) Res.string.source_bad_undo else Res.string.source_bad_mark),
                onClick = {
                    markBad(stream)
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
            NuvioBottomSheetActionRow(
                icon = Icons.Rounded.ContentCopy,
                title = stringResource(Res.string.streams_copy_link),
                onClick = {
                    onCopyLink(stream)
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
            val magnet = remember(stream) { DebridMagnetBuilder.forSharing(stream) }
            if (magnet != null) {
                val clipboard = LocalClipboardManager.current
                val copied = stringResource(Res.string.magnet_copied)
                NuvioBottomSheetActionRow(
                    icon = Icons.Rounded.ContentCopy,
                    title = stringResource(Res.string.magnet_copy),
                    onClick = {
                        clipboard.setText(AnnotatedString(magnet))
                        NuvioToastController.show(copied)
                        coroutineScope.launch {
                            dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                        }
                    },
                )
            }
            NuvioBottomSheetActionRow(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                title = stringResource(
                    if (externalPlayerEnabled) {
                        Res.string.streams_open_internal_player
                    } else {
                        Res.string.streams_open_external_player
                    },
                ),
                onClick = {
                    onOpen(stream, !externalPlayerEnabled)
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
            NuvioBottomSheetActionRow(
                icon = Icons.Rounded.Download,
                title = stringResource(Res.string.streams_download_file),
                onClick = {
                    onDownload(stream)
                    coroutineScope.launch {
                        dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                    }
                },
            )
        }
    }
}

private fun Long.toPlaybackClock(): String {
    val totalSeconds = (this / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        buildString {
            append(hours)
            append(':')
            append(minutes.toString().padStart(2, '0'))
            append(':')
            append(seconds.toString().padStart(2, '0'))
        }
    } else {
        buildString {
            append(minutes)
            append(':')
            append(seconds.toString().padStart(2, '0'))
        }
    }
}

// ---------------------------------------------------------------------------
// State blocks
// ---------------------------------------------------------------------------

@Composable
private fun LoadingStateBlock(
    findingStreamsText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = findingStreamsText,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .shimmer(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.primary,
        )
        repeat(4) {
            StreamCardSkeleton()
        }
    }
}

/** Sources were found, but none fits the filters. */
/** [groups] without what is too big for mobile data, while the phone is on it. */
@Composable
internal fun rememberSmallEnough(groups: List<AddonStreamGroup>, showBigger: Boolean): List<AddonStreamGroup> {
    val saved by com.nuvio.app.features.streams.quality.ConnectionQuality.limit.collectAsStateWithLifecycle()
    val limit = remember(saved) { com.nuvio.app.features.streams.quality.ConnectionQuality.now() }
    val known = remember(limit) { mutableMapOf<StreamItem, Boolean>() }
    return remember(groups, limit, showBigger) { if (showBigger) groups else limit.keepInGroups(groups, known) }
}

/** Says that the limit for mobile data hides [count] sources, with a way to see them anyway. */
@Composable
internal fun BiggerSourcesHidden(count: Int, modifier: Modifier = Modifier, onShow: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(Res.string.mobile_limit_hidden, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = onShow) { Text(stringResource(Res.string.mobile_limit_show)) }
    }
}

@Composable
internal fun StreamFiltersHideAll(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.stream_filter_hides_all),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        androidx.compose.material3.TextButton(onClick = StreamFilters::clear) {
            Text(stringResource(Res.string.stream_filter_clear))
        }
    }
}

@Composable
private fun EmptyStateBlock(
    reason: StreamsEmptyStateReason?,
    modifier: Modifier = Modifier,
    downloadMode: Boolean = false,
) {
    val title: String
    val message: String

    when (reason) {
        StreamsEmptyStateReason.NoAddonsInstalled,
        StreamsEmptyStateReason.NoCompatibleAddons -> {
            title = stringResource(Res.string.playback_unavailable)
            message = stringResource(Res.string.playback_unavailable_message)
        }

        StreamsEmptyStateReason.StreamFetchFailed -> {
            title = stringResource(Res.string.streams_empty_load_failed_title)
            message = stringResource(Res.string.streams_empty_load_failed_message)
        }

        StreamsEmptyStateReason.NoStreamsFound, null -> {
            title = if (downloadMode) stringResource(Res.string.streams_download_no_sources)
                else stringResource(Res.string.compose_player_no_streams_found)
            message = if (downloadMode) stringResource(Res.string.streams_download_no_sources_message)
                else stringResource(Res.string.streams_empty_no_streams_message)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SearchOff,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FooterLoadingBlock(
    checkingMoreAddonsText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = checkingMoreAddonsText,
            modifier = Modifier.shimmer(),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
