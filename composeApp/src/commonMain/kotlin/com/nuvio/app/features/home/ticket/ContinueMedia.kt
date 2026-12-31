package com.nuvio.app.features.home.ticket

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_remove
import nuvio.composeapp.generated.resources.continue_podcast
import nuvio.composeapp.generated.resources.continue_remove
import nuvio.composeapp.generated.resources.continue_video
import nuvio.composeapp.generated.resources.ticket_left
import org.jetbrains.compose.resources.stringResource

/** A podcast episode or a Free-Tube video that was begun and not finished. */
internal class ContinueMedia(
    val id: String,
    val title: String,
    val maker: String?,
    val picture: String?,
    val positionMs: Long,
    val durationMs: Long,
    /** When it was last on. */
    val at: Long,
    val podcast: Boolean,
    val open: () -> Unit,
    val remove: () -> Unit,
) {
    val key: String get() = "media:$id"
}

/**
 * Puts [media] between [shows] by when they were last on. [timeOf] is null for a show without a known time; those stay where they are.
 * The shows keep their own order, a show always comes first, and no more than one other thing goes between two of them.
 */
internal fun <T, S> mixedByTime(shows: List<S>, timeOf: (S) -> Long?, media: List<ContinueMedia>, show: (S) -> T, other: (ContinueMedia) -> T): List<T> {
    val waiting = ArrayDeque(media.sortedByDescending { it.at })
    return buildList {
        shows.forEachIndexed { place, item ->
            val time = timeOf(item)
            if (place > 0 && time != null && waiting.isNotEmpty() && waiting.first().at > time) add(other(waiting.removeFirst()))
            add(show(item))
        }
        waiting.forEach { add(other(it)) }
    }
}

/** Like [ContinueTicket], for something to listen to or a video. */
@Composable
internal fun ContinueMediaTicket(item: ContinueMedia) {
    val colors = MaterialTheme.nuvio.colors
    var asking by remember(item.id) { mutableStateOf(false) }
    val minutes = ((item.durationMs - item.positionMs) / 60_000L).toInt().coerceAtLeast(1)
    val kind = stringResource(if (item.podcast) Res.string.continue_podcast else Res.string.continue_video)
    Column(Modifier.width(ContinueTicketWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TicketFrame(
            width = ContinueTicketWidth, height = 124.dp, stubWidth = 86.dp, onClick = item.open, onLongClick = { asking = true },
            stub = {
                AsyncImage(item.picture, null, Modifier.fillMaxSize().blur(22.dp), alignment = Alignment.CenterEnd, contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(colors.surfaceCard.copy(alpha = 0.82f)))
                Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    StubLine(kind, colors.textPrimary.copy(alpha = 0.85f))
                    if (item.durationMs > 0L) StubNumber(ticketMinutes(minutes), stringResource(Res.string.ticket_left), size = if (minutes < 60) 32.sp else 24.sp, color = colors.accent)
                }
            },
        ) {
            Box(Modifier.fillMaxSize().background(colors.surface))
            if (item.podcast) {
                // The cover is square, so it stands whole in front of itself.
                AsyncImage(item.picture, null, Modifier.fillMaxSize().blur(18.dp), contentScale = ContentScale.Crop, alpha = 0.6f)
                AsyncImage(item.picture, item.title, Modifier.align(Alignment.Center).fillMaxHeight().padding(bottom = 5.dp), contentScale = ContentScale.Fit)
            } else AsyncImage(item.picture, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (item.durationMs > 0L) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.55f)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth((item.positionMs.toFloat() / item.durationMs).coerceIn(0.02f, 1f)).height(5.dp).background(colors.accent))
            }
        }
        TicketCaption(item.title, item.maker)
    }
    if (asking) DialogSurface(onDismissRequest = { asking = false }, title = stringResource(Res.string.continue_remove), message = item.title) {
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), onClick = { asking = false }, style = DialogButtonStyle.Secondary)
            DialogButton(text = stringResource(Res.string.action_remove), onClick = { asking = false; item.remove() })
        }
    }
}
