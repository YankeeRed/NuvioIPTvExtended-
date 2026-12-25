package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.downloads.DownloadsClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sleep_timer_stopped
import org.jetbrains.compose.resources.getString

/** When playback stops by itself. */
internal sealed interface SleepTimerChoice {
    data class After(val minutes: Int) : SleepTimerChoice
    data object EpisodeEnd : SleepTimerChoice
}

/** The sleep timer. It carries on in the floating player, and through the next episodes. */
internal class SleepTimerState(
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    var choice: SleepTimerChoice? by mutableStateOf(null)
        private set
    var endsAtMs: Long? by mutableStateOf(null)
        private set
    private var endedVideoId: String? = null
    private var waiting: Job? = null
    private val _stops = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The player showing the video pauses on each of these. */
    val stops: SharedFlow<Unit> = _stops.asSharedFlow()

    fun set(choice: SleepTimerChoice?) {
        waiting?.cancel()
        waiting = null
        endedVideoId = null
        this.choice = choice
        endsAtMs = null
        if (choice !is SleepTimerChoice.After) return
        val end = now() + choice.minutes * 60_000L
        endsAtMs = end
        waiting = scope.launch {
            // In steps: a phone that slept with the video paused stops counting a single long wait.
            while (now() < end) delay((end - now()).coerceIn(1L, STEP_MS))
            val late = now() - end
            this@SleepTimerState.choice = null
            endsAtMs = null
            if (late <= LATE_MS) _stops.emit(Unit)
        }
    }

    fun minutesLeft(): Int? = endsAtMs?.let { ((it - now()).coerceAtLeast(0L) / 60_000L).toInt() + 1 }

    /** Whether the episode after [videoId] must not start by itself. */
    fun blocksNextEpisode(videoId: String?): Boolean =
        choice == SleepTimerChoice.EpisodeEnd || (videoId != null && endedVideoId == videoId)

    /** [videoId] played to its end. */
    fun onEnded(videoId: String?) {
        if (choice != SleepTimerChoice.EpisodeEnd) return
        choice = null
        endedVideoId = videoId
    }

    private companion object {
        const val STEP_MS = 15_000L
        const val LATE_MS = 60_000L
    }
}

internal val SleepTimer = SleepTimerState(CoroutineScope(SupervisorJob() + Dispatchers.Main), DownloadsClock::nowEpochMs)

internal val SLEEP_TIMER_MINUTES = listOf(15, 30, 45, 60, 90)

internal suspend fun showSleepTimerStopped() = NuvioToastController.show(getString(Res.string.sleep_timer_stopped))

@Composable
internal fun PlayerScreenRuntime.SleepTimerEffects() {
    LaunchedEffect(this) {
        SleepTimer.stops.collect {
            cancelNextEpisodeAutoPlay()
            if (shouldPlay || playbackSnapshot.isPlaying) {
                setPlaybackPlaying(false)
                controlsVisible = !playerControlsLocked
                showSleepTimerStopped()
            }
        }
    }
    LaunchedEffect(playbackSnapshot.isEnded) {
        if (playbackSnapshot.isEnded) SleepTimer.onEnded(activeVideoId)
    }
}
