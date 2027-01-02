package com.nuvio.app.features.details.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.FactsTicket
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.TicketFact
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.partsTicket
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.isReleasedBy
import com.nuvio.app.features.details.parseRuntimeMinutes
import com.nuvio.app.features.home.ticket.ticketMinutes
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import com.nuvio.app.tv.rememberTvFirstFocus
import com.nuvio.app.tv.tvFocus
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.details_director
import nuvio.composeapp.generated.resources.details_writer
import nuvio.composeapp.generated.resources.ticket_detail_age
import nuvio.composeapp.generated.resources.ticket_detail_each
import nuvio.composeapp.generated.resources.ticket_detail_episodes
import nuvio.composeapp.generated.resources.ticket_detail_language
import nuvio.composeapp.generated.resources.ticket_detail_length
import nuvio.composeapp.generated.resources.ticket_detail_next
import nuvio.composeapp.generated.resources.ticket_detail_seasons
import nuvio.composeapp.generated.resources.ticket_detail_since
import nuvio.composeapp.generated.resources.ticket_detail_to_go
import nuvio.composeapp.generated.resources.ticket_detail_to_go_time
import nuvio.composeapp.generated.resources.ticket_detail_watched_of
import nuvio.composeapp.generated.resources.ticket_detail_year
import nuvio.composeapp.generated.resources.ticket_detail_years
import nuvio.composeapp.generated.resources.ticket_watched_all
import org.jetbrains.compose.resources.stringResource

/** The picture the open details page takes its colors from. Null outside the ticket look. */
internal val LocalDetailPicture = staticCompositionLocalOf<MutableState<String?>?> { null }

/** The details page in the colors of its own picture. */
@Composable
internal fun TicketDetailsTheme(content: @Composable () -> Unit) {
    if (LocalTicketLook.current) {
        val picture = remember { mutableStateOf<String?>(null) }
        CompositionLocalProvider(LocalDetailPicture provides picture) {
            TicketThemed(HomeTicketColors.of(picture.value) ?: TicketPalette.Amber, content)
        }
    } else content()
}

