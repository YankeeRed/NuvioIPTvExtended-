package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioProgressBar
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.features.home.ticket.AnimeTitles
import com.nuvio.app.features.home.ticket.HomePage
import com.nuvio.app.features.home.ticket.HomeSorter
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.watchprogress.EpisodesLeftRepository
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MoreLikeThisSource
import com.nuvio.app.features.details.SimilarTitles
import com.nuvio.app.features.details.components.DetailPosterRailSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.insights.TitleFactsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.releasedMainSeasonEpisodes
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private val Saga.line: Color get() = Color(color)

/** The dark ground a line is drawn on, the same in every theme: its text is always white. */
private val Saga.ground: Brush
    get() = Brush.linearGradient(listOf(lerp(Color(0xFF101319), line, 0.34f), lerp(Color(0xFF101319), line, 0.08f)))

/** Null until what is remembered was read. */
@Composable
private fun rememberSagaKnowledge(): SagaKnowledge? {
    val watched by remember { WatchedRepository.ensureLoaded(); WatchedRepository.uiState }.collectAsStateWithLifecycle()
    val fullyWatched by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val facts by TitleFactsRepository.facts.collectAsStateWithLifecycle()
    return produceState<SagaKnowledge?>(null, watched, fullyWatched, answers, facts) {
        SagaTitles.load()
        value = withContext(Dispatchers.Default) {
            sagaKnowledge(answers, facts, watched, fullyWatched)
        }
    }.value
}

private val CardWidth = 264.dp
/** Three posters side by side, uncropped. */
private val CoverHeight = 132.dp
private val CardHeight = 250.dp
private const val COVERS = 3

/** What the row of a profile showed last, so it doesn't come up empty each time Home is opened. */
private var lastRow: Pair<Int, List<Pair<Saga, SagaProgress>>>? = null

/** The sagas made in the active profile; null until they were read. */
@Composable
internal fun rememberMySagas(): List<Saga>? {
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val profileId = profiles.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    LaunchedEffect(profileId) { MySagas.open(profileId) }
    val mine by MySagas.sagas.collectAsStateWithLifecycle()
    return remember(mine) { mine?.mapNotNull { it.toSaga() } }
}

@Composable
internal fun HomeSagasRow(sectionPadding: Dp, onOpen: (sagaId: String) -> Unit, modifier: Modifier = Modifier, page: HomePage = HomePage.All) {
    val ticket = LocalTicketLook.current
    val cardHeight = if (ticket) TicketHeight else CardHeight
    val knowledge = rememberSagaKnowledge()
    val picked by SagaTitles.orders.collectAsStateWithLifecycle()
    val mine = rememberMySagas()
    val profileId = ProfileRepository.activeProfileId
    val hidden by MySagas.hidden.collectAsStateWithLifecycle()
    val deleted by MySagas.deleted.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<Saga?>(null) }
    val all by produceState(lastRow?.takeIf { it.first == profileId }?.second, knowledge, picked, mine) {
        if (knowledge == null || mine == null) return@produceState
        value = withContext(Dispatchers.Default) {
            // The user's own come before the ones that are built in.
            listOf(mine, SagaCatalog.all).flatMap { sagas -> sortedForHome(sagas.map { it to knowledge.progress(it.order(picked)) }) }
        }.also { lastRow = profileId to it }
    }
    val pages = if (page == HomePage.All) null else rememberSagaPages(all?.map { it.first }.orEmpty())
    val everywhere = remember(all, hidden, deleted) { all?.let { shownSagas(it, hidden + deleted) } }
    val sagas = remember(everywhere, page, pages) { everywhere?.filter { page == HomePage.All || pages?.get(it.first.id) == page } }
    if (sagas == null) {
        Spacer(modifier.height(cardHeight + 40.dp))
        return
    }
    val onHome by rememberUpdatedState(everywhere.orEmpty())
    LaunchedEffect(profileId) {
        SagaNewsCheck.open(profileId)
        while (true) {
            // Does nothing until a day has passed; the app can stay open for longer.
            SagaNewsCheck.start(profileId, onHome.map { it.first })
            delay(3_600_000L)
        }
    }
    val news by SagaNewsCheck.state.collectAsStateWithLifecycle()
    val written by MySagas.sagas.collectAsStateWithLifecycle()
    val withNews = remember(news, written) {
        news.sagas.filter { (id, saga) -> saga.items(written?.firstOrNull { it.id == id }).isNotEmpty() }.keys
    }
    NuvioShelfSection(
        title = stringResource(Res.string.sagas_title),
        entries = listOf(null) + sagas,
        modifier = modifier,
        headerHorizontalPadding = sectionPadding,
        rowContentPadding = PaddingValues(horizontal = sectionPadding),
        itemSpacing = 12.dp,
        key = { it?.first?.id ?: "create" },
    ) { entry ->
        if (entry == null) {
            Column(Modifier.height(cardHeight), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(Icons.Rounded.Add, stringResource(Res.string.sagas_create), Modifier.weight(1f)) { onOpen("") }
                ToolCard(Icons.Rounded.Checklist, stringResource(Res.string.sagas_choose), Modifier.weight(1f)) { choosing = true }
            }
        } else if (ticket) {
            SagaTicket(entry.first, entry.first.order(picked), entry.second, isNew = entry.first.id in withNews, onHold = { held = entry.first }) { onOpen(entry.first.id) }
        } else {
            SagaCard(entry.first, entry.first.order(picked), entry.second, isNew = entry.first.id in withNews, onHold = { held = entry.first }) { onOpen(entry.first.id) }
        }
    }
    held?.let { saga -> SagaHeldSheet(saga, onChoose = { choosing = true }) { held = null } }
    if (choosing) SagaChooser { choosing = false }
}

