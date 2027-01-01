package com.nuvio.app.features.home.ticket

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.i18n.localizedShortMonthName
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.calendar.EntryArtwork
import com.nuvio.app.features.cloud.cloudLibraryDisplayArtworkUrl
import com.nuvio.app.features.home.components.HomeUpcomingEpisode
import com.nuvio.app.features.home.components.continueWatchingCardArtworkUrl
import com.nuvio.app.features.home.components.continuewatchingImageModel
import com.nuvio.app.features.home.components.fallbackUrlForArtwork
import com.nuvio.app.features.home.components.isCloudLibraryItem
import com.nuvio.app.features.home.components.shouldBlurContinueWatchingArtwork
import com.nuvio.app.features.shuffle.ShuffleBadge
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.computeAirDateBadgeText
import com.nuvio.app.features.watchprogress.computePremiereBadgeText
import com.nuvio.app.features.watchprogress.rememberEpisodesLeft
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.cw_new_episode
import nuvio.composeapp.generated.resources.cw_new_season
import nuvio.composeapp.generated.resources.cw_premiere
import nuvio.composeapp.generated.resources.home_continue_watching_up_next
import nuvio.composeapp.generated.resources.library_source_cloud
import nuvio.composeapp.generated.resources.media_movie
import nuvio.composeapp.generated.resources.sagas_special
import nuvio.composeapp.generated.resources.streams_episode_badge
import nuvio.composeapp.generated.resources.ticket_ep_left
import nuvio.composeapp.generated.resources.ticket_episode
import nuvio.composeapp.generated.resources.ticket_hours_minutes
import nuvio.composeapp.generated.resources.ticket_left
import nuvio.composeapp.generated.resources.ticket_minutes
import nuvio.composeapp.generated.resources.upcoming_out_today
import org.jetbrains.compose.resources.stringResource

/** A small ticket: [main] on one side of the tear line and [stub], as wide as [stubWidth], on the other. */
@Composable
internal fun TicketFrame(
    width: Dp,
    height: Dp,
    stubWidth: Dp,
    modifier: Modifier = Modifier,
    stubFirst: Boolean = false,
    stubColor: Color = MaterialTheme.nuvio.colors.surfaceCard,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    stub: @Composable BoxScope.() -> Unit,
    main: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 9.dp, cut = if (stubFirst) stubWidth else -stubWidth, horizontal = false)
    val stubBox = @Composable { Box(Modifier.width(stubWidth).fillMaxHeight().background(stubColor), Alignment.Center, content = stub) }
    Row(
        modifier.size(width, height).clip(shape).background(colors.surfaceCard)
            .tearLine(shape, if (stubFirst) colors.background.copy(alpha = 0.7f) else colors.accent.copy(alpha = 0.75f))
            .posterCardClickable(onClick = onClick, onLongClick = onLongClick, zoomCornerRadius = 4.dp),
    ) {
        if (stubFirst) stubBox()
        Box(Modifier.weight(1f).fillMaxHeight(), content = main)
        if (!stubFirst) stubBox()
    }
}

/** A number with what it counts, as on the stub of a ticket. */
@Composable
internal fun StubNumber(number: String, unit: String, size: TextUnit = 38.sp, color: Color = MaterialTheme.nuvio.colors.textPrimary) {
    TicketTitle(number, size, color = color)
    StubLine(unit, color.copy(alpha = color.alpha * 0.85f))
}

@Composable
internal fun StubLine(text: String, color: Color, maxLines: Int = 1) = Text(
    text, color = color, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.labelSmall,
)

/** The name and what is said about it, under or beside a ticket. */
@Composable
internal fun TicketCaption(name: String, about: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!about.isNullOrBlank()) Text(about, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "23M" or "1H 12M". */
@Composable
internal fun ticketMinutes(minutes: Int): String =
    if (minutes < 60) stringResource(Res.string.ticket_minutes, minutes) else stringResource(Res.string.ticket_hours_minutes, minutes / 60, minutes % 60)

private val ContinueWatchingItem.minutesLeft: Int?
    get() {
        if (progressFraction <= 0f || durationMs <= 0L) return null
        val at = if (resumePositionMs > 0L) resumePositionMs else (durationMs * progressFraction.coerceIn(0f, 1f)).toLong()
        return ((durationMs - at).coerceAtLeast(0L) / 60_000L).toInt().coerceAtLeast(1)
    }

/** What you are watching: the picture, how far you are, and on the stub the episodes and minutes left. */
@Composable
internal fun ContinueTicket(
    item: ContinueWatchingItem,
    useEpisodeThumbnails: Boolean,
    blurNextUp: Boolean,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.nuvio.colors
    val artwork = item.continueWatchingCardArtworkUrl(useEpisodeThumbnails, preferBackdropForNextUp = false)
    val model = continuewatchingImageModel(cloudLibraryDisplayArtworkUrl(artwork), item.fallbackUrlForArtwork(artwork))
    val hidden = item.shouldBlurContinueWatchingArtwork(blurNextUp, useEpisodeThumbnails, artwork)
    val season = item.seasonNumber
    val episode = item.episodeNumber
    val minutes = item.minutesLeft
    Column(Modifier.width(ContinueTicketWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TicketFrame(
            width = ContinueTicketWidth, height = 124.dp, stubWidth = 86.dp, onClick = onClick, onLongClick = onLongClick,
            stub = {
                // The end of the picture, out of focus, so the stub looks torn from the same sheet.
                AsyncImage(model, null, Modifier.fillMaxSize().blur(22.dp), alignment = Alignment.CenterEnd, contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(colors.surfaceCard.copy(alpha = 0.82f)))
                Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ContinueStub(item, minutes)
                }
            },
        ) {
            AsyncImage(
                model, item.title, Modifier.fillMaxSize().then(if (hidden) Modifier.blur(18.dp) else Modifier),
                contentScale = if (item.isCloudLibraryItem()) ContentScale.Fit else ContentScale.Crop,
            )
            if (item.shufflePlayback) ShuffleBadge(Modifier.align(Alignment.TopStart).padding(8.dp))
            if (item.progressFraction > 0f) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.55f)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(item.progressFraction.coerceIn(0.02f, 1f)).height(5.dp).background(colors.accent))
            }
        }
        TicketCaption(
            item.title,
            when {
                season != null && episode != null -> listOfNotNull(stringResource(Res.string.streams_episode_badge, season, episode), localizedEpisodeTitle(item.episodeTitle, episode)).joinToString(" · ")
                item.isCloudLibraryItem() -> stringResource(Res.string.library_source_cloud)
                else -> stringResource(Res.string.media_movie)
            },
        )
    }
}

