package com.nuvio.app.features.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.features.home.ticket.UpcomingTicket
import com.nuvio.app.features.calendar.CalendarUiState
import com.nuvio.app.features.calendar.EntryArtwork
import com.nuvio.app.features.calendar.artworkUrl
import com.nuvio.app.features.calendar.blursArtwork
import com.nuvio.app.features.livetv.calendar.CalendarKind
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.computeAirDateBadgeText
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.streams_episode_badge
import nuvio.composeapp.generated.resources.upcoming_out_today
import nuvio.composeapp.generated.resources.upcoming_section_title
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Immutable
internal data class HomeUpcomingEpisode(
    val contentId: String,
    val contentType: String,
    val name: String,
    val season: Int,
    val episode: Int,
    val title: String?,
    val released: String,
    val releasedAtMs: Long,
    val artwork: String?,
    val blurArtwork: Boolean = false,
    val poster: String? = null,
) {
    val key: String get() = "$contentId|$season|$episode"
}

/**
 * The next episode of each show, soonest first: Nuvio's own calendar (library and shows being watched),
 * then the shows on the Calendar page, then the cards Continue Watching would have shown. An episode the
 * Calendar page lists too gets the date from there, so both always say the same day.
 * The same episode from two of them is listed once, also when they use different ids for the show. Two shows that
 * only share their name both stay. One that came out since [todayStartMs] stays for the rest of the day, until it is watched.
 */
internal fun homeUpcomingEpisodes(
    calendar: CalendarUiState,
    listed: List<com.nuvio.app.features.livetv.calendar.CalendarEntry>,
    continueWatching: List<ContinueWatchingItem>,
    nowMs: Long,
    hiddenIds: Set<String> = emptySet(),
    todayStartMs: Long = nowMs + 1,
    isWatched: (HomeUpcomingEpisode) -> Boolean = { false },
): List<HomeUpcomingEpisode> {
    val own = calendar.days.asSequence().flatMap { it.entries }.map { entry ->
        val artwork = entry.artworkUrl(calendar.useEpisodeThumbnails)
        HomeUpcomingEpisode(
            contentId = entry.contentId,
            contentType = entry.contentType,
            name = entry.name,
            season = entry.episode.season,
            episode = entry.episode.episode,
            title = entry.episode.title,
            released = entry.episode.released,
            releasedAtMs = entry.releasedAt,
            artwork = artwork,
            blurArtwork = entry.blursArtwork(artwork, calendar.blurUnwatchedEpisodes),
            poster = entry.poster,
        )
    }
    val listedEpisodes = listed.filter { it.kind == CalendarKind.EPISODE && !it.contentId.startsWith("calendar:") }
    val live = listedEpisodes.asSequence().filterNot { it.watched }.mapNotNull { entry ->
        val at = entry.airMs ?: entry.dayMs
        HomeUpcomingEpisode(
            contentId = entry.contentId,
            contentType = entry.type,
            name = entry.title,
            season = entry.season ?: return@mapNotNull null,
            episode = entry.episode ?: return@mapNotNull null,
            title = entry.episodeTitle.takeUnless { entry.spoiler },
            released = Instant.fromEpochMilliseconds(at).toString(),
            releasedAtMs = at,
            artwork = entry.episodeImage.takeUnless { entry.spoiler } ?: entry.background ?: entry.poster,
            poster = entry.poster,
        )
    }
    val watching = continueWatching.asSequence().mapNotNull { item ->
        val released = item.released ?: return@mapNotNull null
        HomeUpcomingEpisode(
            contentId = item.parentMetaId,
            contentType = item.parentMetaType,
            name = item.title,
            season = item.seasonNumber ?: return@mapNotNull null,
            episode = item.episodeNumber ?: return@mapNotNull null,
            title = item.episodeTitle,
            released = released,
            releasedAtMs = parseEpisodeReleaseEpochMs(released) ?: return@mapNotNull null,
            artwork = item.background ?: item.poster ?: item.imageUrl,
            poster = item.poster,
        )
    }
    // Every episode on the Calendar page, also those already out: an add-on may still have a later day for them.
    val byId = HashMap<String, com.nuvio.app.features.livetv.calendar.CalendarEntry>()
    val byName = HashMap<String, com.nuvio.app.features.livetv.calendar.CalendarEntry>()
    for (entry in listedEpisodes) {
        val season = entry.season ?: continue
        val first = entry.episode ?: continue
        // A whole season at once is one entry.
        for (number in first..maxOf(first, entry.lastEpisode ?: first)) {
            byId["${entry.contentId}|$season|$number"] = entry
            byName.getOrPut("${entry.title.trim().lowercase()}|$season|$number") { entry }
        }
    }
    // Shows the add-ons know under another id than the Calendar page.
    val sameShow = HashMap<String, String>()
    val dated = (own + watching).mapNotNull { episode ->
        val entry = byId[episode.key]
            ?: byName["${episode.name.trim().lowercase()}|${episode.season}|${episode.episode}"]
            ?: return@mapNotNull episode
        sameShow[episode.contentId] = entry.contentId
        val at = entry.airMs ?: entry.dayMs
        if (entry.watched && at <= nowMs) return@mapNotNull null
        episode.copy(released = Instant.fromEpochMilliseconds(at).toString(), releasedAtMs = at)
    }.toList()
    return (dated.asSequence() + live)
        .filter { it.releasedAtMs > nowMs || (it.releasedAtMs >= todayStartMs && !isWatched(it)) }
        .filter { it.contentId !in hiddenIds && (sameShow[it.contentId] ?: it.contentId) !in hiddenIds }
        .sortedWith(compareBy({ it.releasedAtMs }, { it.name }, { it.season }, { it.episode }))
        // Before the names: or the show would come back under its other id with the episode after that.
        .distinctBy { sameShow[it.contentId] ?: it.contentId }
        .distinctBy { "${it.name.trim().lowercase()}|${it.season}|${it.episode}" }
        .toList()
}

