package com.nuvio.app.features.insights

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.calendar.CalendarRepository
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import nuvio.composeapp.generated.resources.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ThumbUp
import com.nuvio.app.core.time.isoDateFromEpochDay
import com.nuvio.app.features.watchstats.watchStatsLocalDay
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.CurioLevels
import com.nuvio.app.features.curio.CurioSpan
import com.nuvio.app.features.curio.GenresCard
import com.nuvio.app.features.curio.LearnedCard
import com.nuvio.app.features.curio.LevelCard
import com.nuvio.app.features.curio.RatedList
import com.nuvio.app.features.curio.RatingsCard
import com.nuvio.app.features.curio.curioStatsOfAll
import com.nuvio.app.features.curio.curioStatsOfLast
import com.nuvio.app.features.curio.curioTraits
import com.nuvio.app.features.curio.diceFilterFor
import com.nuvio.app.features.curio.label
import com.nuvio.app.features.curio.rememberCurioState
import com.nuvio.app.features.curio.rollsOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Told apart by every kind of colour vision in this order; the biggest genre takes the first. */
internal val GenreColors = listOf(
    Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05),
    Color(0xFFE24D8B), Color(0xFF0AAC23), Color(0xFF9887EF),
)

private const val TAB_TASTE = 1
private const val TAB_TITLES = 2
private const val TAB_HISTORY = 3
private const val TOP_TITLES = 5

