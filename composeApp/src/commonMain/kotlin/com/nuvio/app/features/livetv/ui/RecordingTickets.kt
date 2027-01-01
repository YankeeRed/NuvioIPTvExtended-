package com.nuvio.app.features.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.FactsTicket
import com.nuvio.app.core.ui.PosterTicket
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketFact
import com.nuvio.app.core.ui.TicketMark
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.home.ticket.ticketMinutes
import com.nuvio.app.features.livetv.record.LiveTvRecording
import com.nuvio.app.features.livetv.record.RecordedEntry
import com.nuvio.app.features.livetv.record.RecordedShow
import com.nuvio.app.features.livetv.record.RecordingRules
import com.nuvio.app.features.livetv.record.RecordingSchedule
import com.nuvio.app.features.livetv.record.SingleRecording
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.livetv_rec_catchup_save
import nuvio.composeapp.generated.resources.livetv_rec_recorded
import nuvio.composeapp.generated.resources.livetv_rec_watched
import nuvio.composeapp.generated.resources.ticket_rec_length
import nuvio.composeapp.generated.resources.ticket_rec_now
import nuvio.composeapp.generated.resources.ticket_rec_size
import nuvio.composeapp.generated.resources.ticket_rec_sort_largest
import nuvio.composeapp.generated.resources.ticket_rec_unwatched
import nuvio.composeapp.generated.resources.ticket_sort_az
import nuvio.composeapp.generated.resources.ticket_sort_newest
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** How the Recorded page is laid out. [Unwatched] also leaves out what has been watched. */
internal enum class RecordedOrder(val label: StringResource) {
    Newest(Res.string.ticket_sort_newest),
    Unwatched(Res.string.ticket_rec_unwatched),
    Az(Res.string.ticket_sort_az),
    Largest(Res.string.ticket_rec_sort_largest),
}

private val RecordedEntry.recordings: List<LiveTvRecording>
    get() = when (this) {
        is SingleRecording -> listOf(rec)
        is RecordedShow -> episodes
    }

/** [entries] come newest first. A show counts as watched once all of its episodes are. */
internal fun orderRecorded(entries: List<RecordedEntry>, order: RecordedOrder, watched: (LiveTvRecording) -> Boolean): List<RecordedEntry> = when (order) {
    RecordedOrder.Newest -> entries
    RecordedOrder.Unwatched -> entries.filterNot { it.recordings.all(watched) }
    RecordedOrder.Az -> entries.sortedBy { (if (it is RecordedShow) it.title else it.recordings.first().title).lowercase() }
    RecordedOrder.Largest -> entries.sortedByDescending { entry -> entry.recordings.sumOf { it.sizeBytes } }
}

/** What there is altogether, and the order it is in. */
@Composable
internal fun RecordedSummary(recorded: List<LiveTvRecording>, unwatched: Int, order: RecordedOrder, onOrder: (RecordedOrder) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val minutes = (recorded.sumOf { it.durationSec } / 60).toInt()
        val bytes = recorded.sumOf { it.sizeBytes }
        FactsTicket(
            listOfNotNull(
                TicketFact(recorded.size.toString(), stringResource(Res.string.livetv_rec_recorded)),
                TicketFact(unwatched.toString(), stringResource(Res.string.ticket_rec_unwatched)),
                if (minutes > 0) TicketFact(ticketMinutes(minutes), stringResource(Res.string.ticket_rec_length)) else null,
                if (bytes > 0) TicketFact(RecordingRules.sizeLabel(bytes), stringResource(Res.string.ticket_rec_size)) else null,
            ),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordedOrder.entries.forEach { TicketChip(stringResource(it.label), it == order) { onOrder(it) } }
        }
    }
}

/** A recording, a recorded show or a rule as a poster ticket. [left] and [right] go below the tear line. */
@Composable
internal fun RecordingPosterTicket(
    title: String, line: String, lineIsError: Boolean, poster: String?, channelLogo: String?, left: String, right: String,
    progress: Float?, watched: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        PosterTicket(left, right, Modifier.padding(bottom = 3.dp), onClick, onLongClick) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                PosterBox(poster, channelLogo, Modifier.fillMaxSize())
                progress?.let { TicketProgress(it, Modifier.align(Alignment.BottomCenter)) }
                if (watched) TicketMark(Icons.Rounded.Check, stringResource(Res.string.livetv_rec_watched), Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(line, style = MaterialTheme.typography.bodySmall, color = if (lineIsError) colors.danger else colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A show set to record: when it starts on the stub, and what it is beside it. */
@Composable
internal fun ScheduleTicket(s: RecordingSchedule, poster: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        TicketFrame(
            width = maxWidth, height = 92.dp, stubWidth = 92.dp, stubFirst = true, stubColor = colors.accent, onClick = onClick,
            stub = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StubNumber(formatClock(s.startMs), ticketMinutes(((s.stopMs - s.startMs) / 60_000L).toInt().coerceAtLeast(1)).lowercase(), 23.sp, colors.onAccent)
                }
            },
        ) {
            Row(Modifier.fillMaxSize().padding(start = 15.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PosterBox(poster, s.channel.logo, Modifier.width(46.dp).aspectRatio(2f / 3f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    s.episode?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(
                        listOfNotNull(formatClock(s.startMs) + " – " + formatClock(s.stopMs), s.channel.name, if (s.useCatchup) stringResource(Res.string.livetv_rec_catchup_save) else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** What records right now, with how long it has been going on its stub. */
@Composable
internal fun RecordingNowTicket(rec: LiveTvRecording, title: String, seconds: Double, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        TicketFrame(
            width = maxWidth, height = 86.dp, stubWidth = 96.dp, onClick = onClick, onLongClick = onLongClick,
            stub = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TicketTitle(ticketMinutes((seconds / 60).toInt().coerceAtLeast(0)), 26.sp)
                    if (rec.sizeBytes > 0) StubLine(RecordingRules.sizeLabel(rec.sizeBytes), colors.textMuted)
                }
            },
        ) {
            Row(Modifier.fillMaxSize().background(colors.surfaceCard).padding(start = 13.dp, end = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PosterBox(null, rec.channelLogo, Modifier.width(50.dp).aspectRatio(1f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TicketTag(stringResource(Res.string.ticket_rec_now), size = 14.sp)
                    Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(rec.problem ?: rec.channelName, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