@Composable
internal fun HomeUpcomingSection(
    episodes: List<HomeUpcomingEpisode>,
    layout: ContinueWatchingLayout,
    sectionPadding: Dp,
    listState: LazyListState,
    onClick: (HomeUpcomingEpisode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = CurrentDateProvider.todayIsoDate()
    NuvioShelfSection(
        title = stringResource(Res.string.upcoming_section_title),
        entries = episodes,
        modifier = modifier,
        headerHorizontalPadding = sectionPadding,
        rowContentPadding = PaddingValues(horizontal = sectionPadding),
        itemSpacing = 12.dp,
        key = { it.key },
        state = listState,
    ) { episode ->
        if (LocalTicketLook.current) UpcomingTicket(episode, today) { onClick(episode) }
        else UpcomingCard(episode, today, layout, onClick = { onClick(episode) })
    }
}

@Composable
private fun UpcomingCard(
    episode: HomeUpcomingEpisode,
    todayIso: String,
    layout: ContinueWatchingLayout,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .width(layout.wideCardWidth)
            .height(UpcomingCardHeight)
            .clip(shape)
            .background(colors.surfaceCard)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick),
    ) {
        EntryArtwork(
            url = episode.artwork,
            blur = episode.blurArtwork,
            modifier = Modifier.fillMaxHeight().aspectRatio(UpcomingArtworkRatio).background(colors.surface),
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, androidx.compose.ui.Alignment.CenterVertically),
        ) {
            (computeAirDateBadgeText(episode.released, todayIso)
                // Already out, and still here because that was today.
                ?: stringResource(Res.string.upcoming_out_today)).let { badge ->
                Text(
                    text = badge.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent,
                    maxLines = 1,
                )
            }
            Text(
                text = episode.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val code = stringResource(Res.string.streams_episode_badge, episode.season, episode.episode)
            Text(
                text = listOfNotNull(code, localizedEpisodeTitle(episode.title, episode.episode)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val UpcomingCardHeight = 88.dp
private const val UpcomingArtworkRatio = 1.2f
