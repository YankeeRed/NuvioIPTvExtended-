package com.nuvio.app.features.home.ticket

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedShortMonthName
import com.nuvio.app.core.ui.DuplicateSafeLazyEntry
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioHorizontalScrollBleed
import com.nuvio.app.core.ui.nuvioPlatformExtraTopPadding
import com.nuvio.app.features.curio.CurioHomeRow
import com.nuvio.app.features.curio.CurioType
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeHeroMetaLoadEffect
import com.nuvio.app.features.home.HomeUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeEmptyStateCard
import com.nuvio.app.features.home.components.HomeSkeletonRow
import com.nuvio.app.features.home.components.HomeUpcomingEpisode
import com.nuvio.app.features.home.components.homeSectionHorizontalPaddingForWidth
import com.nuvio.app.features.home.rememberHomeHeroState
import com.nuvio.app.features.home.sagas.HomeSagasRow
import com.nuvio.app.features.library.LocalLibraryMembershipLookup
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.home.HomeLiveRow
import com.nuvio.app.features.livetv.home.HomeLiveRowSection
import com.nuvio.app.features.livetv.home.HomeLiveRows
import com.nuvio.app.features.livetv.ui.MediaPages
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.EpisodesLeftRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.ticket_empty_live
import nuvio.composeapp.generated.resources.ticket_empty_page
import nuvio.composeapp.generated.resources.ticket_empty_title
import org.jetbrains.compose.resources.stringResource

/** What you are watching and what comes next, for the page Home is on. */
internal class HomeWatching(
    val continuing: List<ContinueWatchingItem>,
    val upcoming: List<ContinueWatchingItem>,
    val episodes: List<HomeUpcomingEpisode>,
    /** When each show was last on, by its id. */
    val times: Map<String, Long> = emptyMap(),
    /** Podcasts that go on after the shows. */
    val podcasts: List<ContinueMedia> = emptyList(),
) {
    fun with(podcasts: List<ContinueMedia>) = if (podcasts.isEmpty()) this else HomeWatching(continuing, upcoming, episodes, times, podcasts)

    fun on(page: HomePage, sorter: HomeSorter): HomeWatching = when (page) {
        HomePage.All -> HomeWatching(latestOfEachKind(continuing, times, sorter), upcoming, episodes, times)
        HomePage.Live -> HomeWatching(emptyList(), emptyList(), emptyList())
        else -> HomeWatching(
            continuing.filter { sorter.fits(page, it.parentMetaType, it.parentMetaId) },
            upcoming.filter { sorter.fits(page, it.parentMetaType, it.parentMetaId) },
            episodes.filter { sorter.fits(page, it.contentType, it.contentId) },
            times,
        )
    }

    val isEmpty: Boolean get() = continuing.isEmpty() && podcasts.isEmpty() && upcoming.isEmpty() && episodes.isEmpty()
}

private const val LATEST_OF_EACH = 2

/**
 * What goes on under All: the last two movies, two shows and two anime that were on, the latest first. The pages of their
 * own have the rest. Without a time, such as an episode that is only announced, a title comes after those that have one.
 */
internal fun latestOfEachKind(items: List<ContinueWatchingItem>, times: Map<String, Long>, sorter: HomeSorter): List<ContinueWatchingItem> {
    val taken = HashMap<HomePage, Int>()
    return items.sortedByDescending { times[it.parentMetaId] ?: Long.MIN_VALUE }.filter { item ->
        val kind = sorter.pageOf(item.parentMetaType, item.parentMetaId) ?: if (item.seasonNumber != null) HomePage.Series else HomePage.Movies
        val before = taken[kind] ?: 0
        taken[kind] = before + 1
        before < LATEST_OF_EACH
    }
}

