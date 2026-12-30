package com.nuvio.app.features.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatLocalTime
import com.nuvio.app.core.i18n.localizedShortWeekdayName
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.calendar.rememberDateText
import com.nuvio.app.features.curio.CurioStats
import com.nuvio.app.features.curio.Meter
import com.nuvio.app.features.curio.SplitBar
import com.nuvio.app.features.watchstats.watchStatsLocalDay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

internal val SeriesColor = GenreColors[0]
internal val FilmColor = GenreColors[1]

/** The covers of what was watched last, fading into the card that stands on them. */
@Composable
internal fun StatsHero(posters: List<String>, content: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(surface)) {
        if (posters.isNotEmpty()) {
            Row(Modifier.fillMaxWidth()) {
                posters.forEach { AsyncImage(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).aspectRatio(2f / 3f)) }
                // Fewer covers keep the size of a full row.
                repeat(HERO_POSTERS - posters.size) { Box(Modifier.weight(1f)) }
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to surface.copy(alpha = 0.35f), 0.4f to surface.copy(alpha = 0.94f), 0.55f to surface)))
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = if (posters.isEmpty()) 20.dp else 72.dp)) { content() }
    }
}

internal const val HERO_POSTERS = 5

/** One number with its meaning, in its own colour. */
@Composable
internal fun StatTile(value: String, label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surface)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.06f))))
            .border(1.dp, color.copy(alpha = 0.30f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(bottom = 4.dp).size(22.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** [hours] and days of a long time, or hours and minutes. */
@Composable
private fun longTimeText(ms: Long): String {
    val minutes = ms / 60_000
    val hours = minutes / 60
    return if (hours >= 24) stringResource(Res.string.stats_days_hours, (hours / 24).toInt(), (hours % 24).toInt()) else durationText(ms)
}

/** Watch time, its bars, and how it splits. [ever] is the estimate for everything marked watched; null for a number of days. */
@Composable
internal fun StatsTimeCard(span: SpanStats, days: Int?, ever: CurioStats?, sinceMs: Long?) {
    var picked by remember(span) { mutableStateOf<StatsBar?>(null) }
    val filmMs = ever?.let { it.filmMinutes * 60_000 } ?: span.filmMs
    val showMs = ever?.let { it.showMinutes * 60_000 } ?: span.showMs
    val total = filmMs + showMs
    val ink = MaterialTheme.colorScheme.onSurface
    NuvioSurfaceCard {
        val bar = picked
        Text(
            if (bar == null) stringResource(Res.string.insights_watch_time) else barName(bar, span.monthly),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shown = longTimeText(bar?.ms ?: total)
            Text(if (bar == null && ever != null) "~$shown" else shown, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = ink)
            if (bar == null && span.beforeMs != null && days != null) Change(span.ms - span.beforeMs)
        }
        when {
            bar != null -> Note(stringResource(Res.string.stats_bar_split, durationText(bar.showMs), durationText(bar.filmMs)))
            days != null && span.beforeMs != null -> Note(stringResource(Res.string.stats_before, days, durationText(span.beforeMs)))
            days != null && span.activeDays > 0 -> Note(stringResource(Res.string.stats_average, durationText(span.ms / span.activeDays), span.activeDays))
            ever != null -> Note(stringResource(Res.string.insights_watch_time_desc))
        }
        if (span.bars.any { it.ms > 0 }) TimeBars(span, picked) { picked = it.takeIf { picked != it } }
        if (total > 0) {
            SplitBar(listOf(showMs.toFloat() to SeriesColor, filmMs.toFloat() to FilmColor), Modifier.padding(top = 14.dp, bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Part(stringResource(Res.string.curio_type_series), longTimeText(showMs), stringResource(Res.string.curio_stats_episodes, ever?.episodes ?: span.episodes), SeriesColor, Modifier.weight(1f))
                Part(stringResource(Res.string.curio_type_movies), longTimeText(filmMs), stringResource(Res.string.curio_stats_films, ever?.films ?: span.films), FilmColor, Modifier.weight(1f))
            }
        }
        if (sinceMs != null) Box(Modifier.padding(top = 12.dp)) { Note(stringResource(if (ever == null) Res.string.insights_activity_since else Res.string.stats_bars_since, dayText(sinceMs))) }
    }
}

@Composable
private fun Change(ms: Long) {
    val text = when {
        ms > 0 -> stringResource(Res.string.stats_more, durationText(ms))
        ms < 0 -> stringResource(Res.string.stats_less, durationText(-ms))
        else -> return
    }
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun barName(bar: StatsBar, month: Boolean): String = rememberDateText(bar.day, if (month) "yMMMM" else "EEEEdMMM")

@Composable
private fun shortTime(ms: Long): String {
    val minutes = (ms + 30_000) / 60_000
    return when {
        minutes <= 0 -> ""
        minutes < 60 -> stringResource(Res.string.insights_bar_minutes, minutes.toInt())
        minutes < 600 -> stringResource(Res.string.insights_bar_hours, "${minutes / 60}.${minutes % 60 / 6}")
        else -> stringResource(Res.string.insights_bar_hours, "${minutes / 60}")
    }
}

private val BAR_ROOM = 110.dp

/** Series below, films on top of them. A tap on a bar says what it stands for. */
@Composable
private fun TimeBars(span: SpanStats, picked: StatsBar?, onPick: (StatsBar) -> Unit) {
    val most = span.bars.maxOf { it.ms }.coerceAtLeast(1)
    // Thirty bars leave no room for words of their own.
    val named = span.bars.size <= 12
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(if (named) 6.dp else 2.dp)) {
        span.bars.forEach { bar ->
            val name = barName(bar, span.monthly) + ": " + durationText(bar.ms)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .background(if (bar == picked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable { onPick(bar) }.semantics { contentDescription = name },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.height(BAR_ROOM + 22.dp), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (named) BarText(shortTime(bar.ms), MaterialTheme.colorScheme.onSurface)
                    if (bar.ms <= 0) Box(Modifier.padding(top = 4.dp).fillMaxWidth(BAR_WIDTH).height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    else Column(
                        Modifier.padding(top = 4.dp).fillMaxWidth(BAR_WIDTH).height((BAR_ROOM * (bar.ms.toFloat() / most)).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (bar.filmMs > 0) Box(Modifier.weight(bar.filmMs.toFloat()).fillMaxWidth().background(FilmColor))
                        if (bar.showMs > 0) Box(Modifier.weight(bar.showMs.toFloat()).fillMaxWidth().background(SeriesColor))
                    }
                }
                if (named) Box(Modifier.padding(vertical = 4.dp)) {
                    BarText(
                        if (span.monthly) rememberDateText(bar.day, "MMM") else localizedShortWeekdayName((bar.day + 3).mod(7L).toInt()),
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (!named) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(0, span.bars.size / 2, span.bars.lastIndex).forEach { BarText(rememberDateText(span.bars[it].day, "dMMM"), MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private const val BAR_WIDTH = 0.72f

@Composable
private fun BarText(text: String, color: Color) = Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)

@Composable
private fun Part(title: String, time: String, count: String, color: Color, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).background(color, CircleShape))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Note(count)
        }
    }
}

/** What stands out in the chosen days. */
@Composable
internal fun StatsHighlights(span: SpanStats, totals: HistoryTotals, ever: CurioStats?) {
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        add { StatTile(durationText(totals.todayMs), stringResource(Res.string.watch_stats_today), Icons.Rounded.Today, GenreColors[0], it) }
        add { StatTile(stringResource(Res.string.stats_streak_days, totals.streak), stringResource(Res.string.stats_streak, totals.longestStreak), Icons.Rounded.LocalFireDepartment, GenreColors[1], it) }
        add { StatTile((ever?.episodes ?: span.episodes).toString(), stringResource(Res.string.stats_episodes), Icons.Rounded.CheckCircle, GenreColors[2], it) }
        add { StatTile((ever?.films ?: span.films).toString(), stringResource(Res.string.stats_films), Icons.Rounded.Movie, GenreColors[3], it) }
        if (span.longestSittingMs > 0) add { StatTile(durationText(span.longestSittingMs), stringResource(Res.string.stats_sitting), Icons.Rounded.Timer, GenreColors[4], it) }
        span.bestDay?.let { best ->
            add { StatTile(durationText(best.ms), stringResource(Res.string.stats_best_day, rememberDateText(best.day, "EEEdMMM")), Icons.AutoMirrored.Rounded.TrendingUp, GenreColors[6], it) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { tile -> tile(Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** The titles most time went into. */
@Composable
internal fun MostWatchedCard(top: List<Pair<HistoryTitle, Long>>, estimated: Boolean, onOpen: (String) -> Unit) {
    if (top.isEmpty()) return
    val most = top.maxOf { it.second }
    NuvioSurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = GenreColors[3], modifier = Modifier.size(20.dp))
            CardTitle(stringResource(Res.string.stats_most_watched))
        }
        top.forEachIndexed { index, (title, ms) ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpen(title.key) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text((index + 1).toString(), Modifier.width(18.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                AsyncImage(
                    title.poster, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(44.dp).height(66.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Meter(ms.toFloat() / most, if (title.isShow) SeriesColor else FilmColor)
                    val time = longTimeText(ms)
                    Note(if (estimated) "~$time" else time)
                }
            }
        }
    }
}

/** The hours of the day that get watched away. */
@Composable
internal fun HoursCard(hours: List<Long>) {
    val most = hours.maxOrNull()?.takeIf { it > 0 } ?: return
    val midnight = remember { watchStatsLocalDay(com.nuvio.app.core.time.EpisodeReleaseDatePlatform.nowEpochMs()).startMs }
    fun clock(hour: Int) = formatLocalTime(midnight + hour * 3_600_000L)
    val peak = hours.indexOf(most)
    NuvioSurfaceCard {
        CardTitle(stringResource(Res.string.stats_when))
        Note(stringResource(Res.string.stats_when_most, clock(peak), clock((peak + 1) % 24)))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(72.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            hours.forEachIndexed { hour, ms ->
                val name = clock(hour) + ": " + durationText(ms)
                Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = name }, contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().height(if (ms > 0) (72f * ms / most).coerceAtLeast(4f).dp else 2.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (ms <= 0) MaterialTheme.colorScheme.outlineVariant else GenreColors[6].copy(alpha = if (hour == peak) 1f else 0.55f)),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf(0, 6, 12, 18).forEach { hour -> Box(Modifier.weight(1f)) { BarText(clock(hour), MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
    }
}

/** The genres as a ring around the biggest one. */
@Composable
internal fun GenreRing(slices: List<Pair<Int, Color>>, name: String, percent: Int) {
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(170.dp)) {
            val width = 20.dp.toPx()
            // A 2 dp gap between slices, as an angle at the middle of the ring.
            val gap = if (slices.size == 1) 0f else 2.dp.toPx() / ((size.minDimension - width) / 2) * 57.3f
            var start = -90f
            slices.forEach { (share, color) ->
                val sweep = share * 3.6f
                drawArc(
                    color, start + gap / 2, (sweep - gap).coerceAtLeast(1f), useCenter = false, topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width), style = Stroke(width),
                )
                start += sweep
            }
        }
        Column(Modifier.width(112.dp).heightIn(max = 112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.insights_percent, percent), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
