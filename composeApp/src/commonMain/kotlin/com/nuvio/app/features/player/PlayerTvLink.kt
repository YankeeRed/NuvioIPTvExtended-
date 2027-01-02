package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.tv.link.Playing
import com.nuvio.app.tv.link.TvCant
import com.nuvio.app.tv.link.TvLinkPhone
import com.nuvio.app.tv.link.TvLinkPlan
import com.nuvio.app.tv.link.TvLinkPlayer
import com.nuvio.app.tv.link.TvVideo
import com.nuvio.app.tv.link.cantGoToTv
import com.nuvio.app.tv.link.forTv
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.tvlink_cant_file
import nuvio.composeapp.generated.resources.tvlink_cant_portal
import org.jetbrains.compose.resources.getString

private fun PlayerScreenRuntime.videoNow(): PlayerLaunch = launchNow()
    .copy(
        torrentInfoHash = activeTorrentInfoHash, torrentFileIdx = activeTorrentFileIdx, torrentFilename = activeTorrentFilename,
        torrentTrackers = activeTorrentTrackers, stalkerMediaPolicy = activeStalkerMediaPolicy,
    )
    .resumedAt(playbackSnapshot.positionMs.takeUnless { isContinuousLivePlayback })

private fun PlayerScreenRuntime.forTv(): TvVideo = videoNow().forTv(
    live = isContinuousLivePlayback,
    // Nothing on here means nothing on there either, whatever the TV would pick itself.
    tracks = currentTrackPreference()?.let { if (it.subtitleType == null) it.copy(subtitleType = PersistedSubtitleSelectionType.DISABLED) else it }?.forTv(),
)

/** Goes on with this on the TV, from where it is by then. */
internal fun PlayerScreenRuntime.playOnTv() {
    when (val cant = videoNow().cantGoToTv(isContinuousLivePlayback)) {
        null -> TvLinkPhone.open(TvLinkPlan(liveTitleOr(title), video = { forTv() }) {
            flushWatchProgress()
            args.onBack()
        })
        else -> scope.launch { NuvioToastController.show(getString(if (cant == TvCant.ON_PHONE) Res.string.tvlink_cant_file else Res.string.tvlink_cant_portal)) }
    }
}

/** On the TV: tells the phone what plays, and does what it asks. */
@Composable
internal fun PlayerScreenRuntime.TvLinkPlayerLink() {
    LaunchedEffect(Unit) {
        snapshotFlow {
            val live = isContinuousLivePlayback
            val episode = activeEpisodeNumber?.let { number -> "S${activeSeasonNumber ?: 1}E$number" + activeEpisodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty() }
            Playing(
                title = liveTitleOr(title), line = episode ?: activeStreamSubtitle?.takeIf { live }, poster = poster ?: logo,
                on = playbackSnapshot.isPlaying, live = live, positionMs = playbackSnapshot.positionMs / 1000 * 1000, durationMs = playbackSnapshot.durationMs,
            )
        }.collect { TvLinkPlayer.now.value = it }
    }
    DisposableEffect(Unit) { onDispose { TvLinkPlayer.now.value = null } }
    LaunchedEffect(Unit) { TvLinkPlayer.seeks.collect { if (!isContinuousLivePlayback) jumpTo(it) } }
    // The audio and subtitles it had on the phone, once the video has told what there is.
    val controller = playerController
    LaunchedEffect(controller, playbackSnapshot.isLoading) {
        if (controller == null || playbackSnapshot.isLoading) return@LaunchedEffect
        val preference = TvLinkPlayer.take(activeTorrentInfoHash ?: activeSourceUrl)?.preference() ?: return@LaunchedEffect
        pendingEngineSwitchTrackPreference = PendingEngineSwitchTrackPreference(
            sourceIdentity = activePlaybackIdentity, capturedController = null, targetEngine = controller.playbackEngine ?: AndroidPlaybackEngine.Auto,
            preference = preference, hasAudioSelection = preference.hasAudio, hasSubtitleSelection = preference.subtitleType != null,
        )
    }
}
