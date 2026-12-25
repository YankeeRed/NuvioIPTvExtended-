package com.nuvio.app.features.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.calendar.CalendarRepository
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Told apart by every kind of colour vision in this order; the biggest genre takes the first. */
private val GenreColors = listOf(
    Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05),
    Color(0xFFE24D8B), Color(0xFF0AAC23), Color(0xFF9887EF),
)

/** What the active profile watched: counts, estimated time and favourite genres. */
@Composable
internal fun InsightsScreen(onBack: () -> Unit, onAddPastWatches: () -> Unit) {
    val watched by remember { WatchedRepository.ensureLoaded(); WatchedRepository.uiState }.collectAsStateWithLifecycle()
    val progress by remember { WatchProgressRepository.ensureLoaded(); WatchProgressRepository.uiState }.collectAsStateWithLifecycle()
    val library by remember { LibraryRepository.ensureLoaded(); LibraryRepository.uiState }.collectAsStateWithLifecycle()
    val calendar by remember { CalendarRepository.ensureSourcesLoaded(); CalendarRepository.uiState }.collectAsStateWithLifecycle()
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val facts by TitleFactsRepository.facts.collectAsStateWithLifecycle()

    val titles = remember(watched.items) { watchedTitles(watched.items) }
    val summary = remember(titles, facts) { summarize(titles, facts) }
    val watching = remember(progress.entries) { watchingCount(progress.entries) }
    val saved = remember(library) { (library.items + library.sections.flatMap { it.items }).distinctBy { it.id }.size }
    val upcoming = remember(calendar) { calendar.days.filter { it.epochDay >= calendar.today }.flatMap { it.entries }.distinctBy { it.contentId }.size }
    var done by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(titles) {
        loading = true
        TitleFactsRepository.load(titles) { done = it }
        loading = false
    }

    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true) {
        stickyHeader {
            val name = profiles.activeProfile?.name.orEmpty()
            NuvioScreenHeader(
                title = if (name.isBlank()) stringResource(Res.string.insights_title) else stringResource(Res.string.insights_title_for, name),
                onBack = onBack,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CountCard(watching, stringResource(Res.string.insights_watching), Modifier.weight(1f))
                CountCard(saved, stringResource(Res.string.insights_saved), Modifier.weight(1f))
                CountCard(upcoming, stringResource(Res.string.insights_upcoming), Modifier.weight(1f))
            }
        }
        if (loading && titles.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Note(stringResource(Res.string.insights_loading, done, titles.size))
                    LinearProgressIndicator(progress = { done.toFloat() / titles.size }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (titles.isEmpty()) {
            item { NuvioSurfaceCard { Note(stringResource(Res.string.insights_empty)) } }
        } else {
            item {
                NuvioSurfaceCard {
                    CardTitle(stringResource(Res.string.insights_watch_time))
                    val hours = summary.minutes / 60
                    Text(
                        text = if (hours >= 24) stringResource(Res.string.insights_days, (hours / 24).toInt(), (hours % 24).toInt())
                        else stringResource(Res.string.insights_hours, hours.toInt(), (summary.minutes % 60).toInt()),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Note(stringResource(Res.string.insights_films_episodes, summary.films, summary.episodes))
                    Note(stringResource(Res.string.insights_watch_time_desc))
                    val unknown = titles.count { it.key !in facts }
                    if (!loading && unknown > 0) Note(stringResource(Res.string.insights_unavailable, unknown, titles.size))
                }
            }
            if (summary.genres.isNotEmpty()) item { TasteCard(summary) }
        }
        item {
            NuvioPrimaryButton(text = stringResource(Res.string.insights_add_past), onClick = onAddPastWatches)
        }
    }
}

@Composable
private fun genreLabel(genre: String): String = if (genre == ANIME_GENRE) stringResource(Res.string.insights_anime) else genre

@Composable
private fun TasteCard(summary: InsightsSummary) {
    val others = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val slices = summary.genres.mapIndexed { i, share -> Triple(genreLabel(share.genre), share.percent, GenreColors[i]) } +
        listOfNotNull(Triple(stringResource(Res.string.insights_others), summary.othersPercent, others).takeIf { summary.othersPercent > 0 })
    NuvioSurfaceCard {
        CardTitle(stringResource(Res.string.insights_taste, slices.first().first))
        Note(stringResource(Res.string.insights_taste_desc))
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(180.dp)) {
                val width = 22.dp.toPx()
                // A 2 dp gap between slices, as an angle at the middle of the ring.
                val gap = if (slices.size == 1) 0f else 2.dp.toPx() / ((size.minDimension - width) / 2) * 57.3f
                var start = -90f
                slices.forEach { (_, percent, color) ->
                    val sweep = percent * 3.6f
                    drawArc(
                        color = color,
                        startAngle = start + gap / 2,
                        sweepAngle = (sweep - gap).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = Offset(width / 2, width / 2),
                        size = Size(size.width - width, size.height - width),
                        style = Stroke(width),
                    )
                    start += sweep
                }
            }
            Column(modifier = Modifier.size(width = 120.dp, height = 120.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(Res.string.insights_percent, slices.first().second),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    slices.first().first,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val half = (slices.size + 1) / 2
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            listOf(slices.take(half), slices.drop(half)).forEach { column ->
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    column.forEach { (label, percent, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).background(color, CircleShape))
                            Text(
                                label,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(Res.string.insights_percent, percent),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountCard(count: Int, label: String, modifier: Modifier) {
    NuvioSurfaceCard(modifier = modifier) {
        Text(count.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CardTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
