package com.nuvio.app.features.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.TicketMark
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.details_actions_menu_label
import nuvio.composeapp.generated.resources.downloads_locked
import nuvio.composeapp.generated.resources.ticket_free
import nuvio.composeapp.generated.resources.ticket_used_on_phone
import org.jetbrains.compose.resources.stringResource

// ---- Storage ----

/** What the downloads take of the phone, with what is free on the stub. */
@Composable
internal fun StorageTicket(used: Long, free: Long, parts: List<Triple<String, Long, Color>>) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val whole = (used + free).coerceAtLeast(1L).toFloat()
    val several = parts.size > 1
    TicketFrame(
        width = Dp.Unspecified, height = (if (several) 116.dp else 92.dp) * scale, stubWidth = 108.dp, modifier = Modifier.fillMaxWidth(),
        stub = {
            val (number, unit) = formatBytes(free).let { it.substringBeforeLast(' ') to it.substringAfterLast(' ') }
            Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                StubNumber(number, stringResource(Res.string.ticket_free, unit), 34.sp, colors.accent)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TicketTitle(formatBytes(used), 35.sp)
                Text(
                    stringResource(Res.string.ticket_used_on_phone), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.padding(top = 8.dp).fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(colors.textPrimary.copy(alpha = 0.12f))) {
                parts.forEach { (_, bytes, color) -> if (bytes > 0L) Box(Modifier.fillMaxHeight().weight(bytes / whole).background(color)) }
                if (free > 0L) Spacer(Modifier.weight(free / whole))
            }
            if (several) Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                parts.forEach { (name, bytes, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        Text("$name ${formatBytes(bytes)}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ---- One download ----

/** The picture on the left end of a download's ticket, with its marks on it. */
@Composable
private fun TicketPicture(item: DownloadItem, wide: Boolean, faded: Boolean = false, marks: @Composable RowScope.() -> Unit = {}) {
    val url = if (wide) item.landscapeArtwork() else item.posterArtwork()
    Box(Modifier.width(if (wide) 118.dp else 62.dp).fillMaxHeight().background(MaterialTheme.nuvio.colors.surface), Alignment.Center) {
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize().alpha(if (faded) 0.5f else 1f), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.Movie, null, Modifier.size(24.dp), tint = MaterialTheme.nuvio.colors.textMuted)
        Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), content = marks)
    }
}

/** An episode on the phone. Its stub has the number and opens what can be done with it. */
@Composable
internal fun EpisodeTicket(item: DownloadItem, title: String, about: String, isWatched: Boolean, progress: Float, locked: Boolean, onPlay: () -> Unit, onOpenActions: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val begun = !isWatched && progress > 0f
    TicketFrame(
        width = Dp.Unspecified, height = 80.dp * scale, stubWidth = 70.dp, modifier = Modifier.fillMaxWidth(), onClick = onPlay, onLongClick = onOpenActions,
        stub = {
            Column(
                Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onOpenActions),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                localizedSeasonEpisodeCode(null, item.episodeNumber)?.let { TicketTitle(it, 28.sp, color = if (begun) colors.accent else colors.textPrimary) }
                Icon(Icons.Rounded.MoreHoriz, stringResource(Res.string.details_actions_menu_label), Modifier.size(22.dp), tint = colors.textMuted)
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            TicketPicture(item, wide = true, faded = isWatched) {
                if (isWatched) TicketMark(Icons.Rounded.Check, null)
                if (locked) TicketMark(Icons.Rounded.Lock, stringResource(Res.string.downloads_locked))
            }
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(about, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (begun) TicketProgress(progress, Modifier.align(Alignment.BottomStart))
    }
}

/** What the stub of a download still going says: how far it is, how long it takes, and what a tap on it does. */
internal class TransferStub(val percent: String?, val line: String?, val icon: ImageVector, val label: String, val bright: Boolean)

/** A download still going. A tap on the stub stops it or lets it go on. */
@Composable
internal fun TransferTicket(
    item: DownloadItem,
    title: String,
    about: String?,
    lines: List<String>,
    failed: Boolean,
    progress: Float,
    inShowPage: Boolean,
    stub: TransferStub,
    onToggle: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 96.dp * scale, stubWidth = 84.dp, modifier = Modifier.fillMaxWidth(), onClick = onOpenActions, onLongClick = onOpenActions,
        stub = {
            val color = when { failed -> colors.danger; stub.bright -> colors.accent; else -> colors.textMuted }
            Column(
                Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (stub.percent != null) TicketTitle(stub.percent, 27.sp, color = color)
                if (stub.line != null) StubLine(stub.line, color)
                Icon(stub.icon, stub.label, Modifier.padding(top = 3.dp).size(if (stub.percent == null) 28.dp else 21.dp), tint = if (failed) colors.danger else colors.textPrimary)
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            TicketPicture(item, wide = inShowPage)
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!about.isNullOrBlank()) Text(about, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                lines.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, color = if (failed) colors.danger else colors.textMuted, maxLines = if (failed) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (progress > 0f && !failed) TicketProgress(progress, Modifier.align(Alignment.BottomStart))
    }
}

// ---- A show ----

private val PlayStub = 72.dp

/** The top of a show's downloads as one big ticket, with what to go on with on the part to tear off. */
@Composable
internal fun ShowTicket(
    cover: DownloadItem,
    about: String,
    watched: String?,
    share: Float?,
    locked: Boolean,
    playText: String?,
    onPlay: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 10.dp, cut = -PlayStub, horizontal = true)
    val look = if (playText != null) Modifier.clip(shape) else Modifier.clip(RoundedCornerShape(4.dp))
    Column(Modifier.fillMaxWidth().then(look).background(colors.surfaceCard).then(if (playText != null) Modifier.tearLine(shape, colors.accent.copy(alpha = 0.75f)) else Modifier)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 262.dp), Alignment.BottomStart) {
            val picture = listOf(cover.background, cover.episodeThumbnail, cover.poster).firstOrNull { !it.isNullOrBlank() }
            if (picture != null) AsyncImage(picture, null, Modifier.align(Alignment.TopStart).fillMaxWidth().height(204.dp), contentScale = ContentScale.Crop)
            Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(206.dp).background(Brush.verticalGradient(0.25f to colors.surfaceCard.copy(alpha = 0f), 1f to colors.surfaceCard)))
            Column(Modifier.fillMaxWidth().padding(14.dp).padding(top = 70.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box {
                        DownloadPoster(cover, Modifier.width(98.dp))
                        if (locked) TicketMark(Icons.Rounded.Lock, stringResource(Res.string.downloads_locked), Modifier.padding(6.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TicketTitle(cover.title, 27.sp, maxLines = 4)
                        Text(about, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        if (watched != null) Text(watched, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }
                }
                if (share != null) Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(colors.textPrimary.copy(alpha = 0.16f))) {
                    Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(colors.accent))
                }
            }
        }
        if (playText != null) Box(Modifier.fillMaxWidth().height(PlayStub).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.Center) {
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(colors.accent).clickable(role = Role.Button, onClick = onPlay),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(24.dp), tint = colors.onAccent)
                Text(playText, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onAccent, maxLines = 1)
            }
        }
    }
}
