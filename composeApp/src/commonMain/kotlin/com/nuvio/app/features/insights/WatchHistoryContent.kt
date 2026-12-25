package com.nuvio.app.features.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatLocalTime
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.i18n.localizedShortWeekdayName
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.features.calendar.relativeDayLabel
import com.nuvio.app.features.calendar.rememberDateText
import com.nuvio.app.features.watching.domain.isoEpochDay
import com.nuvio.app.features.watchstats.watchStatsLocalDay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The device's day of a moment: days since 1970. */
internal fun localEpochDay(ms: Long): Long = isoEpochDay(watchStatsLocalDay(ms).key)

@Composable
internal fun dayText(ms: Long): String = epochDayText(remember(ms) { localEpochDay(ms) })

@Composable
private fun epochDayText(day: Long): String {
    val today = remember { localEpochDay(EpisodeReleaseDatePlatform.nowEpochMs()) }
    return relativeDayLabel(day, today) ?: rememberDateText(day, "EEEdMMMy")
}

@Composable
internal fun durationText(ms: Long): String = minutesText(if (ms in 1..59_999) 1 else ms / 60_000)

@Composable
private fun minutesText(minutes: Long): String =
    if (minutes >= 60) stringResource(Res.string.watch_stats_duration_hours_minutes, (minutes / 60).toInt(), (minutes % 60).toInt())
    else stringResource(Res.string.watch_stats_duration_minutes, minutes.toInt())

@Composable
private fun TitleStatus.label(): String = stringResource(
    when (this) {
        TitleStatus.WATCHING -> Res.string.insights_watching
        TitleStatus.PAUSED -> Res.string.insights_on_hold
        TitleStatus.UP_TO_DATE -> Res.string.insights_up_to_date
        TitleStatus.FINISHED -> Res.string.insights_finished
    },
)

/** Overview: what the player timed itself. */
@Composable
internal fun ActivityCard(totals: HistoryTotals, titles: Map<String, HistoryTitle>) {
    NuvioSurfaceCard {
        CardTitle(stringResource(Res.string.insights_activity))
        val since = totals.sinceMs
        if (since == null) {
            Note(stringResource(Res.string.insights_activity_start))
            return@NuvioSurfaceCard
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure(durationText(totals.todayMs), stringResource(Res.string.watch_stats_today), Modifier.weight(1f))
            Figure(durationText(totals.weekMs), stringResource(Res.string.insights_seven_days), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure(durationText(totals.monthMs), stringResource(Res.string.insights_thirty_days), Modifier.weight(1f))
            Figure(durationText(totals.allMs), stringResource(Res.string.watch_stats_all_time), Modifier.weight(1f))
        }
        WeekBars(totals.week)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Note(stringResource(Res.string.insights_finished_here, totals.episodesFinished, totals.filmsFinished))
            if (totals.longestStreak > 1) Note(stringResource(Res.string.insights_streak, totals.streak, totals.longestStreak))
            totals.favourite?.let { (key, ms) ->
                titles[key]?.let { Note(stringResource(Res.string.insights_favourite, it.name, durationText(ms))) }
            }
            Note(stringResource(Res.string.insights_activity_since, dayText(since)))
        }
    }
}

