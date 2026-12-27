package com.nuvio.app.features.curio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.curio.engine.CurioBuildState
import com.nuvio.app.features.curio.engine.CurioHealth
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.engine.CurioTasteSummary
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
    onSettings: () -> Unit,
) {
    val (profileId, state) = rememberCurioState()
    val saved by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val building by CurioPicksStore.buildState.collectAsStateWithLifecycle(initialValue = CurioBuildState.Idle)
    val taste by CurioPicksStore.taste.collectAsStateWithLifecycle(initialValue = null)
    val health by CurioPicksStore.health.collectAsStateWithLifecycle(initialValue = null)
    val tmdb by remember { TmdbSettingsRepository.ensureLoaded(); TmdbSettingsRepository.uiState }.collectAsStateWithLifecycle()
    val hasKey = remember(tmdb) { TmdbSettingsRepository.effectiveApiKey().isNotBlank() }
    val picks = saved?.takeIf { it.profileId == profileId }

    var typeName by rememberSaveable { mutableStateOf(CurioType.All.name) }
    val type = CurioType.valueOf(typeName)
    val mood = state.mood()
    val shown = remember(picks, type, mood) { picks?.picksFor(type, mood).orEmpty() }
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

    NuvioScreen(modifier = Modifier.fillMaxSize(), listState = list, titleAddsStatusBar = true) {
        stickyHeader {
            NuvioScreenHeader(title = stringResource(Res.string.curio_title), onBack = onBack) {
                if (picks != null) {
                    IconButton(onClick = onDice) { Icon(Icons.Default.Casino, stringResource(Res.string.curio_dice_title), tint = MaterialTheme.colorScheme.onSurface) }
                }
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
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CurioType.entries, key = { it.name }) { Chip(stringResource(it.label), selected = it == type, onClick = { typeName = it.name }) }
            }
        }
        if (type.hasMoods) {
            item(key = "moods") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CurioMoodId.entries, key = { it.name }) { choice ->
                        Chip(
                            stringResource(choice.label), selected = choice == mood,
                            onClick = { CurioStateRepository.update(profileId) { it.copy(mood = choice.name) } },
                        )
                    }
                }
            }
        }
        item(key = "status") { Status(building, picks.coldStart) }
        if (shown.isEmpty()) {
            item(key = "empty") { Note(stringResource(Res.string.curio_empty)) }
        }
        shown.forEachIndexed { index, pick ->
            item(key = pick.key, contentType = if (index == 0) "top" else "pick") {
                LaunchedEffect(pick.key) {
                    // Scrolled past isn't seen.
                    delay(1_000)
                    if (reported.add(pick.key)) CurioPicksStore.reportShown(listOf(pick.key))
                }
                val rating = state.ratingOf(pick.key)
                if (index == 0) TopPick(pick, rating, { open(pick) }, { asked = pick }) else PickRow(pick, rating, { open(pick) }, { asked = pick })
            }
        }
        taste?.let { summary -> item(key = "taste") { Taste(summary, health) } }
    }
    asked?.let { pick -> CurioRatingSheet(CurioRatingTarget(profileId, pick.key, pick.title), pick) { asked = null } }
}

@Composable
private fun FirstBuild(building: CurioBuildState) {
    NuvioSurfaceCard {
        if (building == CurioBuildState.Failed) {
            Note(stringResource(Res.string.curio_failed))
            TextButton(onClick = CurioPicksStore::requestRebuild) { Text(stringResource(Res.string.action_retry)) }
        } else {
            Text(stringResource(Res.string.curio_first_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopPick(pick: CurioPick, rating: CurioRating?, onOpen: () -> Unit, onMore: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).combinedClickable(onClick = onOpen, onLongClick = onMore)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            AsyncImage(
                model = pick.backdrop ?: pick.poster, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
            Text(
                pick.title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
            )
        }
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
            Words(pick, Modifier.weight(1f), title = false)
            Marks(rating, onMore)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickRow(pick: CurioPick, rating: CurioRating?, onOpen: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onOpen, onLongClick = onMore),
        verticalAlignment = Alignment.Top,
    ) {
        Cover(pick, Modifier.size(width = 84.dp, height = 126.dp))
        Words(pick, Modifier.weight(1f).padding(start = 12.dp, top = 4.dp), title = true)
        Marks(rating, onMore)
    }
}

@Composable
internal fun Cover(pick: CurioPick, modifier: Modifier) {
    AsyncImage(
        model = pick.poster, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun Words(pick: CurioPick, modifier: Modifier, title: Boolean) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (title) Text(pick.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(pick.facts(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (pick.isDiscovery) stringResource(Res.string.curio_different, pick.reason) else pick.reason,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        pick.overview?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Marks(rating: CurioRating?, onMore: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onMore) { Icon(Icons.Default.MoreVert, stringResource(Res.string.curio_more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        when (rating) {
            CurioRating.Loved -> Icon(Icons.Default.Favorite, stringResource(Res.string.curio_love), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            CurioRating.Liked -> Icon(Icons.Default.ThumbUp, stringResource(Res.string.curio_like), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            else -> Unit
        }
    }
}

/** What Curio learned, so its picks are no mystery. */
@Composable
private fun Taste(taste: CurioTasteSummary, health: CurioHealth?) {
    var open by rememberSaveable { mutableStateOf(false) }
    NuvioSurfaceCard {
        Text(
            stringResource(Res.string.curio_taste), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp),
        )
        taste.lately?.let { Note(it) }
        if (!open) {
            TextButton(onClick = { open = true }) { Text(stringResource(Res.string.curio_taste_show)) }
            return@NuvioSurfaceCard
        }
        listOf(
            Res.string.curio_taste_genres to taste.genres,
            Res.string.curio_taste_decades to taste.decades,
            Res.string.curio_taste_languages to taste.languages,
        ).filter { it.second.isNotEmpty() }.forEach { (heading, bars) ->
            Text(stringResource(heading), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
            val most = bars.maxOf { it.share }.coerceAtLeast(0.01f)
            bars.take(5).forEach { bar ->
                Text(bar.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                Meter(bar.share / most, MaterialTheme.colorScheme.primary)
            }
        }
        if (taste.people.isNotEmpty()) {
            Text(stringResource(Res.string.curio_taste_people), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
            Note(taste.people.take(8).joinToString(", ") { it.first })
        }
        if (health != null && health.shown > 0) {
            Text(stringResource(Res.string.curio_health), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
            Note(stringResource(Res.string.curio_health_line, health.shown, health.opened, health.played, health.finished))
        }
    }
}
