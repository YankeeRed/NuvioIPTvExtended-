package com.nuvio.app.features.downloads

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.gradientMask
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.p2p.P2pDownloadStreamStats
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_resume
import nuvio.composeapp.generated.resources.active_downloads_waiting
import nuvio.composeapp.generated.resources.action_retry
import nuvio.composeapp.generated.resources.compose_action_pause
import nuvio.composeapp.generated.resources.details_actions_menu_label
import nuvio.composeapp.generated.resources.dlp_paused
import nuvio.composeapp.generated.resources.dlp_waiting
import nuvio.composeapp.generated.resources.download_asking_source
import nuvio.composeapp.generated.resources.download_switching
import nuvio.composeapp.generated.resources.download_trying_again
import nuvio.composeapp.generated.resources.downloads_locked
import nuvio.composeapp.generated.resources.downloads_speed
import nuvio.composeapp.generated.resources.downloads_status_downloading
import nuvio.composeapp.generated.resources.downloads_status_failed
import nuvio.composeapp.generated.resources.downloads_status_paused
import nuvio.composeapp.generated.resources.downloads_torrent_waiting
import nuvio.composeapp.generated.resources.episodes_cd_watched
import nuvio.composeapp.generated.resources.home_continue_watching_watched
import nuvio.composeapp.generated.resources.player_torrent_connecting_peers
import nuvio.composeapp.generated.resources.player_torrent_peer_info
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActiveDownloadRow(
    item: DownloadItem,
    speedBytesPerSecond: Long?,
    inShowPage: Boolean,
    onToggle: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val progress by animateFloatAsState(targetValue = item.progressFraction, label = "downloadProgress")
    val torrentStats by DownloadTorrentStatsStore.stats.collectAsState()
    val queuedTorrents by DownloadTorrentStatsStore.queued.collectAsState()
    val line by DownloadQueue.line.collectAsState()
    val waiting = item.status == DownloadStatus.Downloading && line.isWaiting(item.id)
    val retries by DownloadRetries.reasons.collectAsState()
    val looking by DownloadRescue.looking.collectAsState()
    if (LocalTicketLook.current) {
        val failed = item.status == DownloadStatus.Failed
        val going = item.status == DownloadStatus.Downloading
        val total = item.totalBytes?.takeIf { it > 0L }
        val speed = speedBytesPerSecond?.takeIf { it > 0L && going && !waiting }
        val torrent = if (item.torrentSource == null || !going || waiting) null
            else if (item.id in queuedTorrents) stringResource(Res.string.downloads_torrent_waiting) else torrentStatusText(torrentStats[item.id])
        // Nothing came yet: say what it waits for instead of 0 B.
        val starting = when {
            item.id in looking -> stringResource(Res.string.download_switching)
            !going || waiting || torrent != null -> null
            retries[item.id] != null -> stringResource(Res.string.download_trying_again, retries.getValue(item.id))
            item.downloadedBytes == 0L && total == null -> stringResource(Res.string.download_asking_source)
            else -> null
        }
        return TransferTicket(
            item = item,
            title = if (inShowPage) item.episodeDisplayTitle() else item.title,
            about = if (inShowPage) null else item.episodeLabel(),
            lines = if (failed && item.id in looking) listOf(stringResource(Res.string.download_switching)) else if (failed) listOf(item.errorMessage ?: stringResource(Res.string.downloads_status_failed)) else listOfNotNull(
                if (starting != null && item.downloadedBytes == 0L) null else listOfNotNull(
                    formatBytes(item.downloadedBytes) + total?.let { " / " + formatBytes(it) }.orEmpty(),
                    speed?.let { stringResource(Res.string.downloads_speed, formatBytes(it)) },
                ).joinToString(DownloadTextSeparator),
                torrent,
                starting,
            ),
            failed = failed,
            progress = progress,
            inShowPage = inShowPage,
            stub = TransferStub(
                percent = "${(item.progressFraction * 100f).toInt()}%".takeIf { !failed && total != null },
                line = when {
                    failed -> null
                    waiting -> stringResource(Res.string.dlp_waiting)
                    !going -> stringResource(Res.string.dlp_paused)
                    speed != null && total != null -> formatTimeLeft((total - item.downloadedBytes).coerceAtLeast(0L) * 1_000L / speed)
                    else -> null
                },
                icon = if (failed) Icons.Rounded.Refresh else if (going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = stringResource(if (failed) Res.string.action_retry else if (going) Res.string.compose_action_pause else Res.string.action_resume),
                bright = going && !waiting,
            ),
            onToggle = onToggle,
            onOpenActions = onOpenActions,
        )
    }
    DownloadRow(
        artwork = {
            DownloadThumbnail(imageUrl = item.landscapeArtwork())
        },
        title = if (inShowPage) item.episodeDisplayTitle() else item.title,
        subtitle = if (inShowPage) null else item.episodeLabel(),
        onClick = onOpenActions,
        onLongClick = onOpenActions,
        footer = {
            if (item.status == DownloadStatus.Failed) {
                StatusText(
                    text = item.errorMessage ?: stringResource(Res.string.downloads_status_failed),
                    color = tokens.colors.danger,
                )
            } else if (waiting) {
                StatusText(text = stringResource(Res.string.active_downloads_waiting))
            } else {
                StatusText(text = activeStatusText(item, speedBytesPerSecond))
                if (item.torrentSource != null && item.status == DownloadStatus.Downloading) {
                    StatusText(
                        text = if (item.id in queuedTorrents) {
                            stringResource(Res.string.downloads_torrent_waiting)
                        } else {
                            torrentStatusText(torrentStats[item.id])
                        },
                    )
                }
            }
        },
        trailing = {
            TransferButton(item = item, progress = progress, waiting = waiting, onClick = onToggle)
        },
    )
}

@Composable
internal fun DownloadedFileRow(item: DownloadItem, onOpen: () -> Unit, onOpenActions: () -> Unit) {
    DownloadRow(
        artwork = { FileIcon() },
        title = item.title,
        subtitle = listOf(item.providerName, formatBytes(item.sizeOnDiskBytes)).joinToString(DownloadTextSeparator),
        onClick = onOpen,
        onLongClick = onOpenActions,
        trailing = { MoreActionsButton(onClick = onOpenActions) },
    )
}

@Composable
internal fun FileIcon(icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.AutoMirrored.Rounded.InsertDriveFile) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.nuvio.colors.textMuted,
        modifier = Modifier.size(NuvioTokens.Space.s48).padding(NuvioTokens.Space.s8),
    )
}