@Composable
private fun WeekBars(week: List<HistoryDay>) {
    val most = week.maxOf { it.watchedMs }
    if (most <= 0) {
        Box(Modifier.height(12.dp))
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.Bottom) {
        week.forEach { day ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val minutes = (day.watchedMs + 30_000) / 60_000
                Text(
                    when {
                        minutes <= 0 -> ""
                        minutes < 60 -> stringResource(Res.string.insights_bar_minutes, minutes.toInt())
                        else -> stringResource(Res.string.insights_bar_hours, "${minutes / 60}.${minutes % 60 / 6}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Box(
                    Modifier.padding(vertical = 4.dp).width(20.dp)
                        .height(if (day.watchedMs > 0) (90f * day.watchedMs / most).coerceAtLeast(3f).dp else 1.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (day.watchedMs > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
                Text(
                    localizedShortWeekdayName(day.weekday),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Note(label)
    }
}

/** One film or show: how far, how much is left, and since when. */
@Composable
internal fun TitleHistoryCard(item: TitleHistory, onClick: () -> Unit) {
    NuvioSurfaceCard(Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Poster(item.title.poster)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        item.title.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(item.status.label(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Progress(item)
                Note(item.lastAtMs.takeIf { it > 0 }?.let { stringResource(Res.string.insights_last_watched, dayText(it)) }.orEmpty())
            }
        }
    }
}

@Composable
private fun Progress(item: TitleHistory) {
    if (item.title.isShow) {
        Text(
            if (item.episodesOut > 0) stringResource(Res.string.insights_episodes_of, item.episodesOut - item.episodesLeft, item.episodesOut)
            else stringResource(Res.string.insights_episodes_watched, item.episodesWatched),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (item.episodesOut > 0) Bar(item.fraction)
        if (item.episodesLeft > 0) {
            val minutes = item.minutesLeft?.takeIf { it > 0 }
            Note(
                if (minutes != null) stringResource(Res.string.insights_left_time, item.episodesLeft, minutesText(minutes))
                else stringResource(Res.string.insights_left, item.episodesLeft),
            )
        }
        if (item.episodesToCome > 0) Note(stringResource(Res.string.insights_to_come, item.episodesToCome))
    } else {
        if (item.status == TitleStatus.FINISHED) {
            if (item.timesFinished > 1) Note(stringResource(Res.string.insights_times, item.timesFinished))
        } else {
            Text(
                stringResource(Res.string.insights_stopped_at, (item.fraction * 100).toInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            item.minutesLeft?.takeIf { it > 0 }?.let { Note(stringResource(Res.string.insights_time_left, minutesText(it))) }
        }
        Bar(item.fraction)
    }
}

@Composable
private fun Bar(fraction: Float) = LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))

@Composable
private fun Poster(url: String?) = AsyncImage(
    model = url,
    contentDescription = null,
    modifier = Modifier.size(width = 60.dp, height = 90.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    contentScale = ContentScale.Crop,
)

/** Everything about one film or show: each episode, watched or not, with its dates. */
@Composable
internal fun TitleHistoryScreen(
    item: TitleHistory,
    plays: List<WatchPlay>,
    seasons: Map<Int, List<Int>>,
    onOpenTitle: () -> Unit,
    onRemovePlay: (WatchPlay) -> Unit,
    onRemoveTitle: () -> Unit,
    onBack: () -> Unit,
) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    var removing by remember { mutableStateOf(false) }
    val watched = remember(item) { item.episodes.associateBy { it.season to it.episode } }
    val shown = remember(item, seasons) {
        (seasons.flatMap { (season, episodes) -> episodes.map { season to it } } + watched.keys).distinct()
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sorted() }
            // Specials last.
            .toList().sortedBy { (season, _) -> if (season <= 0) Int.MAX_VALUE else season }
    }
    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = item.title.name, onBack = onBack) }
        item {
            NuvioSurfaceCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Poster(item.title.poster)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CardTitle(item.status.label())
                        Progress(item)
                    }
                }
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (item.firstAtMs > 0) Note(stringResource(Res.string.insights_first_watched, dayText(item.firstAtMs)))
                    if (item.lastAtMs > 0) Note(stringResource(Res.string.insights_last_watched, dayText(item.lastAtMs)))
                    if (item.watchedMs > 0) Note(stringResource(Res.string.insights_time_here, durationText(item.watchedMs)))
                }
            }
        }
        item { NuvioPrimaryButton(text = stringResource(Res.string.insights_open_title), onClick = onOpenTitle) }
        shown.forEach { (season, episodes) ->
            item(key = "season:$season") {
                val seen = episodes.count { watched[season to it]?.finished == true }
                CardTitle(
                    if (season <= 0) stringResource(Res.string.insights_specials)
                    else stringResource(Res.string.past_watches_season, season, seen, episodes.size),
                )
            }
            items(episodes, key = { "episode:$season:$it" }) { episode -> EpisodeRow(episode, watched[season to episode]) }
        }
        if (plays.isNotEmpty()) {
            item { CardTitle(stringResource(Res.string.insights_every_time)) }
            items(plays) { play -> PlayRow(play, name = null, showDay = true, onClick = null, onRemove = { onRemovePlay(play) }) }
            item {
                OutlinedButton(onClick = { removing = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.insights_remove_title))
                }
            }
        }
    }
    NuvioStatusModal(
        title = stringResource(Res.string.insights_remove_title),
        message = stringResource(Res.string.insights_remove_message, item.title.name),
        isVisible = removing,
        destructive = true,
        confirmText = stringResource(Res.string.action_remove),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            removing = false
            onRemoveTitle()
        },
        onDismiss = { removing = false },
    )
}

