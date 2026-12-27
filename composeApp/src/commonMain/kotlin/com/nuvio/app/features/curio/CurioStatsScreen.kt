package com.nuvio.app.features.curio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.curio.engine.CurioDiceFilter
import com.nuvio.app.features.curio.engine.CurioHealth
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRatedTitle
import com.nuvio.app.features.curio.engine.CurioTasteSummary
import com.nuvio.app.features.insights.ANIME_GENRE
import com.nuvio.app.features.insights.GenreColors
import com.nuvio.app.features.insights.HistoryTitle
import com.nuvio.app.features.insights.TitleFactsRepository
import com.nuvio.app.features.insights.WatchHistory
import com.nuvio.app.features.insights.WatchHistoryRepository
import com.nuvio.app.features.insights.WatchedTitle
import com.nuvio.app.features.insights.historyTotals
import com.nuvio.app.features.insights.localEpochDay
import com.nuvio.app.features.insights.watchedTitles
import com.nuvio.app.features.watched.WatchedRepository
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One name for each of [CurioLevels.rankStarts]. */
internal val CurioRankNames: List<StringResource> = listOf(
    Res.string.curio_rank_1, Res.string.curio_rank_2, Res.string.curio_rank_3, Res.string.curio_rank_4, Res.string.curio_rank_5,
    Res.string.curio_rank_6, Res.string.curio_rank_7, Res.string.curio_rank_8, Res.string.curio_rank_9,
)

private val CurioTrait.label: StringResource
    get() = when (this) {
        CurioTrait.FilmFan -> Res.string.curio_trait_films
        CurioTrait.SeriesFan -> Res.string.curio_trait_series
        CurioTrait.AnimeFan -> Res.string.curio_trait_anime
        CurioTrait.Binger -> Res.string.curio_trait_binger
        CurioTrait.AllRounder -> Res.string.curio_trait_all
        CurioTrait.Streak -> Res.string.curio_trait_streak
        CurioTrait.Critic -> Res.string.curio_trait_critic
    }

private val CurioSpan.label: StringResource
    get() = when (this) {
        CurioSpan.Week -> Res.string.curio_span_week
        CurioSpan.Month -> Res.string.curio_span_month
        CurioSpan.All -> Res.string.curio_span_all
    }

/** Level, watch time and taste of the active profile. It counts what Insights counts. */
@Composable
internal fun CurioStatsScreen(onBack: () -> Unit, onOpenTitle: (HistoryTitle) -> Unit, onDice: () -> Unit) {
    val (profileId, state) = rememberCurioState()
    val watched by remember { WatchedRepository.ensureLoaded(); WatchedRepository.uiState }.collectAsStateWithLifecycle()
    val facts by TitleFactsRepository.facts.collectAsStateWithLifecycle()
    LaunchedEffect(profileId) { WatchHistoryRepository.open(profileId) }
    val histories by WatchHistoryRepository.histories.collectAsStateWithLifecycle()
    val history = histories[profileId] ?: remember { WatchHistory() }
    val saved by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val taste by CurioPicksStore.taste.collectAsStateWithLifecycle(initialValue = null)
    val health by CurioPicksStore.health.collectAsStateWithLifecycle(initialValue = null)

    var spanName by rememberSaveable { mutableStateOf(CurioSpan.All.name) }
    val span = CurioSpan.valueOf(spanName)
    val now = remember(history) { EpisodeReleaseDatePlatform.nowEpochMs() }
    val all = remember(watched.items, history, facts) { curioStatsOfAll(watched.items, history.plays, history.titles, facts) }
    val shown = remember(all, span) { span.days?.let { curioStatsOfLast(it, history.plays, history.titles, facts, now, ::localEpochDay) } ?: all }
    val ratings = state.loved.size + state.liked.size + state.dismissed.size
    val traits = remember(all, ratings) {
        curioTraits(all, history.plays, historyTotals(history.plays, now, ::localEpochDay).longestStreak, ratings, ::localEpochDay)
    }

    val toLookUp = remember(watched.items, history) {
        (watchedTitles(watched.items) + history.titles.values.map { WatchedTitle(it.id, it.type, 0) }).distinctBy { it.key }
    }
    var done by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(toLookUp) {
        loading = true
        TitleFactsRepository.load(toLookUp) { done = it }
        loading = false
    }
    val diceGenres = remember(saved, profileId) { if (saved?.profileId == profileId) CurioPicksStore.diceGenres() else emptyList() }

    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = stringResource(Res.string.curio_stats_title), onBack = onBack) }
        if (loading && toLookUp.isNotEmpty()) item(key = "loading") { Note(stringResource(Res.string.insights_loading, done, toLookUp.size)) }
        item(key = "level") { LevelCard(CurioLevels.points(all), traits) }
        item(key = "spans") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CurioSpan.entries.forEach { Chip(stringResource(it.label), selected = it == span, onClick = { spanName = it.name }) }
            }
        }
        curioStatCards(
            stats = shown,
            wholeTime = span == CurioSpan.All,
            diceFor = { genre -> diceFilterFor(genre, diceGenres) },
            onOpenTitle = onOpenTitle,
            onDice = { filter ->
                rollsOf(profileId).startWith(filter)
                onDice()
            },
        )
        item(key = "ratings") {
            RatingsCard(
                listOf(
                    RatedList(Res.string.curio_love, Icons.Default.Favorite, state.loved),
                    RatedList(Res.string.curio_like, Icons.Default.ThumbUp, state.liked),
                    RatedList(Res.string.curio_not_for_me, Icons.Default.Block, state.dismissed),
                ),
            )
        }
        taste?.let { summary -> item(key = "taste") { LearnedCard(summary, health) } }
    }
}

