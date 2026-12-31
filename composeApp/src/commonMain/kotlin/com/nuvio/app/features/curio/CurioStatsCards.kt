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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.features.curio.engine.CurioDiceFilter
import com.nuvio.app.features.curio.engine.CurioHealth
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRatedTitle
import com.nuvio.app.features.curio.engine.CurioTasteSummary
import com.nuvio.app.features.insights.ANIME_GENRE
import com.nuvio.app.features.insights.GenreColors
import com.nuvio.app.features.insights.GenreRing
import com.nuvio.app.features.insights.HistoryTitle
import com.nuvio.app.features.insights.StatsHero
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

internal val CurioSpan.label: StringResource
    get() = when (this) {
        CurioSpan.Week -> Res.string.curio_span_week
        CurioSpan.Month -> Res.string.curio_span_month
        CurioSpan.All -> Res.string.curio_span_all
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LevelCard(points: Long, traits: List<CurioTrait>, posters: List<String> = emptyList()) {
    val level = CurioLevels.levelOf(points)
    val rank = CurioLevels.rankOf(level)
    val color = GenreColors[0]
    var open by rememberSaveable { mutableStateOf(false) }
    StatsHero(posters) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(contentAlignment = Alignment.Center) {
                val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                Canvas(Modifier.size(92.dp)) {
                    val width = 9.dp.toPx()
                    val topLeft = Offset(width / 2, width / 2)
                    val area = Size(size.width - width, size.height - width)
                    drawArc(track, 135f, 270f, false, topLeft, area, style = Stroke(width, cap = StrokeCap.Round))
                    drawArc(Brush.linearGradient(listOf(GenreColors[4], GenreColors[6], color)), 135f, 270f * CurioLevels.progress(points).coerceAtLeast(0.01f), false, topLeft, area, style = Stroke(width, cap = StrokeCap.Round))
                }
                if (LocalTicketLook.current) TicketTitle(level.toString(), 42.sp, Modifier.padding(top = 4.dp)) else Text(level.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (LocalTicketLook.current) TicketTitle(stringResource(CurioRankNames[rank]), 32.sp, maxLines = 2) else Text(stringResource(CurioRankNames[rank]), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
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
internal fun GenresCard(stats: CurioStats, diceFor: (String) -> CurioDiceFilter?, onOpenTitle: (HistoryTitle) -> Unit, onDice: (CurioDiceFilter) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val others = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    NuvioSurfaceCard {
        CurioHeading(stringResource(Res.string.curio_stats_genres))
        Note(stringResource(Res.string.curio_stats_genres_sub))
        val biggest = stats.genres.firstOrNull() ?: return@NuvioSurfaceCard
        GenreRing(
            stats.genres.mapIndexed { index, genre -> genre.percent to GenreColors[index] } + listOfNotNull((stats.othersPercent to others).takeIf { stats.othersPercent > 0 }),
            if (biggest.name == ANIME_GENRE) stringResource(Res.string.insights_anime) else biggest.name, biggest.percent,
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
        Modifier.width(78.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(if (LocalTicketLook.current) 3.dp else 10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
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
        CurioHeading(stringResource(Res.string.curio_settings_rated))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lists.forEachIndexed { index, list ->
                ColorTile(
                    label = list.keys.size.toString(), detail = stringResource(list.label), icon = list.icon, color = listOf(GenreColors[4], GenreColors[2], GenreColors[1])[index % 3],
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
        CurioHeading(stringResource(Res.string.curio_taste))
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
                Meter(bar.share / most, GenreColors[0])
            }
        }
        if (health != null && health.shown > 0) {
            Text(stringResource(Res.string.curio_health), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
            Note(stringResource(Res.string.curio_health_line, health.shown, health.opened, health.played, health.finished))
        }
    }
}