@Composable
private fun ToolCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        modifier.width(112.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, ink.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(30.dp))
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

private val TicketHeight = 142.dp
private const val DOTS = 12

/** Which page of Home each saga is on: anime when its shows are, else what it has more of. */
@Composable
private fun rememberSagaPages(sagas: List<Saga>): Map<String, HomePage> {
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val learned by AnimeTitles.ids.collectAsStateWithLifecycle()
    return remember(sagas, answers, learned) {
        val sorter = HomeSorter(learned)
        sagas.associate { saga ->
            val stops = saga.orders.flatMap { it.stops }.distinctBy { it.titleKey }
            val known = stops.mapNotNull { answers[it.titleKey]?.title }
            val shows = stops.count { it.isShow }
            saga.id to when {
                known.any { sorter.pageOf(it.type, it.id) == HomePage.Anime } -> HomePage.Anime
                stops.size - shows > shows -> HomePage.Movies
                else -> HomePage.Series
            }
        }
    }
}

/** A saga as a ticket: two of its posters, and on the stub how many stops are done. */
@Composable
internal fun SagaTicket(saga: Saga, order: SagaOrder, progress: SagaProgress, isNew: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val covers = remember(order, progress) { coverStops(order, progress, 2) }
    LaunchedEffect(covers) {
        // Not for a card that is only scrolled past.
        delay(700)
        SagaTitles.find(covers, episodes = false)
    }
    // Tells whether it is anime.
    val show = covers.firstNotNullOfOrNull { stop -> answers[stop.titleKey]?.title?.takeIf { stop.isShow } }
    LaunchedEffect(show?.id) { if (show != null) EpisodesLeftRepository.request(show.type, show.id) }
    TicketFrame(
        width = 324.dp, height = TicketHeight, stubWidth = 136.dp, onClick = onClick, onLongClick = onHold,
        stub = {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                TicketTitle(saga.name, 21.sp, maxLines = 3)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        if (progress.begun) stringResource(Res.string.sagas_count, progress.done, progress.total) else stringResource(Res.string.sagas_stops, progress.total),
                        color = colors.accent, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                    SagaDots(order.stops.map { progress.of(it).state }.filter { it != StopState.Unknown }, progress.fraction)
                }
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            covers.forEach { stop ->
                AsyncImage(
                    model = answers[stop.titleKey]?.title?.poster, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight().background(saga.line.copy(alpha = 0.18f)),
                )
            }
        }
        if (isNew) TicketTag(stringResource(Res.string.sagas_news_badge), Modifier.align(Alignment.TopStart).padding(8.dp), 14.sp)
    }
}

