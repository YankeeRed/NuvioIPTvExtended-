package com.nuvio.app.features.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.PosterTicket
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketMark
import com.nuvio.app.core.ui.TicketShelfHeader
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.home.ticket.ticketMinutes
import com.nuvio.app.features.insights.localEpochDay
import com.nuvio.app.features.livetv.ondemand.OnDemandRepository
import com.nuvio.app.features.livetv.ondemand.VodItem
import com.nuvio.app.features.livetv.ondemand.VodKind
import com.nuvio.app.features.livetv.ondemand.VodSort
import com.nuvio.app.features.livetv.model.LiveTvClock
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.livetv_rec_watched
import nuvio.composeapp.generated.resources.livetv_vod_movies
import nuvio.composeapp.generated.resources.livetv_vod_series
import nuvio.composeapp.generated.resources.ticket_vod_picks
import nuvio.composeapp.generated.resources.ticket_vod_surprise
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

/** "7.8", or null when the provider gave no usable rating. */
internal fun vodRating(item: VodItem): String? =
    item.rating?.trim()?.toDoubleOrNull()?.takeIf { it > 0.0 && it <= 10.0 }?.let { ((it * 10).toInt() / 10.0).toString() }

@Composable
private fun VodPicture(poster: String?, fallback: String?, title: String, modifier: Modifier) {
    val colors = MaterialTheme.nuvio.colors
    var failed by remember(poster) { mutableStateOf(false) }
    val shown = if (failed) fallback?.takeIf { it != poster } else poster ?: fallback
    Box(modifier.background(colors.background.copy(alpha = 0.6f)), Alignment.Center) {
        if (!shown.isNullOrBlank()) AsyncImage(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
        else TicketTitle(title, 19.sp, Modifier.padding(8.dp), colors.textMuted, maxLines = 5)
    }
}

/** A title of On Demand as a poster ticket, with its year and rating below the tear line. */
@Composable
internal fun VodPosterTicket(item: VodItem, title: String, poster: String?, watched: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PosterTicket(
            left = item.year?.toString() ?: stringResource(if (item.kind == VodKind.MOVIE) Res.string.livetv_vod_movies else Res.string.livetv_vod_series),
            right = vodRating(item)?.let { "★ $it" }.orEmpty(), onClick = onClick, onLongClick = onClick,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                VodPicture(poster, item.icon, title, Modifier.fillMaxSize())
                if (watched) TicketMark(Icons.Rounded.Check, stringResource(Res.string.livetv_rec_watched), Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Every day in another place of the shuffled list. Days next to each other must not start next to each other. */
internal fun dailySeed(day: Long): Long = (day * 314_159_265L).mod(1_999_999_999L) + 1L

/** Titles that say something about themselves come first; the order stays as it was otherwise. */
internal fun bestDescribed(items: List<VodItem>, count: Int): List<VodItem> =
    items.sortedByDescending { (if (it.icon.isNullOrBlank()) 0 else 4) + (if (it.plot.isNullOrBlank()) 0 else 2) + (if (vodRating(it) == null) 0 else 1) }.take(count)

/** Six picks a day out of everything you have, and a button that opens any title. */
@Composable
internal fun VodPicks(kind: VodKind, hidden: Set<String>, merge: Boolean, version: Int, onItem: (VodItem) -> Unit) {
    val scope = rememberCoroutineScope()
    suspend fun shuffled(limit: Int, seed: Long): List<VodItem> =
        OnDemandRepository.items(kind, null, hidden, limit, 0, VodSort.SHUFFLE, merge, seed).filterNot { OnDemandRepository.isAdult(it) }
    val picks by produceState(emptyList<VodItem>(), kind, hidden, merge, version) {
        value = bestDescribed(shuffled(36, dailySeed(localEpochDay(LiveTvClock.nowMs()))), 6)
    }
    if (picks.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TicketShelfHeader(
            stringResource(Res.string.ticket_vod_picks), Modifier.padding(horizontal = 16.dp), action = stringResource(Res.string.ticket_vod_surprise),
            onViewAllClick = { scope.launch { shuffled(12, Random.nextLong(1L, 2_000_000_000L)).firstOrNull()?.let(onItem) } },
        )
        BoxWithConstraints {
            val width = min(maxWidth - 48.dp, 420.dp)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(picks, key = { it.uid }) { item ->
                    val match = rememberVodMatch(item)
                    PickTicket(item, match?.title ?: item.displayTitle, match?.poster?.takeIf { it.isNotBlank() } ?: item.icon, Modifier, width) { onItem(item) }
                }
            }
        }
    }
}

@Composable
internal fun PickTicket(item: VodItem, title: String, poster: String?, modifier: Modifier, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    TicketFrame(
        width = width, height = 174.dp, stubWidth = 116.dp, modifier = modifier, stubFirst = true, onClick = onClick, onLongClick = onClick,
        stub = { VodPicture(poster, item.icon, title, Modifier.fillMaxSize()) },
    ) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 13.dp, top = 13.dp, bottom = 11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TicketTitle(title, 27.sp, maxLines = 2)
            val minutes = ((item.durationSecs ?: 0L) / 60L).toInt()
            val facts = listOfNotNull(item.year?.toString(), vodRating(item)?.let { "★ $it" }, if (minutes > 0) ticketMinutes(minutes).lowercase() else null)
            if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = colors.accent, maxLines = 1)
            item.genre?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            item.plot?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start)
            }
        }
    }
}

/** The orders of a whole group, one tap each. */
@Composable
internal fun VodSortChips(sort: VodSort, count: Int?, onSort: (VodSort) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count != null) TicketTitle(count.toString(), 25.sp, Modifier.padding(end = 4.dp, top = 2.dp), MaterialTheme.nuvio.colors.accent)
        (listOf(sort) + (VodSort.entries - sort)).forEach { TicketChip(stringResource(it.labelRes), it == sort) { onSort(it) } }
    }
}