@Composable
private fun EpisodeRow(episode: Int, seen: EpisodeHistory?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            episode.toString(),
            modifier = Modifier.width(36.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                seen?.title ?: stringResource(Res.string.insights_episode, episode),
                style = MaterialTheme.typography.bodyMedium,
                color = if (seen == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val parts = if (seen == null) listOf(stringResource(Res.string.insights_not_watched)) else listOfNotNull(
                when {
                    !seen.finished -> stringResource(Res.string.insights_stopped_at, (seen.fraction * 100).toInt())
                    seen.markedOnly -> stringResource(Res.string.insights_marked)
                    else -> stringResource(Res.string.insights_finished)
                },
                if (seen.atMs > 0) dayText(seen.atMs) else null,
                if (seen.watchedMs > 0) durationText(seen.watchedMs) else null,
                if (seen.times > 1) stringResource(Res.string.insights_times, seen.times) else null,
            )
            Note(parts.joinToString(" · "))
        }
        if (seen?.finished == true) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

/** History: newest first, by day. */
internal fun LazyListScope.historyDays(
    days: List<Pair<Long, List<WatchPlay>>>,
    titles: Map<String, HistoryTitle>,
    onOpen: (String) -> Unit,
    onRemove: (WatchPlay) -> Unit,
) {
    days.forEach { (day, plays) ->
        item(key = "day:$day") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CardTitle(epochDayText(day)) }
                Note(durationText(plays.sumOf { it.watchedMs }))
            }
        }
        items(plays, key = { "play:${it.startedAtMs}:${it.videoId}" }) { play ->
            PlayRow(play, name = titles[play.title]?.name.orEmpty(), showDay = false, onClick = { onOpen(play.title) }, onRemove = { onRemove(play) })
        }
    }
}

@Composable
private fun PlayRow(play: WatchPlay, name: String?, showDay: Boolean, onClick: (() -> Unit)?, onRemove: () -> Unit) {
    val episode = listOfNotNull(localizedSeasonEpisodeCode(play.season, play.episode), play.episodeTitle).joinToString(" · ")
    val time = formatLocalTime(play.startedAtMs) + " – " + formatLocalTime(play.endedAtMs)
    val whenText = if (showDay) dayText(play.startedAtMs) + ", " + time else time
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val lines = listOfNotNull(name, episode).filter { it.isNotBlank() }
            lines.forEachIndexed { i, line ->
                Text(
                    line,
                    style = if (i == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Note(whenText)
            Note(
                listOfNotNull(
                    if (play.finished) stringResource(Res.string.insights_finished) else stringResource(Res.string.insights_stopped_at, (play.fraction * 100).toInt()),
                    if (play.watchedMs > 0) durationText(play.watchedMs) else null,
                    play.source,
                ).joinToString(" · "),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Delete, stringResource(Res.string.insights_remove_title), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