internal val ContinueTicketWidth = 292.dp

@Composable
private fun ColumnScope.ContinueStub(item: ContinueWatchingItem, minutes: Int?) {
    val colors = MaterialTheme.nuvio.colors
    val left = rememberEpisodesLeft(item)
    val today = CurrentDateProvider.todayIsoDate()
    when {
        // A special is not one of the episodes that are left, so the stub says what it is instead of a number.
        item.seasonNumber == 0 && minutes != null -> {
            StubLine(stringResource(Res.string.sagas_special), colors.textPrimary.copy(alpha = 0.85f))
            Spacer(Modifier.height(5.dp))
            StubNumber(ticketMinutes(minutes), stringResource(Res.string.ticket_left), size = if (minutes < 60) 32.sp else 24.sp, color = colors.accent)
            return
        }
        item.seasonNumber == 0 -> TicketTitle(stringResource(Res.string.sagas_special), 22.sp)
        left != null -> StubNumber(left.count.toString(), stringResource(Res.string.ticket_ep_left))
        item.episodeNumber != null -> StubNumber("E${item.episodeNumber}", stringResource(Res.string.ticket_episode))
        minutes != null -> {
            StubNumber(ticketMinutes(minutes), stringResource(Res.string.ticket_left), size = if (minutes < 60) 36.sp else 26.sp, color = colors.accent)
            return
        }
    }
    val second = when {
        minutes != null -> null
        item.isPremiere -> computePremiereBadgeText(item.released, today) ?: stringResource(Res.string.cw_premiere)
        item.isReleaseAlert -> stringResource(if (item.isNewSeasonRelease) Res.string.cw_new_season else Res.string.cw_new_episode)
        else -> computeAirDateBadgeText(item.released, today, short = true) ?: stringResource(Res.string.home_continue_watching_up_next)
    }
    if (item.episodeNumber != null) {
        Spacer(Modifier.height(5.dp))
        Box(Modifier.width(44.dp).height(1.dp).background(colors.textPrimary.copy(alpha = 0.28f)))
        Spacer(Modifier.height(5.dp))
    }
    if (minutes != null) {
        TicketTitle(ticketMinutes(minutes), 20.sp, color = colors.accent)
        StubLine(stringResource(Res.string.ticket_left), colors.accent)
    } else if (second != null) StubLine(second, colors.accent, maxLines = 2)
}

/** The next episode of a show: the day on the stub, the rest beside it. */
@Composable
internal fun UpcomingTicket(episode: HomeUpcomingEpisode, todayIso: String, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val day = Instant.fromEpochMilliseconds(episode.releasedAtMs).toLocalDateTime(TimeZone.currentSystemDefault()).date
    TicketFrame(
        width = 316.dp, height = 104.dp, stubWidth = 78.dp, stubFirst = true, stubColor = colors.accent, onClick = onClick,
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                @Suppress("DEPRECATION")
                TicketTitle(localizedShortMonthName(day.monthNumber).uppercase(), 19.sp, color = colors.onAccent)
                @Suppress("DEPRECATION")
                TicketTitle(day.dayOfMonth.toString(), 46.sp, color = colors.onAccent)
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    // Already out, and still here because that was today.
                    computeAirDateBadgeText(episode.released, todayIso, short = true) ?: stringResource(Res.string.upcoming_out_today),
                    style = MaterialTheme.typography.labelMedium, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    episode.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(stringResource(Res.string.streams_episode_badge, episode.season, episode.episode), localizedEpisodeTitle(episode.title, episode.episode)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            EntryArtwork(episode.artwork, episode.blurArtwork, Modifier.width(94.dp).fillMaxHeight().background(colors.surface))
        }
    }
}