/** Home in the ticket look: the same rows in the same order as without it, on five pages in the colors of the featured title. */
@Composable
internal fun HomeTicketContent(
    ui: HomeUiState,
    rows: List<DuplicateSafeLazyEntry<HomeCatalogSettingsItem>>,
    watching: HomeWatching,
    curioRows: List<CurioHomeRow>,
    emptyLiveRowIds: Set<String>,
    listState: LazyListState,
    rowStates: List<LazyListState>,
    heroEnabled: Boolean,
    loadingHero: Boolean,
    loading: Boolean,
    showSagas: Boolean,
    showVideos: Boolean,
    /** Says why there is nothing at all, when that is so. */
    problem: (@Composable () -> Unit)?,
    onOpen: (MetaPreview) -> Unit,
    onPlay: (MetaPreview) -> Unit,
    onToggleList: ((MetaPreview) -> Unit)?,
    onSagaClick: (String) -> Unit,
    watchingRows: LazyListScope.(HomeWatching, Dp) -> Unit,
    catalogRow: @Composable (HomeCatalogSection, numbered: Boolean, Dp) -> Unit,
    curioRow: @Composable (CurioHomeRow, Dp) -> Unit,
    /** Null when there is no such collection. */
    collectionRow: (key: String) -> (@Composable (Dp) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val live = LiveTvPreferences.settings.collectAsStateWithLifecycle().value
    val liveOn = live.showInSidebar
    val podcasts = MediaPages.unfinished?.invoke().orEmpty().filter { it.podcast }.take(LATEST_OF_EACH)
    val page = HomePage.current.takeIf { it != HomePage.Live || liveOn } ?: HomePage.All
    val learned by AnimeTitles.ids.collectAsStateWithLifecycle()
    val sorter = remember(ui.sections, learned) { HomeSorter(animeIds(ui.sections, learned)) }
    val shown = remember(page, ui.sections, sorter) { sectionsFor(page, ui.sections, sorter) }
    val mine = remember(page, watching, sorter, podcasts) { watching.on(page, sorter).let { if (page == HomePage.All) it.with(podcasts) else it } }
    val featured = remember(page, ui.heroItems, shown, rows, sorter, heroEnabled) {
        if (!heroEnabled) emptyList() else featuredFor(page, ui.heroItems, rows.mapNotNull { shown[it.value.key] }, sorter)
    }
    if (featured.isNotEmpty()) HomeHeroMetaLoadEffect(featured)
    val numbered = remember(rows, shown) { numberedRow(rows.map { it.value }, shown) }
    val chosenLive by HomeLiveRows.shownRows.collectAsStateWithLifecycle()
    val pageLive by HomeLiveRows.pageRows.collectAsStateWithLifecycle()
    val curio = remember(page, curioRows, sorter) {
        curioRows.mapNotNull { row ->
            when {
                page == HomePage.All -> row
                page == HomePage.Live -> null
                row.type == CurioType.Anime -> row.takeIf { page == HomePage.Anime }
                else -> row.copy(picks = row.picks.filter { sorter.pageOf(it.metaType, it.metaId) == page }).takeIf { it.picks.isNotEmpty() }
            }
        }
    }
    LaunchedEffect(page, chosenLive, liveOn, rows) { if (page == HomePage.Live) HomeLiveRows.openLivePage(rows.mapTo(HashSet()) { it.value.key }) }
    // Shows nobody knows to be anime yet: their details say so.
    LaunchedEffect(watching, sorter) {
        delay(3_000)
        (watching.continuing.map { it.parentMetaType to it.parentMetaId } + watching.episodes.map { it.contentType to it.contentId })
            .distinct().filter { (type, id) -> sorter.pageOf(type, id) == HomePage.Series }
            .forEach { (type, id) -> EpisodesLeftRepository.request(type, id) }
    }

    var front by remember(page) { mutableStateOf<MetaPreview?>(null) }
    val wanted = when {
        page == HomePage.Live -> TicketPalette.Live
        featured.isEmpty() -> TicketPalette.Amber
        // Unknown while the picture is loading: the last colors stay until then.
        else -> HomeTicketColors.of((front ?: featured.first()).ticketPicture)
    }
    LaunchedEffect(wanted) { if (wanted != null) HomeTicketColors.palette = wanted }
    val background by animateColorAsState(HomeTicketColors.palette.background, tween(600), label = "HomeTicketBackground")
    val scope = rememberCoroutineScope()

    TicketThemed(HomeTicketColors.palette) {
        BoxWithConstraints(modifier.fillMaxSize().drawBehind { drawRect(background) }) {
            val padding = homeSectionHorizontalPaddingForWidth(maxWidth.value)
            val pictureHeight = ticketPictureHeight(maxHeight)
            val width = maxWidth
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + nuvioPlatformExtraTopPadding
            NuvioScreen(
                modifier = Modifier.fillMaxSize(),
                horizontalPadding = 0.dp,
                topPadding = top + PageBarHeight + 6.dp,
                listState = listState,
                background = Color.Transparent,
            ) {
                if (page == HomePage.Live) {
                    livePage(chosenLive.filter { liveRowFits(page, it) }, pageLive, emptyLiveRowIds, rows, padding, pictureHeight, heroEnabled, shown, catalogRow)
                    return@NuvioScreen
                }
                if (featured.isNotEmpty()) {
                    // Another page has other tickets, so it starts with its own first one.
                    item(key = "ticket_hero_${page.name}", contentType = "ticket_hero") {
                        val heroes = rememberHomeHeroState(featured)
                        val library = LocalLibraryMembershipLookup.current
                        TicketHero(
                            items = heroes.items.map { if (heroes.showImdbRating) it else it.copy(imdbRating = null) },
                            screenWidth = width, pictureHeight = pictureHeight,
                            inList = { library.contains(it.id, it.type) },
                            onShown = { front = it }, onOpen = onOpen, onPlay = onPlay, onToggleList = onToggleList,
                            modifier = Modifier.nuvioHorizontalScrollBleed(LocalVerticalBarPadding.current).padding(bottom = 14.dp),
                        )
                    }
                } else if (heroEnabled && loadingHero) {
                    item(key = "ticket_hero_place", contentType = "ticket_hero") { TicketHeroPlace(width, pictureHeight) }
                }
                watchingRows(mine, padding)
                if (page == HomePage.All && showVideos && !live.mediaInContinue) MediaPages.continueVideos?.let { content ->
                    item(key = "home_nutube_progress", contentType = "nutube") { content() }
                }
                if (loading) {
                    items(3, key = { "home_skeleton_$it" }, contentType = { "skeleton" }) { HomeSkeletonRow(horizontalPadding = padding) }
                    return@NuvioScreen
                }
                if (problem != null) {
                    item(key = "home_empty", contentType = "empty") { problem() }
                    return@NuvioScreen
                }
                if (showSagas) item(key = "home_sagas_${page.name}", contentType = "sagas") {
                    HomeSagasRow(sectionPadding = padding, modifier = Modifier.padding(bottom = RowGap), onOpen = onSagaClick, page = page)
                }
                curio.forEach { row -> item(key = "home_curio_${row.key}", contentType = "curio") { curioRow(row, padding) } }
                var any = false
                rows.forEach { keyed ->
                    val entry = keyed.value
                    when {
                        entry.isLiveRow -> {
                            val row = chosenLive.firstOrNull { it.key == entry.key }
                            if (row != null && row.id !in emptyLiveRowIds && liveRowFits(page, row)) {
                                any = true
                                item(key = keyed.lazyKey, contentType = "live_row") { HomeLiveRowSection(entry.key, padding, Modifier.padding(bottom = RowGap)) }
                            }
                        }
                        entry.isCollection -> if (page == HomePage.All) collectionRow(entry.key)?.let { row ->
                            any = true
                            item(key = keyed.lazyKey, contentType = "collection") { row(padding) }
                        }
                        else -> shown[entry.key]?.let { section ->
                            any = true
                            item(key = keyed.lazyKey, contentType = "catalog") { catalogRow(section, entry.key == numbered, padding) }
                        }
                    }
                }
                if (!any && page != HomePage.All && mine.isEmpty && curio.isEmpty()) item(key = "ticket_empty", contentType = "empty") {
                    HomeEmptyStateCard(
                        title = stringResource(Res.string.ticket_empty_title), message = stringResource(Res.string.ticket_empty_page),
                        modifier = Modifier.padding(horizontal = TicketMargin),
                    )
                }
            }
            val scrolled by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 } }
            HomePageBar(
                pages = if (liveOn) HomePage.entries else HomePage.entries - HomePage.Live,
                picked = page, scrolled = scrolled, background = { background }, topPadding = top, showDate = maxWidth >= 380.dp,
                onPick = { next ->
                    HomePage.current = next
                    scope.launch { listState.scrollToItem(0) }
                    rowStates.forEach { row -> scope.launch { row.scrollToItem(0) } }
                },
            )
        }
    }
}