/** A dot for each stop, filled when it is done. Too many of them become a bar. */
@Composable
private fun SagaDots(states: List<StopState>, fraction: Float) {
    val colors = MaterialTheme.nuvio.colors
    if (states.size > DOTS) {
        NuvioProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth(), height = 4.dp)
        return
    }
    Canvas(Modifier.fillMaxWidth().height(7.dp)) {
        val radius = 3.2.dp.toPx()
        val step = minOf(12.dp.toPx(), (size.width - 2 * radius) / (states.size - 1).coerceAtLeast(1))
        states.forEachIndexed { i, state ->
            val at = Offset(radius + i * step, size.height / 2)
            if (state == StopState.Done) drawCircle(colors.accent, radius, at)
            else drawCircle(if (state == StopState.Started) colors.accent else colors.textMuted.copy(alpha = 0.6f), radius - 0.7.dp.toPx(), at, style = Stroke(1.4.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SagaCard(saga: Saga, order: SagaOrder, progress: SagaProgress, isNew: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val covers = remember(order, progress) { coverStops(order, progress, COVERS) }
    LaunchedEffect(covers) {
        // Not for a card that is only scrolled past.
        delay(700)
        SagaTitles.find(covers, episodes = false)
    }
    Column(Modifier.size(CardWidth, CardHeight).clip(RoundedCornerShape(14.dp)).background(saga.ground).combinedClickable(onClick = onClick, onLongClick = onHold)) {
        Box(Modifier.fillMaxWidth().height(CoverHeight)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                covers.forEach { stop ->
                    AsyncImage(
                        model = answers[stop.titleKey]?.title?.poster, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight().background(saga.line.copy(alpha = 0.12f)),
                    )
                }
            }
            // The posters run into the card, so a logo stands out below them.
            Box(
                Modifier.fillMaxWidth().height(44.dp).align(Alignment.BottomStart)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF14161C).copy(alpha = 0.75f)))),
            )
            if (isNew) Text(
                stringResource(Res.string.sagas_news_badge),
                Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            SagaName(saga, Modifier.fillMaxWidth().weight(1f))
            TrackMap(saga, if (progress.begun) progress.fraction else 0f, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).height(10.dp))
            Text(
                if (progress.begun) stringResource(Res.string.sagas_count, progress.done, progress.total) else stringResource(Res.string.sagas_stops, progress.total),
                color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            )
            Text(
                progress.next?.let { stringResource(Res.string.sagas_next_named, it.name) } ?: stringResource(Res.string.sagas_end),
                color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The saga's logo, or its sign and name when it has none. */
@Composable
private fun SagaName(saga: Saga, modifier: Modifier = Modifier, alignment: Alignment = Alignment.CenterStart) {
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val stop = saga.logoStop
    LaunchedEffect(stop) {
        if (stop == null) return@LaunchedEffect
        delay(700)
        SagaTitles.findLogo(stop)
    }
    val logo = stop?.let { answers[it.titleKey]?.title?.logo }?.takeIf { it.isNotEmpty() }
    var broken by remember(logo) { mutableStateOf(false) }
    if (logo != null && !broken) {
        AsyncImage(
            model = logo, contentDescription = saga.name, contentScale = ContentScale.Fit, alignment = alignment,
            onError = { broken = true }, modifier = modifier,
        )
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineBadge(saga)
        Text(
            saga.name, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The line's sign, like on a station wall. */
@Composable
private fun LineBadge(saga: Saga) {
    // Dark letters on light lines, white ones on dark lines.
    val light = saga.line.run { 0.299f * red + 0.587f * green + 0.114f * blue } > 0.55f
    Box(
        Modifier.heightIn(min = 30.dp).widthIn(min = 38.dp).clip(RoundedCornerShape(8.dp)).background(saga.line).padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(saga.short, color = if (light) Color(0xFF14161A) else Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private const val MAP_STOPS = 8

/** A little train line; the part travelled is bright. */
@Composable
private fun TrackMap(saga: Saga, fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val radius = 4.dp.toPx()
        val step = (size.width - 2 * radius) / (MAP_STOPS - 1)
        val points = List(MAP_STOPS) { i -> Offset(radius + i * step, size.height / 2) }
        // Somebody on their way is always past the first stop and never at the last one.
        val reached = when {
            fraction <= 0f -> 0
            fraction >= 1f -> MAP_STOPS
            else -> (fraction * MAP_STOPS).toInt().coerceIn(1, MAP_STOPS - 1)
        }
        val dim = Color.White.copy(alpha = 0.22f)
        points.zipWithNext().forEachIndexed { i, (from, to) ->
            drawLine(if (i + 1 < reached) saga.line else dim, from, to, 3.dp.toPx(), StrokeCap.Round)
        }
        points.forEachIndexed { i, point ->
            if (i < reached) drawCircle(saga.line, radius, point) else {
                drawCircle(Color(0xFF1A1D24), radius, point)
                drawCircle(if (i == reached) Color.White else Color.White.copy(alpha = 0.4f), radius - 1.dp.toPx(), point, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

/** Recommendations for the whole saga, like the ones on the page of a film or show. */
@Composable
private fun MoreLikeSaga(saga: Saga, order: SagaOrder, answers: Map<String, SagaAnswer>, onOpen: (MetaPreview) -> Unit) {
    val titles = tasteStops(order) { answers[it.titleKey]?.title != null }.mapNotNull { answers[it.titleKey]?.title }.distinctBy { it.id }
    val found by produceState(emptyList<MetaPreview>() to null as MoreLikeThisSource?, titles.map { it.id }) {
        // While titles are still being found the choice changes: wait until it holds.
        delay(800)
        val details = withContext(Dispatchers.Default) {
            coroutineScope {
                titles.map { title ->
                    async {
                        try {
                            MetaDetailsRepository.fetchWithMoreLikeThis(title.type, title.id)?.let { meta ->
                                if (meta.moreLikeThis.isEmpty()) meta.copy(moreLikeThis = SimilarTitles.find(meta), moreLikeThisSource = null) else meta
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        }
        value = moreLikeSaga(saga, details.map { it.moreLikeThis }) to details.filter { it.moreLikeThis.isNotEmpty() }.map { it.moreLikeThisSource }.distinct().singleOrNull()
    }
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val fullyWatched by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    DetailPosterRailSection(
        title = stringResource(Res.string.details_more_like_this),
        items = found.first,
        watchedKeys = watched.watchedKeys,
        fullyWatchedSeriesKeys = fullyWatched,
        horizontalScrollPadding = MaterialTheme.nuvio.spacing.screenHorizontal,
        sourceLabel = when (found.second) {
            MoreLikeThisSource.TMDB -> stringResource(Res.string.detail_more_like_this_powered_by_tmdb)
            MoreLikeThisSource.TRAKT -> stringResource(Res.string.detail_more_like_this_powered_by_trakt)
            MoreLikeThisSource.SIMKL -> stringResource(Res.string.detail_more_like_this_powered_by_simkl)
            null -> null
        },
        onPosterClick = onOpen,
    )
}

@Composable
internal fun SagaScreen(
    sagaId: String,
    onBack: () -> Unit,
    onOpenTitle: (SagaTitle) -> Unit,
    onPlay: (ContinueWatchingItem) -> Unit,
    onEdit: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
) {
    val mine = rememberMySagas()
    val own = mine?.firstOrNull { it.id == sagaId }
    val saga = own ?: remember(sagaId) { SagaCatalog.byId(sagaId) }
    if (saga == null) {
        // One of the user's own that wasn't read yet, or was just deleted.
        if (mine == null) return
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val scope = rememberCoroutineScope()
    val picked by SagaTitles.orders.collectAsStateWithLifecycle()
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val order = saga.order(picked)
    val knowledge = rememberSagaKnowledge()
    // Null for a moment after another order is picked: an old answer must not be shown for it.
    val computed by produceState<Pair<SagaOrder, SagaProgress>?>(null, knowledge, order) {
        if (knowledge != null) value = withContext(Dispatchers.Default) { order to knowledge.progress(order) }
    }
    val progress = computed?.takeIf { it.first === order }?.second
    LaunchedEffect(Unit) { SagaNewsCheck.open(ProfileRepository.activeProfileId) }
    val newsState by SagaNewsCheck.state.collectAsStateWithLifecycle()
    val writtenSagas by MySagas.sagas.collectAsStateWithLifecycle()
    val written = writtenSagas?.firstOrNull { it.id == sagaId }
    val news = newsState.sagas[sagaId]
    val newsItems = remember(news, written) { news?.items(written).orEmpty() }
    var looking by remember { mutableStateOf(false) }
    LaunchedEffect(order, progress != null) {
        if (progress == null) return@LaunchedEffect
        looking = true
        // From where they are to the end of the line, then what is behind them.
        val here = order.stops.indexOf(progress.next).coerceAtLeast(0)
        SagaTitles.find(order.stops.drop(here) + order.stops.take(here))
        looking = false
    }
    val unknownText = stringResource(Res.string.sagas_unknown_toast)
    fun open(stop: SagaStop) {
        answers[stop.titleKey]?.title?.let(onOpenTitle) ?: NuvioToastController.show(unknownText)
    }

    val list = rememberLazyListState()
    // The name is on the overview; the bar only repeats it once that is scrolled away.
    val pastOverview by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 1 } }
    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true, listState = list) {
        stickyHeader {
            NuvioScreenHeader(title = if (pastOverview) saga.name else "", onBack = onBack, singleLineTitle = true) {
                if (own != null) IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, stringResource(Res.string.sagas_edit), tint = MaterialTheme.colorScheme.onSurface)
                } else IconButton(onClick = { deleteBuiltIn(listOf(sagaId)); onBack() }) {
                    Icon(Icons.Rounded.Delete, stringResource(Res.string.sagas_delete), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (progress == null) return@NuvioScreen
        item(key = "overview") { 
            val covers = coverStops(order, progress, FAN) { stop -> answers[stop.titleKey]?.title?.let { it.poster != null && it.special == null } == true }
            Overview(saga, order, progress, looking, covers.mapNotNull { stop -> answers[stop.titleKey]?.title?.let { stop to it } }, onOpen = ::open)
        }
        if (news != null && newsItems.isNotEmpty()) item(key = "news") { SagaNewsCard(sagaId, news, written, newsItems) }
        if (saga.orders.size > 1) {
            item(key = "orders") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    saga.orders.forEach { other ->
                        Chip(label = other.name, selected = other === order, onClick = { scope.launch { SagaTitles.pick(saga, other) } })
                    }
                }
            }
        }
        progress.next?.let { next ->
            item(key = "next") {
                NextStop(
                    saga, next, answers[next.titleKey]?.title, progress.of(next),
                    onDetails = { open(next) },
                    onPlay = {
                        val title = answers[next.titleKey]?.title
                        if (title == null) open(next) else scope.launch {
                            // The player goes on with what follows here.
                            SagaPlaylist.start(ProfileRepository.activeProfileId, saga.id)
                            playItem(next, title)?.let(onPlay) ?: onOpenTitle(title)
                        }
                    },
                )
            }
        }
        itemsIndexed(order.parts, key = { i, _ -> "${order.name}:$i" }) { i, part ->
            PartCard(saga, part, progress, answers, first = i == 0, last = i == order.parts.lastIndex, onOpen = ::open)
        }
        item(key = "more") { MoreLikeSaga(saga, order, answers, onOpenMeta) }
    }
}

private const val FAN = 5
private val FanHeight = 236.dp

/** Posters held like a hand of cards, over the artwork of the first one that has any. */
@Composable
private fun PosterFan(saga: Saga, covers: List<Pair<SagaStop, SagaTitle>>, onOpen: (SagaStop) -> Unit) {
    Box(Modifier.fillMaxWidth().height(FanHeight), contentAlignment = Alignment.Center) {
        covers.firstNotNullOfOrNull { it.second.banner }?.let { art ->
            AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(0.5f))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF14161C).copy(alpha = 0.8f)))))
        // The outer ones first: the one in the middle is the next stop, and lies on top. Two are held next to each other.
        val places = if (covers.size == 2) listOf(-0.5f, 0.5f) else listOf(0f, -1f, 1f, -2f, 2f)
        covers.zip(places).reversed().forEach { (cover, place) ->
            val away = kotlin.math.abs(place)
            val height = 188.dp - 24.dp * away
            val shape = RoundedCornerShape(10.dp)
            AsyncImage(
                model = cover.second.poster, contentDescription = cover.first.name, contentScale = ContentScale.Crop,
                modifier = Modifier.offset(x = (if (covers.size == 2) 132.dp else 86.dp) * place, y = 7.dp * away).rotate(6f * place)
                    .size(width = height * 2 / 3, height = height).shadow(10.dp, shape).clip(shape).background(saga.ground)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), shape).clickable { onOpen(cover.first) },
            )
        }
    }
}

@Composable
internal fun Overview(
    saga: Saga,
    order: SagaOrder,
    progress: SagaProgress,
    looking: Boolean,
    covers: List<Pair<SagaStop, SagaTitle>>,
    onOpen: (SagaStop) -> Unit,
    name: @Composable () -> Unit = { SagaName(saga, Modifier.fillMaxWidth().height(64.dp), Alignment.Center) },
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(saga.ground)) {
        if (covers.isNotEmpty()) PosterFan(saga, covers, onOpen)
        OverviewText(saga, order, progress, looking, name)
    }
}

@Composable
private fun OverviewText(saga: Saga, order: SagaOrder, progress: SagaProgress, looking: Boolean, name: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        name()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.sagas_count, progress.done, progress.total),
                    color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                Text(order.name, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
            }
            Text("${(progress.fraction * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        // One piece of track for every part, as long as it has stops.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            order.parts.forEach { part ->
                val done = progress.countOf(part).let { (done, all) -> if (all == 0) 0f else done.toFloat() / all }
                Canvas(Modifier.weight(part.stops.size.toFloat()).height(6.dp)) {
                    val round = CornerRadius(size.height / 2)
                    drawRoundRect(Color.White.copy(alpha = 0.2f), cornerRadius = round)
                    if (done > 0f) drawRoundRect(saga.line, size = Size(size.width * done, size.height), cornerRadius = round)
                }
            }
        }
        val note = when {
            looking -> stringResource(Res.string.sagas_looking)
            progress.finished -> stringResource(Res.string.sagas_end)
            else -> null
        }
        note?.let { Text(it, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun NextStop(saga: Saga, stop: SagaStop, title: SagaTitle?, status: StopStatus, onDetails: () -> Unit, onPlay: () -> Unit) {
    val meta by produceState<MetaDetails?>(null, title?.id) {
        value = null
        if (title != null) value = details(title)
    }
    NuvioSurfaceCard {
        Text(
            stringResource(if (status.state == StopState.Started) Res.string.sagas_continue else Res.string.sagas_next),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        )
        (meta?.background ?: title?.banner)?.let { art ->
            Spacer(Modifier.height(10.dp))
            AsyncImage(
                model = art, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).aspectRatio(16f / 9f, matchHeightConstraintsFirst = false)
                    .clip(RoundedCornerShape(10.dp)).background(saga.ground).clickable(onClick = onDetails),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(placedName(stop, saga.lineOf(stop)) ?: stop.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(describe(stop, status, title?.special != null), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        meta?.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPlay, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) { Text(stringResource(Res.string.sagas_play)) }
            OutlinedButton(onClick = onDetails, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.sagas_details)) }
        }
    }
}

/** What the weekly check found. Nothing is put on the list without the user. */
@Composable
private fun SagaNewsCard(sagaId: String, news: SagaNews, own: MySaga?, items: List<SagaStop>) {
    val additions = remember(news, own) { own?.additions(news).orEmpty() }
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.sagas_save_failed)
    fun save(saga: MySaga) {
        scope.launch {
            try {
                MySagas.save(saga)
                SagaNewsCheck.seen(sagaId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                NuvioToastController.show(failed)
            }
        }
    }
    NuvioSurfaceCard {
        Text(stringResource(Res.string.sagas_news_title), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        items.forEach { stop ->
            Text(
                stop.seasons?.let { stringResource(Res.string.sagas_news_season, stop.name, it.first) } ?: "${stop.name} (${stop.year})",
                Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(12.dp))
        if (own == null || additions.isEmpty()) {
            Button(onClick = { SagaNewsCheck.seen(sagaId) }) { Text(stringResource(Res.string.action_ok)) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { save(own.withNews(news)) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.sagas_news_add)) }
                OutlinedButton(onClick = { save(own.without(additions)) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.sagas_news_ignore)) }
            }
        }
    }
}

/** One part of the line with its stops. A part that is done starts folded up. */
@Composable
private fun PartCard(
    saga: Saga,
    part: SagaPart,
    progress: SagaProgress,
    answers: Map<String, SagaAnswer>,
    first: Boolean,
    last: Boolean,
    onOpen: (SagaStop) -> Unit,
) {
    val (done, all) = progress.countOf(part)
    // Null until tapped: then it stays the way it was put.
    var opened by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val open = opened ?: (done < all || all == 0)
    NuvioSurfaceCard {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { opened = !open }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(width = 18.dp, height = 6.dp).clip(RoundedCornerShape(3.dp)).background(saga.line))
            Text(
                part.name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            Text("$done / $all", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            part.stops.forEachIndexed { i, stop ->
                StopRow(
                    saga, stop, answers[stop.titleKey]?.title, progress.of(stop),
                    isNext = stop == progress.next,
                    trackAbove = !(first && i == 0),
                    trackBelow = !(last && i == part.stops.lastIndex),
                    onClick = { onOpen(stop) },
                )
            }
        }
    }
}

@Composable
private fun StopRow(
    saga: Saga,
    stop: SagaStop,
    title: SagaTitle?,
    status: StopStatus,
    isNext: Boolean,
    trackAbove: Boolean,
    trackBelow: Boolean,
    onClick: () -> Unit,
) {
    val done = status.state == StopState.Done
    val quiet = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val ground = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val away = status.state == StopState.Unknown || status.state == StopState.NotOut
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .drawBehind {
                val x = 12.dp.toPx()
                val middle = size.height / 2
                val track = 4.dp.toPx()
                if (trackAbove) drawLine(if (done || isNext) saga.line else quiet, Offset(x, 0f), Offset(x, middle), track)
                if (trackBelow) drawLine(if (done) saga.line else quiet, Offset(x, middle), Offset(x, size.height), track)
                drawStation(Offset(x, middle), saga.line, ground, ink, quiet, done, isNext)
            }
            .padding(start = 34.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = title?.poster, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 48.dp, height = 72.dp).clip(RoundedCornerShape(6.dp)).background(saga.ground).alpha(if (away) 0.4f else 1f),
        )
        Column(Modifier.weight(1f)) {
            val names = remember(saga) { saga.orders.flatMap { it.stops }.map { it.name }.distinct() }
            Text(
                placedName(stop, remember(saga, stop) { saga.lineOf(stop) }) ?: listName(stop, names), color = if (away) ink.copy(alpha = 0.5f) else ink, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(describe(stop, status, title?.special != null, counted = false), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (isNext) {
                Text(
                    stringResource(Res.string.sagas_here), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        status.count?.let { count ->
            Text(
                count, color = if (isNext) ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                style = MaterialTheme.typography.labelLarge, fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

private fun DrawScope.drawStation(at: Offset, line: Color, ground: Color, ink: Color, quiet: Color, done: Boolean, isNext: Boolean) {
    val radius = (if (isNext) 10.dp else 8.dp).toPx()
    if (done) {
        drawCircle(line, radius, at)
        val check = Stroke(2.dp.toPx()).width
        drawLine(Color.White, at + Offset(-radius * 0.45f, 0f), at + Offset(-radius * 0.1f, radius * 0.38f), check, StrokeCap.Round)
        drawLine(Color.White, at + Offset(-radius * 0.1f, radius * 0.38f), at + Offset(radius * 0.48f, -radius * 0.36f), check, StrokeCap.Round)
        return
    }
    drawCircle(ground, radius, at)
    drawCircle(if (isNext) line else quiet, radius - 1.5.dp.toPx(), at, style = Stroke(3.dp.toPx()))
    if (isNext) drawCircle(ink, radius * 0.38f, at)
}

/** The first order [stop] is in, which is mostly that of the releases. */
private fun Saga.lineOf(stop: SagaStop): List<SagaStop> = orders.map { it.stops }.firstOrNull { line -> line.any { it.key == stop.key } }.orEmpty()

/** "OVA after season 2" when the name is really that of a newer OVA, see [comesAfter]. */
@Composable
internal fun placedName(stop: SagaStop, line: List<SagaStop>): String? {
    val show = remember(stop, line) { comesAfter(stop, line) } ?: return null
    val episode = show.episodes?.last?.takeIf { it != SagaStop.LAST_EPISODE }
    val season = show.seasons?.last?.takeIf { !show.openEnded }
    return when {
        episode != null -> stringResource(Res.string.sagas_ova_after_episode, episode)
        season != null -> stringResource(Res.string.sagas_ova_after_season, season)
        else -> stringResource(Res.string.sagas_ova_older)
    }
}

/** What [stop] is called in a list, with what sets it apart from the other [names] first. */
@Composable
internal fun listName(stop: SagaStop, names: List<String>): String {
    if (!isLongName(stop.name)) return stop.name
    return seasonsText(stop)?.let { "$it · ${stop.name}" } ?: remember(stop, names) { distinctName(stop.name, names) }
}

@Composable
internal fun seasonsText(stop: SagaStop): String? {
    stop.episodes?.let { episodes ->
        return when (episodes.last) {
            SagaStop.LAST_EPISODE -> stringResource(Res.string.sagas_part_from, episodes.first)
            episodes.first -> stringResource(Res.string.sagas_part_one, episodes.first)
            else -> stringResource(Res.string.sagas_part, episodes.first, episodes.last)
        }
    }
    val seasons = stop.seasons ?: return null
    return when {
        stop.openEnded -> stringResource(Res.string.sagas_seasons_from, seasons.first)
        seasons.first == seasons.last -> stringResource(Res.string.sagas_season, seasons.first)
        else -> stringResource(Res.string.sagas_seasons, seasons.first, seasons.last)
    }
}

/** "2021 · Season 1 · 3/6" or "Episodes 60–157 · 61/157"; without the last part when not [counted]. */
@Composable
internal fun describe(stop: SagaStop, status: StopStatus, isSpecial: Boolean = false, counted: Boolean = true): String = listOfNotNull(
    // The year is the show's first, which is wrong for a later season.
    stop.year.toString().takeIf { stop.isStart },
    if (stop.isShow) seasonsText(stop) ?: stringResource(Res.string.sagas_show) else stringResource(if (isSpecial) Res.string.sagas_special else Res.string.sagas_film),
    when (status.state) {
        StopState.NotOut -> stringResource(Res.string.sagas_not_out)
        StopState.Unknown -> stringResource(Res.string.sagas_unknown)
        StopState.Done, StopState.Started, StopState.Ahead -> status.count?.takeIf { counted }
    },
).joinToString(" · ")

private suspend fun details(title: SagaTitle): MetaDetails? = try {
    MetaDetailsRepository.fetch(type = title.type, id = title.id)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

/** The film, or the first episode of [stop] that wasn't watched, from where it was left. Null when that isn't known. */
internal suspend fun playItem(stop: SagaStop, title: SagaTitle): ContinueWatchingItem? {
    val meta = details(title) ?: return null
    val episode = if (title.special != null) {
        meta.specials().firstOrNull { it.episode == title.special } ?: return null
    } else if (stop.isShow || title.type.isEpisodicType()) {
        val keys = WatchedRepository.uiState.value.watchedKeys
        meta.releasedMainSeasonEpisodes(CurrentDateProvider.todayIsoDate())
            .filterIndexed { i, episode -> stop.has(episode.season, i + 1) }
            .firstOrNull { !WatchingState.isEpisodeWatched(keys, title.type, title.id, it) } ?: return null
    } else {
        null
    }
    val videoId = episode?.id ?: meta.defaultVideoId?.takeIf { it.isNotBlank() } ?: title.id
    WatchProgressRepository.progressForVideo(videoId = videoId, parentMetaId = title.id)?.takeIf { it.isResumable }?.let { return it.toContinueWatchingItem() }
    return ContinueWatchingItem(
        parentMetaId = title.id,
        parentMetaType = title.type,
        videoId = videoId,
        title = meta.name,
        subtitle = "",
        imageUrl = episode?.thumbnail ?: meta.background ?: meta.poster,
        logo = meta.logo,
        poster = meta.poster ?: title.poster,
        background = meta.background,
        seasonNumber = episode?.season,
        episodeNumber = episode?.episode,
        episodeTitle = episode?.title,
        episodeThumbnail = episode?.thumbnail,
        resumePositionMs = 0L,
        durationMs = 0L,
        progressFraction = 0f,
    )
}
