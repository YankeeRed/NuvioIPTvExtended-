package com.nuvio.app.features.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.nuvio.app.features.player.MiniPlayer
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressUiState

internal data class DownloadWatchStatus(
    val isWatched: Boolean = false,
    val progress: Float = 0f,
    val remainingMs: Long = 0L,
)

internal fun DownloadItem.watchStatus(progressState: WatchProgressUiState): DownloadWatchStatus =
    watchStatusOf(progressState, videoId, parentMetaId, parentMetaType, seasonNumber, episodeNumber)

internal fun watchStatusOf(
    progressState: WatchProgressUiState,
    videoId: String,
    parentMetaId: String,
    parentMetaType: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
): DownloadWatchStatus {
    val entry = progressState.progressForVideo(
        videoId = videoId,
        parentMetaId = parentMetaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
    )
    if (entry != null && !entry.isEffectivelyCompleted && entry.progressFraction > 0f) {
        return DownloadWatchStatus(
            progress = entry.progressFraction,
            remainingMs = if (entry.durationMs > 0L) {
                (entry.durationMs - entry.lastPositionMs).coerceAtLeast(0L)
            } else {
                0L
            },
        )
    }
    return DownloadWatchStatus(
        isWatched = entry?.isEffectivelyCompleted == true || WatchedRepository.isWatched(
            id = parentMetaId,
            type = parentMetaType,
            season = seasonNumber,
            episode = episodeNumber,
        ),
    )
}

/** When it was watched: null when it wasn't, 0 when that isn't known. */
internal fun DownloadItem.watchedAtMs(progressState: WatchProgressUiState): Long? {
    if (!watchStatus(progressState).isWatched) return null
    val played = progressState.progressForVideo(
        videoId = videoId,
        parentMetaId = parentMetaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
    )?.takeIf { it.isEffectivelyCompleted }?.lastUpdatedEpochMs ?: 0L
    val marked = WatchedRepository.uiState.value.items
        .filter { it.id == parentMetaId && it.season == seasonNumber && it.episode == episodeNumber }
        .maxOfOrNull { it.markedAtEpochMs } ?: 0L
    return maxOf(played, marked)
}

/** Keeps Remove after watching going on every page, except while a video is open or in the floating player. */
@Composable
internal fun RemoveWatchedDownloads(videoOpen: Boolean) {
    LaunchedEffect(Unit) {
        DownloadRescue.start()
        SmartDownloads.watchStorageLimit()
    }
    val idle = !videoOpen && MiniPlayer.session == null && MiniPlayer.expanding == null
    LaunchedEffect(idle) { if (idle) SmartDownloads.removeWatchedDownloads() }
}
