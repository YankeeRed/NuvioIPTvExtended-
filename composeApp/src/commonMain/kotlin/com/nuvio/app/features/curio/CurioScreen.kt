package com.nuvio.app.features.curio

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.curio.engine.CurioBuildState
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CurioScreen(
    onBack: () -> Unit,
    onOpen: (MetaPreview) -> Unit,
    onDice: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
) {
    val (profileId, state) = rememberCurioState()
    val saved by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val building by CurioPicksStore.buildState.collectAsStateWithLifecycle(initialValue = CurioBuildState.Idle)
    val tmdb by remember { TmdbSettingsRepository.ensureLoaded(); TmdbSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val hasKey = remember(tmdb) { TmdbSettingsRepository.effectiveApiKey().isNotBlank() }
    val picks = saved?.takeIf { it.profileId == profileId }

    var typeName by rememberSaveable { mutableStateOf(CurioType.All.name) }
    val type = CurioType.valueOf(typeName)
    val mood = state.mood()
    val shown = remember(picks, type, mood) { picks?.picksFor(type, mood).orEmpty() }
    val rows = remember(picks, type, mood) { picks?.moodRows(type, mood).orEmpty() }
    val color = if (type.hasMoods) mood.color else MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val ratedText = stringResource(Res.string.curio_rated)
    val hiddenText = stringResource(Res.string.curio_hidden)
    var asked by remember { mutableStateOf<CurioPick?>(null) }
    val reported = remember(profileId) { mutableSetOf<String>() }
    val list = rememberLazyListState()

    LaunchedEffect(profileId) { CurioStateRepository.update(profileId) { it.copy(opened = true) } }
    // The key can also be entered in the TMDB settings.
    LaunchedEffect(hasKey, profileId) {
        if (!hasKey) return@LaunchedEffect
        delay(1_500)
        if (CurioPicksStore.hasNothingFor(profileId)) CurioPicksStore.requestRebuild()
    }
    fun open(pick: CurioPick) {
        CurioPicksStore.reportOpened(pick.key)
        onOpen(pick.toPreview())
    }

    fun choose(next: CurioMoodId) = CurioStateRepository.update(profileId) { it.copy(mood = next.name) }
    fun rate(pick: CurioPick, rating: CurioRating) {
        CurioStateRepository.rate(profileId, pick.key, rating)
        if (rating != CurioRating.Cleared) NuvioToastController.show(if (rating == CurioRating.NotForMe) hiddenText else ratedText)
    }

    @Composable
    fun Seen(pick: CurioPick) {
        LaunchedEffect(pick.key) {
            // Scrolled past isn't seen.
            delay(1_000)
            if (reported.add(pick.key)) CurioPicksStore.reportShown(listOf(pick.key))
        }
    }

    MoodThemed(color) { NuvioScreen(modifier = Modifier.fillMaxSize(), listState = list, titleAddsStatusBar = true) {
        stickyHeader {
            NuvioScreenHeader(title = stringResource(Res.string.curio_title), onBack = onBack) {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, stringResource(Res.string.curio_settings), tint = MaterialTheme.colorScheme.onSurface) }
            }
        }
        if (!hasKey) {
            if (picks == null) item(key = "intro") { Note(stringResource(Res.string.curio_intro)) }
            item(key = "key") { CurioKeyCard(onSaved = CurioPicksStore::requestRebuild) }
        }
        if (picks == null) {
            if (hasKey) item(key = "first") { FirstBuild(building) }
            return@NuvioScreen
        }
        item(key = "types") {
            if (LocalTicketLook.current) SlantedTabs(CurioType.entries, type, { typeName = it.name }, Modifier.height(48.dp)) { stringResource(it.label) }
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CurioType.entries, key = { it.name }) { Chip(stringResource(it.label), selected = it == type, onClick = { typeName = it.name }) }
            }
        }
        if (type.hasMoods) item(key = "moods") { MoodRow(mood, ::choose) }
        if (shown.isEmpty()) item(key = "empty") { Note(stringResource(Res.string.curio_empty)) }
        val deck = shown.take(DECK_SIZE)
        if (deck.isNotEmpty()) {
            item(key = "deck") {
                // Another mood or type starts at its first pick again.
                val pager = key(type, mood) { rememberPagerState { deck.size } }
                HorizontalPager(pager, contentPadding = PaddingValues(end = 28.dp), pageSpacing = 12.dp, key = { deck.getOrNull(it)?.key ?: it }) { page ->
                    val pick = deck.getOrNull(page) ?: return@HorizontalPager
                    // The next card peeks in at the side, which isn't being seen.
                    if (pager.settledPage == page) Seen(pick)
                    DeckCard(pick, state.ratingOf(pick.key), color, { open(pick) }, { rate(pick, it) }, { asked = pick }, place = "${page + 1} / ${deck.size}")
                }
            }
        }
        item(key = "shortcuts") { Shortcuts(onDice, onStats) }
        val rest = shown.drop(DECK_SIZE)
        if (rest.isNotEmpty()) {
            item(key = "rest") { Shelf(stringResource(Res.string.curio_more_picks), rest, { Seen(it) }, ::open) { asked = it } }
        }
        rows.forEach { row ->
            item(key = "mood:${row.mood.name}", contentType = "shelf") {
                Shelf(stringResource(row.mood.label), row.picks, { Seen(it) }, ::open, onAll = {
                    choose(row.mood)
                    scope.launch { list.animateScrollToItem(0) }
                }) { asked = it }
            }
        }
        item(key = "status") { Status(building, picks.coldStart) }
    } }
    asked?.let { pick -> CurioRatingSheet(CurioRatingTarget(profileId, pick.key, pick.title), pick) { asked = null } }
}

