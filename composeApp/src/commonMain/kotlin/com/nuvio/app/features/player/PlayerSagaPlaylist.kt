package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.sagas.MySagas
import com.nuvio.app.features.home.sagas.SagaNextCard
import com.nuvio.app.features.home.sagas.SagaPlaying
import com.nuvio.app.features.home.sagas.SagaPlaylist
import com.nuvio.app.features.home.sagas.SagaTitles
import com.nuvio.app.features.home.sagas.specialRef
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sagas_next_episode
import org.jetbrains.compose.resources.stringResource

private const val COUNTDOWN_SECONDS = 10

/** Null for an episode the show doesn't list. */
internal fun sagaPlaying(id: String, name: String, season: Int?, episode: Int?, videos: List<MetaVideo>): SagaPlaying? {
    if (season == null && episode == null) return SagaPlaying(id, name, isShow = false)
    if (season == 0) {
        val special = videos.firstOrNull { it.season == 0 && it.episode == episode } ?: return null
        return SagaPlaying(specialRef(id, special.episode ?: return null), special.title, isShow = false)
    }
    val episodes = videos.filter { (it.season ?: 1) > 0 && it.episode != null }
        .sortedWith(compareBy({ it.season ?: 1 }, { it.episode })).distinctBy { (it.season ?: 1) to it.episode }
    val at = episodes.indexOfFirst { (it.season ?: 1) == (season ?: 1) && it.episode == episode }
    if (at < 0) return null
    val next = episodes.getOrNull(at + 1)
        // In the middle of a season the next one is waited for.
        ?.takeIf { (it.season ?: 1) == (season ?: 1) || PlayerNextEpisodeRules.hasEpisodeAired(it.released) }
    return SagaPlaying(id, name, isShow = true, season = season ?: 1, number = at + 1, nextSeason = next?.let { it.season ?: 1 }, nextVideoId = next?.id)
}

/** Works out what follows in a saga, and starts it when the video is over. [shuffled]: the user wants another order. */
@Composable
internal fun PlayerScreenRuntime.SagaPlaylistEffects(shuffled: Boolean) {
    val orders by SagaTitles.orders.collectAsStateWithLifecycle()
    val mine by MySagas.sagas.collectAsStateWithLifecycle()
    LaunchedEffect(activeVideoId, activeSeasonNumber, activeEpisodeNumber, playerMetaVideos, orders, mine, shuffled, isPartyControlLocked, isLiveTv) {
        sagaNext = null
        sagaNextDismissed = false
        // In a party the host decides what comes next.
        if (shuffled || isLiveTv || isPartyControlLocked || (isSeries && activeEpisodeNumber == null)) return@LaunchedEffect
        val playing = sagaPlaying(parentMetaId, title, activeSeasonNumber, activeEpisodeNumber, playerMetaVideos) ?: return@LaunchedEffect
        sagaNext = try {
            SagaPlaylist.next(profileId, playing)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    // Many films have a scene after the credits, so they are only over at the very end.
    val isOver = playbackSnapshot.isEnded || (activeEpisodeNumber != null && playbackSnapshot.isPlaying)
    val inPip = rememberIsInPictureInPicture()
    val starts = showSagaNext && isOver && sagaNext?.auto == true && playerSettingsUiState.streamAutoPlayNextEpisodeEnabled &&
        !inPip && !SleepTimer.blocksNextEpisode(activeVideoId) &&
        !(playerSettingsUiState.stillWatchingEnabled && consecutiveAutoPlayCount >= playerSettingsUiState.stillWatchingEpisodeThreshold)
    LaunchedEffect(starts, activeVideoId) {
        sagaNextCountdown = null
        if (!starts) return@LaunchedEffect
        for (left in COUNTDOWN_SECONDS downTo 1) {
            sagaNextCountdown = left
            delay(1_000)
        }
        playSagaNext(unattended = consecutiveAutoPlayCount + 1)
    }
}

/** While something follows in a saga, the next episode doesn't start by itself. */
internal fun PlayerScreenRuntime.updateSagaNextCard() {
    if (sagaNext != null) {
        if (nextEpisodeAutoPlayAutomatic) cancelNextEpisodeAutoPlay()
        if (!nextEpisodeAutoPlaySearching && nextEpisodeAutoPlayCountdown == null) showNextEpisodeCard = false
    }
    showSagaNext = sagaNext != null && !sagaNextDismissed && isAtNextEpisodeThreshold()
}

internal fun PlayerScreenRuntime.playSagaNext(unattended: Int = 0) {
    if (partyBlocksControl()) return
    val next = sagaNext ?: return
    sagaNext = null
    showSagaNext = false
    cancelNextEpisodeAutoPlay()
    flushWatchProgress()
    scope.launch {
        SagaPlaylist.goOn(profileId, next, unattended)
        args.onPlayOther(next.item)
    }
}

@Composable
internal fun PlayerScreenRuntime.SagaNextOverlay(modifier: Modifier) {
    val next = sagaNext ?: return
    if (!showSagaNext) return
    val episode = nextEpisodeInfo?.takeIf { it.hasAired }
    SagaNextCard(
        next = next,
        countdown = sagaNextCountdown,
        nextEpisode = episode?.let { stringResource(Res.string.sagas_next_episode, it.season, it.episode) },
        onPlay = { playSagaNext() },
        onNextEpisode = {
            if (!partyBlocksControl()) {
                // First, so it counts as asked for and not as started by itself.
                playNextEpisode()
                sagaNext = null
                showSagaNext = false
            }
        },
        onDismiss = {
            sagaNextDismissed = true
            showSagaNext = false
        },
        modifier = modifier,
    )
}
