package com.nuvio.app.features.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioProgressBar
import com.nuvio.app.core.ui.PosterTicket
import com.nuvio.app.core.ui.TicketMark
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.action_resume
import nuvio.composeapp.generated.resources.details_actions_menu_label
import nuvio.composeapp.generated.resources.downloads_episodes
import nuvio.composeapp.generated.resources.downloads_locked
import nuvio.composeapp.generated.resources.downloads_watched_count
import nuvio.composeapp.generated.resources.episodes_cd_watched
import nuvio.composeapp.generated.resources.media_movie
import nuvio.composeapp.generated.resources.ticket_ep_count
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Posters beside each other: three on a phone, more on a wider screen. */
internal fun downloadColumns(width: Dp): Int = (width / 130.dp).toInt().coerceIn(3, 8)

/** The episode to go on with: one that was begun, else the first not watched, else the first. */
internal fun nextToWatch(episodes: List<DownloadItem>, statusOf: (DownloadItem) -> DownloadWatchStatus): DownloadItem? {
    val ready = episodes.filter { it.status == DownloadStatus.Completed }
    return ready.firstOrNull { statusOf(it).let { status -> !status.isWatched && status.progress > 0f } }
        ?: ready.firstOrNull { !statusOf(it).isWatched } ?: ready.firstOrNull()
}

