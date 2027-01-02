package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEvent
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.features.livetv.ui.LiveTvViewState
import com.nuvio.app.features.player.skip.internalSkipAction
import com.nuvio.app.tv.TvMode
import com.nuvio.app.tv.TvPlayerAction
import com.nuvio.app.tv.neighbour
import com.nuvio.app.tv.tvPlayerAction
import kotlinx.coroutines.delay

/** Keeps the remote where it is useful: on the picture, on the buttons while they show, or in the panel that opened. */
@Composable
internal fun PlayerScreenRuntime.TvPlayerFocus(video: FocusRequester, play: FocusRequester, panel: FocusRequester) {
    suspend fun goTo(place: FocusRequester) {
        // What it goes to may still be fading in.
        repeat(6) {
            delay(90)
            if (runCatching { place.requestFocus() }.getOrDefault(false)) return
        }
    }
    LaunchedEffect(controlsVisible, isPanelOpen, errorMessage != null) {
        goTo(if (isPanelOpen) panel else if (controlsVisible && errorMessage == null && !playerControlsLocked) play else video)
    }
    LaunchedEffect(tvPanelsOpened) { if (tvPanelsOpened > 0) goTo(panel) }
    PlatformBackHandler(enabled = controlsVisible && !isPanelOpen && errorMessage == null && playbackSnapshot.isPlaying) { controlsVisible = false }
}

/** Skip intro is asked for as long as its button shows by itself; after that OK brings up the controls again. */
@Composable
internal fun PlayerScreenRuntime.rememberTvSkipOffered(): Boolean {
    var fresh by remember { mutableStateOf(false) }
    LaunchedEffect(activeSkipInterval) {
        fresh = TvMode.on && activeSkipInterval != null
        delay(10_000)
        fresh = false
    }
    return fresh && !skipIntervalDismissed
}

internal fun PlayerScreenRuntime.skipActiveInterval() {
    val action = activeSkipInterval?.internalSkipAction(skipIntervals, playbackSnapshot.durationMs) ?: return
    val durationMs = playbackSnapshot.durationMs
    if (jumpTo(if (durationMs > 0L) action.targetMs.coerceAtMost(durationMs - 1) else action.targetMs)) skipIntervalDismissed = true
}

internal fun PlayerScreenRuntime.jumpTo(requestedMs: Long): Boolean {
    val seekMs = (if (isPartyControlLocked) ownSeekTarget(requestedMs) else requestedMs) ?: return false
    playerController?.seekTo(seekMs)
    scheduleProgressSyncAfterSeek()
    publishPartyPlayback(positionMs = seekMs)
    return true
}

internal fun PlayerScreenRuntime.onTvKey(event: KeyEvent, onVideo: Boolean, skipOffered: Boolean, ready: Boolean): Boolean {
    val nextOffered = showNextEpisodeCard && !nextEpisodeAutoPlaySearching && nextEpisodeInfo?.hasAired == true
    val action = tvPlayerAction(
        event, onVideo, live = isLiveTv,
        offered = errorMessage != null || stillWatchingCountdown != null || skipOffered || nextOffered,
    ) ?: return false
    if (playerControlsLocked) {
        // There is no finger to slide the lock open with.
        playerControlsLocked = false
        controlsVisible = true
        return true
    }
    when (action) {
        TvPlayerAction.STILL_HERE -> {
            controlsActivityTick++
            return false
        }
        TvPlayerAction.TOGGLE -> togglePlayback()
        TvPlayerAction.PLAY -> if (!playbackSnapshot.isPlaying) togglePlayback()
        TvPlayerAction.PAUSE -> if (playbackSnapshot.isPlaying) togglePlayback()
        TvPlayerAction.BACK_10 -> if (ready) seekBy(-10_000L) else return errorMessage == null
        TvPlayerAction.FORWARD_10 -> if (ready) seekBy(10_000L) else return errorMessage == null
        TvPlayerAction.CHANNEL_UP, TvPlayerAction.CHANNEL_DOWN -> {
            val step = if (action == TvPlayerAction.CHANNEL_UP) 1 else -1
            neighbour(LiveTvViewState.list.value.visible, { it.key == activeVideoId }, step)?.let { switchLiveChannel(it, null) }
        }
        TvPlayerAction.NEXT -> if (nextEpisodeInfo?.hasAired == true && !partyBlocksControl()) playNextEpisode() else return false
        // With an error on the screen the arrows go to its buttons.
        TvPlayerAction.SHOW_CONTROLS -> if (errorMessage != null) return false else controlsVisible = true
        TvPlayerAction.CONFIRM -> when {
            errorMessage != null -> if (canTryNextSource) tryNextSource() else return false
            stillWatchingCountdown != null -> if (!partyBlocksControl()) onStillWatchingContinue()
            skipOffered -> skipActiveInterval()
            else -> if (!partyBlocksControl()) playNextEpisode()
        }
    }
    return true
}