/** A row of posters; holding one down asks how it was. */
@Composable
private fun Shelf(title: String, picks: List<CurioPick>, seen: @Composable (CurioPick) -> Unit, onOpen: (CurioPick) -> Unit, onAll: (() -> Unit)? = null, onMore: (CurioPick) -> Unit) {
    NuvioShelfSection(title = title, entries = picks, onViewAllClick = onAll, key = { it.key }) { pick ->
        seen(pick)
        NuvioPosterCard(title = pick.title, imageUrl = pick.poster, detailLine = pick.reason, onClick = { onOpen(pick) }, onLongClick = { onMore(pick) })
    }
}

private const val DECK_SIZE = 6

@Composable
private fun FirstBuild(building: CurioBuildState) {
    NuvioSurfaceCard {
        if (building == CurioBuildState.Failed) {
            Note(stringResource(Res.string.curio_failed))
            TextButton(onClick = CurioPicksStore::requestRebuild) { Text(stringResource(Res.string.action_retry)) }
        } else {
            CurioHeading(stringResource(Res.string.curio_first_title))
            Note(stringResource(Res.string.curio_first))
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

@Composable
private fun Status(building: CurioBuildState, coldStart: Boolean) {
    Column {
        if (coldStart) Note(stringResource(Res.string.curio_cold))
        when (building) {
            CurioBuildState.Building -> {
                Note(stringResource(Res.string.curio_building))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Note(stringResource(if (building == CurioBuildState.Failed) Res.string.curio_failed_kept else Res.string.curio_daily), Modifier.weight(1f))
                TextButton(onClick = CurioPicksStore::requestRebuild) { Text(stringResource(Res.string.curio_refresh)) }
            }
        }
    }
}

/** One of the first picks, as big as the screen allows. Rating it takes one tap. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DeckCard(pick: CurioPick, rating: CurioRating?, color: Color, onOpen: () -> Unit, onRate: (CurioRating) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, place: String? = null) {
    if (LocalTicketLook.current) return TicketDeckCard(pick, place, onOpen, onMore, modifier) { RateButtons(rating, MaterialTheme.nuvio.colors.accent, onRate, onMore) }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.10f), color.copy(alpha = 0.32f))))
            .border(1.dp, color.copy(alpha = 0.35f), shape)
            .combinedClickable(onClick = onOpen, onLongClick = onMore),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            AsyncImage(
                model = pick.backdrop ?: pick.poster, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
            // The name stays when the logo can't be loaded.
            var hasLogo by remember(pick.key) { mutableStateOf(false) }
            if (!hasLogo) {
                Text(
                    pick.title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                )
            }
            if (pick.logo != null) {
                AsyncImage(
                    model = pick.logo, contentDescription = pick.title, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    onSuccess = { hasLogo = true }, onError = { hasLogo = false },
                    modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).size(width = 210.dp, height = 64.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(pick.facts(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pick.reasonPoster != null) {
                    AsyncImage(pick.reasonPoster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width = 24.dp, height = 36.dp).clip(RoundedCornerShape(5.dp)))
                }
                Pill(if (pick.isDiscovery) stringResource(Res.string.curio_different, pick.reason) else pick.reason, color)
            }
            // The same height for every card, or the page would jump while swiping.
            Text(
                pick.overview.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onOpen, colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = color.inkOn)) {
                    Text(stringResource(Res.string.curio_dice_open), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                RateButtons(rating, color, onRate, onMore)
            }
        }
    }
}

@Composable
private fun RateButtons(rating: CurioRating?, color: Color, onRate: (CurioRating) -> Unit, onMore: () -> Unit) {
    RateButton(Icons.Default.Favorite, Res.string.curio_love, rating == CurioRating.Loved, color) { onRate(if (rating == CurioRating.Loved) CurioRating.Cleared else CurioRating.Loved) }
    RateButton(Icons.Default.ThumbUp, Res.string.curio_like, rating == CurioRating.Liked, color) { onRate(if (rating == CurioRating.Liked) CurioRating.Cleared else CurioRating.Liked) }
    RateButton(Icons.Default.Block, Res.string.curio_not_for_me, rating == CurioRating.NotForMe, color) { onRate(CurioRating.NotForMe) }
    RateButton(Icons.Default.MoreVert, Res.string.curio_more, false, color, onMore)
}

@Composable
private fun RateButton(icon: ImageVector, label: StringResource, on: Boolean, color: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(icon, stringResource(label), tint = if (on) color else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
    }
}

/** Fifteen moods, in one row to swipe through. */
@Composable
internal fun MoodRow(chosen: CurioMoodId, onChoose: (CurioMoodId) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), state = rememberLazyListState(chosen.ordinal)) {
        items(CurioMoodId.entries, key = { it.name }) { mood ->
            ColorTile(stringResource(mood.label), mood.icon, mood.color, onClick = { onChoose(mood) }, selected = mood == chosen, modifier = Modifier.width(118.dp))
        }
    }
}

@Composable
internal fun Shortcuts(onDice: () -> Unit, onStats: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ColorTile(
            stringResource(Res.string.curio_dice_title), Icons.Default.Casino, CurioMoodId.MindBending.color, onDice,
            Modifier.weight(1f), detail = stringResource(Res.string.curio_dice_sub),
        )
        ColorTile(
            stringResource(Res.string.curio_stats_title), Icons.Default.Insights, CurioMoodId.Strange.color, onStats,
            Modifier.weight(1f), detail = stringResource(Res.string.curio_stats_sub),
        )
    }
}

@Composable
internal fun Cover(pick: CurioPick, modifier: Modifier) {
    AsyncImage(
        model = pick.poster, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(if (LocalTicketLook.current) 3.dp else 10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    )
}