@Composable
internal fun DownloadedPosters(
    entries: List<DownloadedEntry>,
    columns: Int,
    watchStatusOf: (DownloadItem) -> DownloadWatchStatus,
    isLocked: (DownloadedEntry) -> Boolean,
    onOpen: (DownloadedEntry) -> Unit,
    onOpenActions: (DownloadItem) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.forEach { entry ->
            DownloadedPoster(entry, watchStatusOf, isLocked(entry), { onOpen(entry) }, onOpenActions, Modifier.weight(1f))
        }
        repeat(columns - entries.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun DownloadedPoster(
    entry: DownloadedEntry,
    watchStatusOf: (DownloadItem) -> DownloadWatchStatus,
    locked: Boolean,
    onOpen: () -> Unit,
    onOpenActions: (DownloadItem) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    val items = when (entry) {
        is DownloadedEntry.Movie -> listOf(entry.item)
        is DownloadedEntry.Show -> entry.episodes
    }
    val movie = (entry as? DownloadedEntry.Movie)?.item
    val watched = items.count { watchStatusOf(it).isWatched }
    val downloading = (entry as? DownloadedEntry.Show)?.downloadingCount ?: 0
    val progress = if (movie != null) watchStatusOf(movie).progress else if (watched < items.size) watched / items.size.toFloat() else 0f
    if (LocalTicketLook.current) {
        val hold = movie?.let { { onOpenActions(it) } }
        Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PosterTicket(
                left = if (movie == null) stringResource(Res.string.ticket_ep_count, items.size) else stringResource(Res.string.media_movie),
                right = formatBytes(items.sumOf { it.sizeOnDiskBytes }), onClick = onOpen, onLongClick = hold,
            ) {
                Box {
                    DownloadPoster(items.first(), Modifier.fillMaxWidth())
                    Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (watched == items.size) TicketMark(Icons.Rounded.Check, stringResource(Res.string.episodes_cd_watched))
                        if (locked) TicketMark(Icons.Rounded.Lock, stringResource(Res.string.downloads_locked))
                    }
                    if (downloading > 0) Badge(Icons.Rounded.Download, null, Modifier.align(Alignment.TopEnd).padding(6.dp), downloading.toString())
                    if (movie != null) IconButton({ onOpenActions(movie) }, Modifier.align(Alignment.TopEnd)) {
                        Badge(Icons.Rounded.MoreVert, stringResource(Res.string.details_actions_menu_label))
                    }
                    if (progress > 0f) TicketProgress(progress, Modifier.align(Alignment.BottomStart))
                }
            }
            Text(
                items.first().title, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Column(
        // Only rounded at the top: a round corner below would cut into the text.
        modifier.clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)).combinedClickable(onClick = onOpen, onLongClick = movie?.let { { onOpenActions(it) } }),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            DownloadPoster(items.first(), Modifier.fillMaxWidth())
            Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (watched == items.size) Badge(Icons.Rounded.Check, stringResource(Res.string.episodes_cd_watched))
                if (locked) Badge(Icons.Rounded.Lock, stringResource(Res.string.downloads_locked))
            }
            if (downloading > 0) Badge(Icons.Rounded.Download, null, Modifier.align(Alignment.TopEnd).padding(6.dp), downloading.toString())
            if (movie != null) IconButton({ onOpenActions(movie) }, Modifier.align(Alignment.TopEnd)) {
                Badge(Icons.Rounded.MoreVert, stringResource(Res.string.details_actions_menu_label))
            }
            if (progress > 0f) NuvioProgressBar(progress, Modifier.align(Alignment.BottomCenter).padding(8.dp), height = 4.dp)
        }
        Text(
            items.first().title, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (movie == null) Text(
            pluralStringResource(Res.plurals.downloads_episodes, items.size, items.size), color = colors.textSecondary,
            style = MaterialTheme.nuvioTypeScale.bodySm, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(formatBytes(items.sumOf { it.sizeOnDiskBytes }), color = colors.textMuted, style = MaterialTheme.nuvioTypeScale.bodySm, maxLines = 1)
    }
}

/** A small mark on a poster that stays readable on any picture. */
@Composable
private fun Badge(icon: ImageVector, description: String?, modifier: Modifier = Modifier, text: String? = null) {
    Row(
        modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, description, Modifier.size(15.dp), Color.White)
        if (text != null) Text(text, Modifier.padding(end = 3.dp), Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** The top of a show's downloads: its picture, poster, name and what to go on with. */
@Composable
internal fun DownloadedShowHero(
    episodes: List<DownloadItem>,
    watchStatusOf: (DownloadItem) -> DownloadWatchStatus,
    onPlay: (DownloadItem) -> Unit,
    locked: Boolean = false,
) {
    val colors = MaterialTheme.nuvio.colors
    val cover = episodes.first()
    val watched = episodes.count { watchStatusOf(it).isWatched }
    val next = nextToWatch(episodes, watchStatusOf)
    if (LocalTicketLook.current) {
        val begun = next != null && watchStatusOf(next).let { !it.isWatched && it.progress > 0f }
        return ShowTicket(
            cover = cover,
            about = listOf(
                pluralStringResource(Res.plurals.downloads_episodes, episodes.size, episodes.size),
                formatBytes(episodes.sumOf { it.sizeOnDiskBytes }),
            ).joinToString(DownloadTextSeparator),
            watched = if (watched > 0) stringResource(Res.string.downloads_watched_count, watched) else null,
            share = (watched / episodes.size.toFloat()).takeIf { watched in 1 until episodes.size },
            locked = locked,
            playText = next?.let { listOfNotNull(stringResource(if (begun) Res.string.action_resume else Res.string.action_play), it.episodeCode()).joinToString(" ") },
            onPlay = { next?.let(onPlay) },
        )
    }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceCard)) {
        val picture = listOf(cover.background, cover.episodeThumbnail, cover.poster).firstOrNull { !it.isNullOrBlank() }
        if (picture != null) AsyncImage(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to colors.surfaceCard.copy(alpha = 0.15f), 0.35f to colors.surfaceCard.copy(alpha = 0.55f), 0.75f to colors.surfaceCard.copy(alpha = 0.94f),
            1f to colors.surfaceCard,
        )))
        Column(Modifier.fillMaxWidth().padding(16.dp).padding(top = 72.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DownloadPoster(cover, Modifier.width(104.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        cover.title, color = colors.textPrimary, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold,
                        maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(
                            pluralStringResource(Res.plurals.downloads_episodes, episodes.size, episodes.size),
                            formatBytes(episodes.sumOf { it.sizeOnDiskBytes }),
                        ).joinToString(DownloadTextSeparator),
                        color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                    if (watched > 0) Text(
                        stringResource(Res.string.downloads_watched_count, watched), color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (watched in 1 until episodes.size) NuvioProgressBar(watched / episodes.size.toFloat(), Modifier.fillMaxWidth().padding(top = 16.dp), height = 4.dp)
            if (next != null) Button({ onPlay(next) }, Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp))
                Text(listOfNotNull(stringResource(Res.string.action_play), next.episodeCode()).joinToString(" "), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
}