/** Play across the page, and everything else that can be done on one ticket below it, each with its name. */
@Composable
internal fun TicketDetailActions(
    playLabel: String,
    playEnabled: Boolean,
    actions: List<DetailSecondaryAction>,
    onPlayClick: () -> Unit,
    onPlayLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    val haptics = LocalHapticFeedback.current
    fun felt(act: () -> Unit): () -> Unit = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); act() }
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val ink = if (playEnabled) colors.onAccent else colors.textMuted
        val first = rememberTvFirstFocus(playEnabled)
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(4.dp)).background(if (playEnabled) colors.accent else colors.surfaceCard)
                .tvFocus(first.takeIf { playEnabled })
                .combinedClickable(enabled = playEnabled, role = Role.Button, onLongClick = onPlayLongClick, onClick = onPlayClick)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playEnabled) Icon(Icons.Rounded.PlayArrow, null, Modifier.size(30.dp), tint = ink)
            TicketTitle(playLabel, 26.sp, Modifier.padding(start = 6.dp, top = 2.dp), color = ink)
        }
        if (actions.isNotEmpty()) Row(Modifier.fillMaxWidth().height(66.dp).partsTicket(actions.map { 1f / actions.size })) {
            actions.forEachIndexed { i, action ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().tvFocus(first.takeIf { i == 0 && !playEnabled })
                        .combinedClickable(role = Role.Button, onLongClick = action.onLongClick, onClick = felt(action.onClick))
                        .semantics { contentDescription = action.label; selected = action.isActive }
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    val tint = if (action.isActive) colors.accent else colors.textPrimary
                    Icon(action.icon, null, Modifier.size(23.dp), tint = tint)
                    Text(
                        action.shortLabel, Modifier.padding(top = 4.dp).clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Where somebody is in a series: what is out, what of it they watched, and when it goes on. */
internal data class SeriesProgress(val watched: Int, val out: Int, val minutesLeft: Int, val next: MetaVideo?)

private val MetaDetails.numberedEpisodes: List<MetaVideo>
    get() = videos.filter { (it.season ?: 0) > 0 && it.episode != null }.distinctBy { it.season to it.episode }

/** Specials don't count. Null for anything that has no numbered episodes. */
internal fun seriesProgress(meta: MetaDetails, watchedKeys: Set<String>, progress: Map<String, WatchProgressEntry>, today: String): SeriesProgress? {
    val (out, coming) = meta.numberedEpisodes.ifEmpty { return null }.partition { it.isReleasedBy(today) }
    val left = out.filterNot { episode ->
        progress[buildPlaybackVideoId(meta.id, episode.season, episode.episode, episode.id)]?.isEffectivelyCompleted == true ||
            WatchingState.isEpisodeWatched(watchedKeys, meta.type, meta.id, episode)
    }
    val usual = parseRuntimeMinutes(meta.runtime) ?: 0
    return SeriesProgress(
        watched = out.size - left.size, out = out.size, minutesLeft = left.sumOf { it.runtime?.takeIf { m -> m > 0 } ?: usual },
        next = coming.filter { !it.released.isNullOrBlank() }.minByOrNull { it.released.orEmpty() },
    )
}

/** "2012–18" for a series that is over, otherwise the year it began or came out. */
internal fun detailYears(meta: MetaDetails): String? {
    val years = Regex("""(?:19|20)\d{2}""").findAll(meta.releaseInfo.orEmpty()).map { it.value }.toList()
    val first = years.firstOrNull() ?: return null
    val over = meta.status?.trim()?.lowercase() in setOf("ended", "canceled", "cancelled")
    val last = years.last().takeIf { it > first } ?: meta.lastAirDate?.take(4)?.takeIf { over && it.length == 4 && it.all(Char::isDigit) && it > first }
    return if (last == null) first else if (last.take(2) == first.take(2)) "$first–${last.takeLast(2)}" else "$first–$last"
}

@Composable
private fun detailFacts(meta: MetaDetails): List<TicketFact> {
    val episodes = remember(meta.videos) { meta.numberedEpisodes }
    val years = remember(meta.releaseInfo, meta.lastAirDate, meta.status) { detailYears(meta) }
    val minutes = parseRuntimeMinutes(meta.runtime)?.takeIf { it > 0 }
    val length = minutes?.let { ticketMinutes(it) } ?: meta.runtime?.trim()?.takeIf { it.isNotEmpty() && minutes == null && parseRuntimeMinutes(it) == null }
    val series = episodes.isNotEmpty()
    return listOfNotNull(
        years?.let {
            val about = if ('–' in it) Res.string.ticket_detail_years else if (series) Res.string.ticket_detail_since else Res.string.ticket_detail_year
            TicketFact(it, stringResource(about))
        },
        if (series) TicketFact(episodes.distinctBy { it.season }.size.toString(), stringResource(Res.string.ticket_detail_seasons)) else null,
        if (series) TicketFact(episodes.size.toString(), stringResource(Res.string.ticket_detail_episodes)) else null,
        length?.let { TicketFact(it, stringResource(if (series) Res.string.ticket_detail_each else Res.string.ticket_detail_length)) },
        meta.ageRating?.trim()?.takeIf { it.isNotEmpty() }?.let { TicketFact(it, stringResource(Res.string.ticket_detail_age)) },
        meta.language?.trim()?.takeIf { !series && it.isNotEmpty() && it.length <= 3 }?.let { TicketFact(it.uppercase(), stringResource(Res.string.ticket_detail_language)) },
    )
}

/** What there is to know at a glance: the facts, the ratings, how far you are, the story and who made it. */
@Composable
internal fun TicketDetailOverview(
    meta: MetaDetails,
    showOverallRatings: Boolean,
    isMdbListActive: Boolean,
    ratingOrder: List<String>,
    horizontalScrollPadding: Dp,
    watchedKeys: Set<String>,
    progressByVideoId: Map<String, WatchProgressEntry>,
) {
    val colors = MaterialTheme.nuvio.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FactsTicket(detailFacts(meta))
        TicketRatings(meta, showOverallRatings, isMdbListActive, ratingOrder, horizontalScrollPadding)
        val media = remember(meta) { meta.ratingReference() }
        val rating by rememberRatingState(media)
        if (rating.isAvailable) DetailRating(media = media, title = meta.name, state = rating)
        remember(meta, watchedKeys, progressByVideoId) { seriesProgress(meta, watchedKeys, progressByVideoId, CurrentDateProvider.todayIsoDate()) }
            ?.takeIf { it.out > 0 || it.next != null }?.let { ProgressTicket(it) }
        if (meta.director.isNotEmpty()) MetaLabelValueRow(stringResource(Res.string.details_director), meta.director.joinToString(", "))
        if (meta.writer.isNotEmpty()) MetaLabelValueRow(stringResource(Res.string.details_writer), meta.writer.joinToString(", "))
        meta.description?.takeIf { it.isNotBlank() }?.let {
            ExpandableDescription(text = it, collapsedMaxLines = 4, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
        }
        meta.awards?.trim()?.takeIf { it.isNotEmpty() && !it.equals("N/A", ignoreCase = true) }?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.EmojiEvents, null, Modifier.size(20.dp), tint = colors.accent)
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun ProgressTicket(progress: SeriesProgress) {
    val colors = MaterialTheme.nuvio.colors
    val left = progress.out - progress.watched
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard)) {
        if (progress.out > 0) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(
                    if (left == 0) stringResource(Res.string.ticket_watched_all) else stringResource(Res.string.ticket_detail_watched_of, progress.watched, progress.out),
                    21.sp, Modifier.weight(1f).padding(top = 2.dp),
                )
                if (left > 0) Text(
                    if (progress.minutesLeft > 0) stringResource(Res.string.ticket_detail_to_go_time, left, ticketMinutes(progress.minutesLeft).lowercase())
                    else stringResource(Res.string.ticket_detail_to_go, left),
                    style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1,
                )
            }
            if (progress.watched > 0) TicketProgress(progress.watched.toFloat() / progress.out)
        }
        progress.next?.let { next ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TicketTag(stringResource(Res.string.ticket_detail_next), size = 15.sp)
                Text(
                    listOfNotNull(localizedSeasonEpisodeCode(next.season, next.episode), next.released?.let(::formatReleaseDateForDisplay)).joinToString(" · "),
                    Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1,
                )
            }
        }
    }
}

/** Facts in two columns, what each is above its value. [website] opens in the browser. */
@Composable
internal fun TicketInfoGrid(rows: List<Pair<String, String>>, website: Pair<String, String>?) {
    val colors = MaterialTheme.nuvio.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEach { (about, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(about, style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (website != null) {
            val browser = LocalUriHandler.current
            Text(
                website.first, Modifier.clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button) { runCatching { browser.openUri(website.second) } }.padding(vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = colors.accent,
            )
        }
    }
}