/** The part that follows the chosen time. */
internal fun LazyListScope.curioStatCards(
    stats: CurioStats,
    wholeTime: Boolean,
    diceFor: (String) -> CurioDiceFilter?,
    onOpenTitle: (HistoryTitle) -> Unit,
    onDice: (CurioDiceFilter) -> Unit,
) {
    if (stats.isEmpty) {
        item(key = "empty") { NuvioSurfaceCard { Note(stringResource(if (wholeTime) Res.string.insights_empty else Res.string.curio_stats_empty)) } }
        return
    }
    item(key = "time") { TimeCard(stats, wholeTime) }
    if (stats.genres.isNotEmpty()) item(key = "genres") { GenresCard(stats, diceFor, onOpenTitle, onDice) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LevelCard(points: Long, traits: List<CurioTrait>) {
    val level = CurioLevels.levelOf(points)
    val rank = CurioLevels.rankOf(level)
    val color = MaterialTheme.colorScheme.primary
    var open by rememberSaveable { mutableStateOf(false) }
    NuvioSurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(contentAlignment = Alignment.Center) {
                val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                Canvas(Modifier.size(92.dp)) {
                    val width = 9.dp.toPx()
                    val topLeft = Offset(width / 2, width / 2)
                    val area = Size(size.width - width, size.height - width)
                    drawArc(track, 135f, 270f, false, topLeft, area, style = Stroke(width, cap = StrokeCap.Round))
                    drawArc(color, 135f, 270f * CurioLevels.progress(points).coerceAtLeast(0.01f), false, topLeft, area, style = Stroke(width, cap = StrokeCap.Round))
                }
                Text(level.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(CurioRankNames[rank]), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Note(stringResource(Res.string.curio_level_next, (CurioLevels.pointsFor(level + 1) - points).toInt(), level + 1))
            }
        }
        if (traits.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                traits.forEach { Pill(stringResource(it.label), color) }
            }
        }
        OpenRow(stringResource(Res.string.curio_ranks), open) { open = !open }
        if (open) {
            CurioLevels.rankStarts.forEachIndexed { index, start ->
                val reached = index <= rank
                val ink = if (reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (reached) Icons.Default.Check else Icons.Default.Lock, contentDescription = null, tint = if (reached) color else ink, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(CurioRankNames[index]), color = ink, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (index == rank) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f),
                    )
                    Text(stringResource(Res.string.curio_level, start), color = ink, style = MaterialTheme.typography.bodySmall)
                }
            }
            Note(stringResource(Res.string.curio_level_how), Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun OpenRow(text: String, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun timeText(minutes: Long): String {
    val hours = minutes / 60
    return if (hours >= 24) stringResource(Res.string.insights_days, (hours / 24).toInt(), (hours % 24).toInt())
    else stringResource(Res.string.insights_hours, hours.toInt(), (minutes % 60).toInt())
}

@Composable
private fun TimeCard(stats: CurioStats, wholeTime: Boolean) {
    val films = GenreColors[1]
    val series = GenreColors[0]
    NuvioSurfaceCard {
        Text(stringResource(Res.string.insights_watch_time), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(timeText(stats.minutes), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (stats.minutes > 0) SplitBar(listOf(stats.filmShare to films, 1f - stats.filmShare to series), Modifier.padding(vertical = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Half(stringResource(Res.string.curio_type_movies), stringResource(Res.string.curio_stats_films, stats.films), timeText(stats.filmMinutes), films, Modifier.weight(1f))
            Half(stringResource(Res.string.curio_type_series), stringResource(Res.string.curio_stats_episodes, stats.episodes), timeText(stats.showMinutes), series, Modifier.weight(1f))
        }
        Note(stringResource(if (wholeTime) Res.string.insights_watch_time_desc else Res.string.curio_stats_timed), Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Half(title: String, count: String, time: String, color: Color, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(top = 5.dp).size(10.dp).background(color, CircleShape))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GenresCard(stats: CurioStats, diceFor: (String) -> CurioDiceFilter?, onOpenTitle: (HistoryTitle) -> Unit, onDice: (CurioDiceFilter) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val others = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    NuvioSurfaceCard {
        Text(stringResource(Res.string.curio_stats_genres), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Note(stringResource(Res.string.curio_stats_genres_sub))
        SplitBar(
            stats.genres.mapIndexed { index, genre -> genre.percent.toFloat() to GenreColors[index] } + (stats.othersPercent.toFloat() to others),
            Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        stats.genres.forEachIndexed { index, genre ->
            GenreRow(if (genre.name == ANIME_GENRE) stringResource(Res.string.insights_anime) else genre.name, genre.percent, GenreColors[index], open == genre.name) {
                open = genre.name.takeIf { open != it }
            }
            if (open == genre.name) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genre.titles, key = { it.key }) { title -> TitlePoster(title.name, title.poster) { onOpenTitle(title) } }
                }
                val filter = diceFor(genre.name)
                if (filter != null) OutlinedButton(onClick = { onDice(filter) }, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(Res.string.curio_stats_roll)) }
            }
        }
        if (stats.othersPercent > 0) GenreRow(stringResource(Res.string.insights_others), stats.othersPercent, others, null) {}
    }
}

/** [open] is null for a row with nothing behind it. */
@Composable
private fun GenreRow(name: String, percent: Int, color: Color, open: Boolean?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = open != null, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(Res.string.insights_percent, percent), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.size(20.dp)) {
            if (open != null) Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A small poster, or the name when there is none. */
@Composable
private fun TitlePoster(name: String, poster: String?, onClick: (() -> Unit)?) {
    Box(
        Modifier.width(78.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = onClick != null) { onClick?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp),
        )
        if (poster != null) AsyncImage(poster, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

internal class RatedList(val label: StringResource, val icon: ImageVector, val keys: List<String>)

@Composable
internal fun RatingsCard(lists: List<RatedList>) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    NuvioSurfaceCard {
        Text(stringResource(Res.string.curio_settings_rated), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lists.forEachIndexed { index, list ->
                ColorTile(
                    label = list.keys.size.toString(), detail = stringResource(list.label), icon = list.icon, color = MaterialTheme.colorScheme.primary,
                    selected = open == index, enabled = list.keys.isNotEmpty(), onClick = { open = index.takeIf { open != it } }, modifier = Modifier.weight(1f),
                )
            }
        }
        val list = open?.let(lists::getOrNull) ?: return@NuvioSurfaceCard
        val titles: List<CurioRatedTitle> = remember(list.keys) { CurioPicksStore.ratedTitles(list.keys.asReversed().take(30)) }
        if (titles.isEmpty()) Note(stringResource(Res.string.curio_stats_no_covers), Modifier.padding(top = 10.dp))
        LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(titles, key = { it.key }) { TitlePoster(it.name, it.poster, onClick = null) }
        }
    }
}

/** What Curio learned, so its picks are no mystery. */
@Composable
internal fun LearnedCard(taste: CurioTasteSummary, health: CurioHealth?) {
    var open by rememberSaveable { mutableStateOf(false) }
    NuvioSurfaceCard {
        Text(stringResource(Res.string.curio_taste), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        taste.lately?.let { Note(it) }
        if (taste.people.isNotEmpty()) {
            LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(taste.people.take(12)) { (name, photo) ->
                    Column(Modifier.width(68.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                            Text(name.take(1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (photo != null) AsyncImage(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        OpenRow(stringResource(Res.string.curio_taste_more), open) { open = !open }
        if (!open) return@NuvioSurfaceCard
        listOf(
            Res.string.curio_taste_genres to taste.genres,
            Res.string.curio_taste_decades to taste.decades,
            Res.string.curio_taste_languages to taste.languages,
        ).filter { it.second.isNotEmpty() }.forEach { (heading, bars) ->
            Text(stringResource(heading), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
            val most = bars.maxOf { it.share }.coerceAtLeast(0.01f)
            bars.take(5).forEach { bar ->
                Text(bar.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                Meter(bar.share / most, MaterialTheme.colorScheme.primary)
            }
        }
        if (health != null && health.shown > 0) {
            Text(stringResource(Res.string.curio_health), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
            Note(stringResource(Res.string.curio_health_line, health.shown, health.opened, health.played, health.finished))
        }
    }
}