/** Everything about what the active profile watched, on one page: level, time, taste, every title and the history. */
@Composable
internal fun InsightsScreen(onBack: () -> Unit, onAddPastWatches: () -> Unit, onOpenTitle: (HistoryTitle) -> Unit, onDice: () -> Unit) {
    val watched by remember { WatchedRepository.ensureLoaded(); WatchedRepository.uiState }.collectAsStateWithLifecycle()
    val progress by remember { WatchProgressRepository.ensureLoaded(); WatchProgressRepository.uiState }.collectAsStateWithLifecycle()
    val library by remember { LibraryRepository.ensureLoaded(); LibraryRepository.uiState }.collectAsStateWithLifecycle()
    val calendar by remember { CalendarRepository.ensureSourcesLoaded(); CalendarRepository.uiState }.collectAsStateWithLifecycle()
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val facts by TitleFactsRepository.facts.collectAsStateWithLifecycle()

    val profileId = profiles.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    LaunchedEffect(profileId) { WatchHistoryRepository.open(profileId) }
    val histories by WatchHistoryRepository.histories.collectAsStateWithLifecycle()
    val history = histories[profileId] ?: remember { WatchHistory() }

    val titles = remember(watched.items) { watchedTitles(watched.items) }
    val now = remember(history) { EpisodeReleaseDatePlatform.nowEpochMs() }
    val totals = remember(history) { historyTotals(history.plays, now, ::localEpochDay) }
    val everything = remember(history, watched.items, progress.entries, facts) {
        titleHistories(history.titles, history.plays, watched.items, progress.entries, facts, now)
    }
    // Shows only begun aren't in the watched list, but their episodes are counted too.
    val toLookUp = remember(titles, history.titles, progress.entries) {
        (titles + everything.map { WatchedTitle(it.title.id, it.title.type, 0) }).distinctBy { it.key }
    }
    val (_, curio) = rememberCurioState()
    val picks by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val taste by CurioPicksStore.taste.collectAsStateWithLifecycle(initialValue = null)
    val health by CurioPicksStore.health.collectAsStateWithLifecycle(initialValue = null)
    val diceGenres = remember(picks, profileId) { if (picks?.profileId == profileId) CurioPicksStore.diceGenres() else emptyList() }
    var spanName by rememberSaveable { mutableStateOf(CurioSpan.Week.name) }
    val days = CurioSpan.valueOf(spanName).days
    val ever = remember(watched.items, history, facts) { curioStatsOfAll(watched.items, history.plays, history.titles, facts) }
    val timed = remember(history, days) {
        spanStats(history.plays, days, now, ::localEpochDay, hourOf = { ms -> ((ms - watchStatsLocalDay(ms).startMs) / 3_600_000).toInt().coerceIn(0, 23) }, monthOf = { isoDateFromEpochDay(it).take(7) })
    }
    val spanTaste = remember(ever, days) { days?.let { curioStatsOfLast(it, history.plays, history.titles, facts, now, ::localEpochDay) } ?: ever }
    val top = remember(timed, everything, facts, days) {
        val byKey = everything.associateBy { it.title.key }
        (if (days == null) mostWatchedEver(everything, facts) else timed.top).mapNotNull { (key, ms) -> byKey[key]?.let { it.title to ms } }.take(TOP_TITLES)
    }
    val ratings = curio.loved.size + curio.liked.size + curio.dismissed.size
    val traits = remember(ever, ratings, totals) { curioTraits(ever, history.plays, totals.longestStreak, ratings, ::localEpochDay) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var backingUp by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val watching = remember(progress.entries) { watchingCount(progress.entries) }
    val saved = remember(library) { (library.items + library.sections.flatMap { it.items }).distinctBy { it.id }.size }
    val upcoming = remember(calendar) { calendar.days.filter { it.epochDay >= calendar.today }.flatMap { it.entries }.distinctBy { it.contentId }.size }
    var done by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(toLookUp) {
        loading = true
        TitleFactsRepository.load(toLookUp) { done = it }
        loading = false
    }

    everything.firstOrNull { it.title.key == openKey }?.let { open ->
        TitleHistoryScreen(
            item = open,
            plays = remember(history, openKey) { history.plays.filter { it.title == openKey && it.counts }.asReversed() },
            seasons = facts[open.title.key]?.seasons.orEmpty(),
            onOpenTitle = { onOpenTitle(open.title) },
            onRemovePlay = { WatchHistoryRepository.removePlay(profileId, it) },
            onRemoveTitle = {
                WatchHistoryRepository.removeTitle(profileId, open.title.key)
                openKey = null
            },
            onBack = { openKey = null },
        )
        return
    }
    val dayList = remember(history) { history.plays.filter { it.counts }.asReversed().groupBy { localEpochDay(it.startedAtMs) }.toList() }

    NuvioScreen(modifier = Modifier.fillMaxSize(), listState = listState, titleAddsStatusBar = true) {
        stickyHeader {
            val name = profiles.activeProfile?.name.orEmpty()
            NuvioScreenHeader(
                title = if (name.isBlank()) stringResource(Res.string.insights_title) else stringResource(Res.string.insights_title_for, name),
                onBack = onBack,
            )
        }
        item {
            Chips(listOf(Res.string.insights_tab_overview, Res.string.stats_tab_taste, Res.string.insights_tab_titles, Res.string.insights_tab_history), tab) { tab = it }
        }
        if (tab == TAB_TITLES) {
            item {
                Chips(listOf(Res.string.insights_filter_all, Res.string.insights_watching, Res.string.insights_filter_done, Res.string.insights_filter_shows, Res.string.insights_filter_films), filter) { filter = it }
            }
            val shown = everything.filter {
                when (filter) {
                    1 -> it.status == TitleStatus.WATCHING || it.status == TitleStatus.PAUSED
                    2 -> it.status == TitleStatus.FINISHED || it.status == TitleStatus.UP_TO_DATE
                    3 -> it.title.isShow
                    4 -> !it.title.isShow
                    else -> true
                }
            }
            if (loading && toLookUp.isNotEmpty()) item { Note(stringResource(Res.string.insights_loading, done, toLookUp.size)) }
            if (shown.isEmpty()) item { NuvioSurfaceCard { Note(stringResource(Res.string.insights_titles_empty)) } }
            items(shown, key = { it.title.key }) { TitleHistoryCard(it) { openKey = it.title.key } }
            return@NuvioScreen
        }
        if (tab == TAB_HISTORY) {
            if (dayList.isEmpty()) item { NuvioSurfaceCard { Note(stringResource(Res.string.insights_activity_start)) } }
            historyDays(dayList, history.titles, onOpen = { openKey = it }, onRemove = { WatchHistoryRepository.removePlay(profileId, it) })
            item {
                OutlinedButton(onClick = { backingUp = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.history_backup_title)) }
            }
            if (dayList.isNotEmpty()) item {
                OutlinedButton(onClick = { clearing = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.insights_clear)) }
            }
            return@NuvioScreen
        }
        if (tab == 0) {
            item(key = "level") { LevelCard(CurioLevels.points(ever), traits, remember(everything) { everything.mapNotNull { it.title.poster }.distinct().take(HERO_POSTERS) }) }
            item(key = "counts") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(watching.toString(), stringResource(Res.string.insights_watching), Icons.Rounded.PlayArrow, GenreColors[0], Modifier.weight(1f)) {
                        filter = 1
                        tab = TAB_TITLES
                    }
                    StatTile(saved.toString(), stringResource(Res.string.insights_saved), Icons.Rounded.Bookmark, GenreColors[4], Modifier.weight(1f))
                    StatTile(upcoming.toString(), stringResource(Res.string.insights_upcoming), Icons.Rounded.CalendarMonth, GenreColors[2], Modifier.weight(1f))
                }
            }
        }
        if (loading && done < toLookUp.size) {
            item(key = "loading") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Note(stringResource(Res.string.insights_loading, done, toLookUp.size))
                    LinearProgressIndicator(progress = { done.toFloat() / toLookUp.size }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        item(key = "spans") {
            Chips(CurioSpan.entries.map { it.label }, CurioSpan.entries.indexOfFirst { it.name == spanName }) { spanName = CurioSpan.entries[it].name }
        }
        if (tab == TAB_TASTE) {
            if (spanTaste.genres.isEmpty()) item(key = "empty") { NuvioSurfaceCard { Note(stringResource(if (days == null) Res.string.insights_empty else Res.string.curio_stats_empty)) } }
            else item(key = "genres") {
                GenresCard(spanTaste, diceFor = { diceFilterFor(it, diceGenres) }, onOpenTitle = onOpenTitle) { picked ->
                    rollsOf(profileId).startWith(picked)
                    onDice()
                }
            }
            item(key = "ratings") {
                RatingsCard(
                    listOf(
                        RatedList(Res.string.curio_love, Icons.Rounded.Favorite, curio.loved),
                        RatedList(Res.string.curio_like, Icons.Rounded.ThumbUp, curio.liked),
                        RatedList(Res.string.curio_not_for_me, Icons.Rounded.Block, curio.dismissed),
                    ),
                )
            }
            taste?.let { summary -> item(key = "taste") { LearnedCard(summary, health) } }
            return@NuvioScreen
        }
        when {
            days == null && ever.isEmpty -> item(key = "empty") { NuvioSurfaceCard { Note(stringResource(Res.string.insights_empty)) } }
            totals.sinceMs == null && days != null -> item(key = "empty") { NuvioSurfaceCard { Note(stringResource(Res.string.insights_activity_start)) } }
            else -> {
                item(key = "time") { StatsTimeCard(timed, days, ever.takeIf { days == null }, totals.sinceMs) }
                item(key = "highlights") { StatsHighlights(timed, totals, ever.takeIf { days == null }) }
                item(key = "top") { MostWatchedCard(top, estimated = days == null) { openKey = it } }
                if (timed.hours.any { it > 0 }) item(key = "hours") { HoursCard(timed.hours) }
                val unknown = titles.count { it.key !in facts }
                if (days == null && !loading && unknown > 0) item(key = "unknown") { Note(stringResource(Res.string.insights_unavailable, unknown, titles.size)) }
            }
        }
        item(key = "past") {
            NuvioPrimaryButton(text = stringResource(Res.string.insights_add_past), onClick = onAddPastWatches)
        }
    }
    if (backingUp) HistoryBackupDialog(onDismiss = { backingUp = false })
    NuvioStatusModal(
        title = stringResource(Res.string.insights_clear),
        message = stringResource(Res.string.insights_clear_message),
        isVisible = clearing,
        destructive = true,
        confirmText = stringResource(Res.string.insights_clear),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            clearing = false
            WatchHistoryRepository.forget(profileId)
        },
        onDismiss = { clearing = false },
    )
}

@Composable
private fun Chips(labels: List<StringResource>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label -> Chip(stringResource(label), selected = i == selected, onClick = { onSelect(i) }) }
    }
}

@Composable
internal fun CardTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)

@Composable
internal fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