@Composable
internal fun DownloadedEpisodeRow(
    item: DownloadItem,
    watchStatus: DownloadWatchStatus,
    onPlay: () -> Unit,
    onOpenActions: () -> Unit,
    locked: Boolean = false,
) {
    if (LocalTicketLook.current) return EpisodeTicket(
        item = item,
        title = item.episodeTitle?.trim()?.takeIf { it.isNotBlank() } ?: item.episodeDisplayTitle(),
        about = listOfNotNull(watchStatusText(watchStatus), formatBytes(item.sizeOnDiskBytes)).joinToString(DownloadTextSeparator),
        isWatched = watchStatus.isWatched,
        progress = watchStatus.progress,
        locked = locked,
        onPlay = onPlay,
        onOpenActions = onOpenActions,
    )
    DownloadRow(
        artwork = {
            DownloadThumbnail(
                imageUrl = item.landscapeArtwork(),
                watchProgress = watchStatus.progress,
                modifier = if (watchStatus.isWatched) Modifier.alpha(0.55f) else Modifier,
            )
        },
        // Live TV fork: the episode's name first, its number after it with the size.
        title = item.episodeTitle?.trim()?.takeIf { it.isNotBlank() } ?: item.episodeDisplayTitle(),
        subtitle = listOfNotNull(
            item.episodeCode()?.takeIf { !item.episodeTitle.isNullOrBlank() },
            formatBytes(item.sizeOnDiskBytes),
            watchStatusText(watchStatus),
        ).joinToString(DownloadTextSeparator),
        onClick = onPlay,
        onLongClick = onOpenActions,
        card = true,
        trailing = {
            if (watchStatus.isWatched) Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(NuvioTokens.Icon.sm),
            )
            if (locked) LockedIcon()
            MoreActionsButton(onClick = onOpenActions)
        },
    )
}

@Composable
internal fun DownloadRow(
    artwork: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    /** On a card of its own, with room for a long name. */
    card: Boolean = false,
    footer: @Composable ColumnScope.() -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    val tokens = MaterialTheme.nuvio
    val ticket = LocalTicketLook.current
    @Suppress("NAME_SHADOWING")
    val card = card || ticket
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (card) Modifier.clip(RoundedCornerShape(if (ticket) 4.dp else 18.dp)).background(tokens.colors.surfaceCard) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (card) Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        artwork()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s2),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textPrimary,
                maxLines = if (card) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.nuvioTypeScale.bodySm,
                    color = tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            footer()
        }
        trailing()
    }
}