private val RowGap = 14.dp

private fun LazyListScope.livePage(
    chosen: List<HomeLiveRow>,
    added: List<HomeLiveRow>,
    empty: Set<String>,
    order: List<DuplicateSafeLazyEntry<HomeCatalogSettingsItem>>,
    padding: Dp,
    pictureHeight: Dp,
    heroEnabled: Boolean,
    /** Rows of add-ons with channels and games, by their key. */
    catalogs: Map<String, HomeCatalogSection>,
    catalogRow: @Composable (HomeCatalogSection, numbered: Boolean, Dp) -> Unit,
) {
    val places = order.withIndex().associate { (place, item) -> item.value.key to place }
    // The rows on the user's Home keep their order.
    val own = chosen.filter { it.key in places }.sortedBy { places[it.key] }
    val (games, others) = added.partition { it.kind == HomeLiveRow.KIND_SPORTS }
    val all = (games + own + others).filter { it.id !in empty }
    if (heroEnabled) item(key = "ticket_live_hero", contentType = "live_hero") {
        rememberLivePick()?.let { pick -> LiveHero(pick, pictureHeight, Modifier.padding(start = TicketMargin, end = TicketMargin, bottom = 14.dp)) }
    }
    all.forEach { row ->
        item(key = "ticket_live_${row.id}", contentType = "live_row") { HomeLiveRowSection(row.key, padding, Modifier.padding(bottom = RowGap)) }
    }
    val fromAddons = order.mapNotNull { entry -> catalogs[entry.value.key]?.let { entry.lazyKey to it } }
    fromAddons.forEach { (key, section) -> item(key = key, contentType = "catalog") { catalogRow(section, false, padding) } }
    if (all.isEmpty() && fromAddons.isEmpty()) item(key = "ticket_empty", contentType = "empty") {
        HomeEmptyStateCard(
            title = stringResource(Res.string.ticket_empty_title), message = stringResource(Res.string.ticket_empty_live),
            modifier = Modifier.padding(horizontal = TicketMargin),
        )
    }
}

internal val PageBarHeight = 50.dp

/** The switch at the top of Home. Stays there while Home scrolls under it. */
@Composable
internal fun HomePageBar(
    pages: List<HomePage>,
    picked: HomePage,
    scrolled: Boolean,
    background: () -> Color,
    topPadding: Dp,
    showDate: Boolean,
    onPick: (HomePage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier.fillMaxWidth().drawBehind { drawRect(background()) }.pointerInput(Unit) {}.padding(top = topPadding)) {
        Row(
            Modifier.fillMaxWidth().height(PageBarHeight).padding(LocalVerticalBarPadding.current).padding(start = 6.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlantedTabs(pages, picked, onPick, Modifier.weight(1f)) { stringResource(it.label) }
            if (showDate) {
                val (month, day) = remember { CurrentDateProvider.todayIsoDate().split('-').drop(1).mapNotNull { it.toIntOrNull() }.let { it.getOrElse(0) { 1 } to it.getOrElse(1) { 1 } } }
                TicketTitle("${localizedShortMonthName(month).uppercase()} $day", 21.sp, Modifier.padding(start = 10.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).then(if (scrolled) Modifier.background(colors.accent) else Modifier))
    }
}