@Composable
private fun TransferButton(
    item: DownloadItem,
    progress: Float,
    waiting: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    IconButton(onClick = onClick) {
        if (item.status == DownloadStatus.Failed) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(Res.string.action_retry),
                tint = tokens.colors.danger,
            )
        } else {
            val isDownloading = item.status == DownloadStatus.Downloading
            val trackColor = tokens.colors.borderStrong
            val strokeWidth = NuvioTokens.Space.s2
            val ringColor = if (isDownloading) Color.White else tokens.colors.textMuted
            val ringModifier = Modifier
                .size(NuvioTokens.Space.s32)
                .then(
                    if (isDownloading) {
                        Modifier.gradientMask(MaterialTheme.themePalette.accentBrush())
                    } else {
                        Modifier
                    },
                )
            Box(
                modifier = Modifier
                    .size(NuvioTokens.Space.s32)
                    .drawBehind {
                        val strokePx = strokeWidth.toPx()
                        drawCircle(
                            color = trackColor,
                            radius = (size.minDimension - strokePx) / 2f,
                            style = Stroke(width = strokePx),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isDownloading && !waiting && !item.hasKnownSize) {
                    CircularProgressIndicator(
                        modifier = ringModifier,
                        color = ringColor,
                        strokeWidth = strokeWidth,
                        trackColor = Color.Transparent,
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = ringModifier,
                        color = ringColor,
                        strokeWidth = strokeWidth,
                        trackColor = Color.Transparent,
                        gapSize = NuvioTokens.Space.none,
                    )
                }
                Icon(
                    imageVector = if (isDownloading) Icons.Rounded.Pause else Icons.Rounded.Download,
                    contentDescription = stringResource(
                        if (isDownloading) Res.string.compose_action_pause else Res.string.action_resume,
                    ),
                    tint = tokens.colors.textPrimary,
                    modifier = Modifier.size(NuvioTokens.Icon.sm),
                )
            }
        }
    }
}

/** Stays on the phone after watching. */
@Composable
private fun LockedIcon() {
    Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = stringResource(Res.string.downloads_locked),
        tint = MaterialTheme.nuvio.colors.textMuted,
        modifier = Modifier.size(NuvioTokens.Icon.sm),
    )
}

@Composable
private fun MoreActionsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = stringResource(Res.string.details_actions_menu_label),
            tint = MaterialTheme.nuvio.colors.textSecondary,
        )
    }
}

@Composable
private fun StatusText(
    text: String,
    color: Color = MaterialTheme.nuvio.colors.textMuted,
) {
    Text(
        text = text,
        style = MaterialTheme.nuvioTypeScale.bodySm,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun torrentStatusText(stats: P2pDownloadStreamStats?): String =
    if (stats == null || stats.connectedPeers <= 0) {
        stringResource(Res.string.player_torrent_connecting_peers)
    } else {
        stringResource(Res.string.player_torrent_peer_info, stats.connectedSeeds, stats.connectedPeers)
    }

@Composable
private fun activeStatusText(item: DownloadItem, speedBytesPerSecond: Long?): String {
    val total = item.totalBytes?.takeIf { it > 0L }
    val transferred = if (total != null) {
        "${formatBytes(item.downloadedBytes)} / ${formatBytes(total)}"
    } else {
        formatBytes(item.downloadedBytes)
    }
    if (item.status == DownloadStatus.Paused) {
        return stringResource(Res.string.downloads_status_paused, transferred)
    }
    val percent = "${(item.progressFraction * 100f).toInt()}%"
    val speed = speedBytesPerSecond?.takeIf { it > 0L }
    if (speed == null) {
        return if (total != null) {
            listOf(percent, transferred).joinToString(DownloadTextSeparator)
        } else {
            stringResource(Res.string.downloads_status_downloading, transferred)
        }
    }
    val speedText = stringResource(Res.string.downloads_speed, formatBytes(speed))
    if (total == null) {
        return listOf(transferred, speedText).joinToString(DownloadTextSeparator)
    }
    val timeLeft = formatTimeLeft((total - item.downloadedBytes).coerceAtLeast(0L) * 1_000L / speed)
    return listOf(percent, speedText, timeLeft).joinToString(DownloadTextSeparator)
}

@Composable
private fun watchStatusText(status: DownloadWatchStatus): String? = when {
    status.isWatched -> stringResource(Res.string.episodes_cd_watched)
    status.remainingMs > 0L -> formatTimeLeft(status.remainingMs)
    status.progress > 0f -> stringResource(
        Res.string.home_continue_watching_watched,
        "${(status.progress * 100f).toInt()}%",
    )
    else -> null
}
