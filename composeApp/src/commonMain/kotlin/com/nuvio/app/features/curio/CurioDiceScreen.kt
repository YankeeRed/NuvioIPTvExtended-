package com.nuvio.app.features.curio

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.features.curio.engine.CurioDiceEra
import com.nuvio.app.features.curio.engine.CurioDiceFilter
import com.nuvio.app.features.curio.engine.CurioDiceLength
import com.nuvio.app.features.curio.engine.CurioDiceResult
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.engine.CurioTitleKind
import com.nuvio.app.features.home.MetaPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val AnyDiceFilter = CurioDiceFilter(kind = null)

/** The filter without the answer the engine says is in the way. */
internal fun CurioDiceFilter.without(field: String): CurioDiceFilter = when (field) {
    "genre" -> copy(genre = null)
    "era" -> copy(era = null)
    "length" -> copy(length = null)
    "mood" -> copy(mood = null)
    else -> copy(kind = null, anime = false)
}

/** The answers and rolls so far: nothing comes up twice, and the backups of a roll make the next one instant. */
@Stable
internal class CurioDiceRolls(private val roll: suspend (CurioDiceFilter, Set<String>) -> CurioDiceResult) {
    var filter by mutableStateOf(AnyDiceFilter)
        private set
    var current by mutableStateOf<CurioPick?>(null)
        private set
    var before by mutableStateOf<List<CurioPick>>(emptyList())
        private set
    /** True when every title that fits has been rolled. */
    var usedUp by mutableStateOf(false)
        private set
    private val rolled = LinkedHashSet<String>()
    private val backups = ArrayDeque<CurioPick>()

    fun answer(next: CurioDiceFilter) {
        filter = next
        // Backups were drawn for the answers of that moment.
        backups.clear()
        usedUp = false
    }

    suspend fun next() {
        val pick = backups.removeFirstOrNull() ?: roll(filter, rolled.toSet()).let { result ->
            backups.addAll(result.backups)
            result.pick
        }
        usedUp = pick == null
        if (pick == null) return
        rolled += pick.key
        current?.let { before = (listOf(it) + before.filter { old -> old.key != it.key }).take(12) }
        current = pick
    }

    /** Not for me: gone from the page, too. */
    fun dropCurrent() { current = null }

    fun show(pick: CurioPick) {
        val shown = current
        before = (listOfNotNull(shown) + before.filter { it.key != pick.key })
        current = pick
    }
}

/** Kept while the app is open: looking at the details of a pick doesn't throw the dice away. */
private var lastRolls: Pair<Int, CurioDiceRolls>? = null

private fun rollsOf(profileId: Int): CurioDiceRolls =
    lastRolls?.takeIf { it.first == profileId }?.second ?: CurioDiceRolls(CurioPicksStore::roll).also { lastRolls = profileId to it }

@Composable
internal fun CurioDiceScreen(onBack: () -> Unit, onOpen: (MetaPreview) -> Unit) {
    val scope = rememberCoroutineScope()
    val (profileId, state) = rememberCurioState()
    val saved by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val ready = saved?.profileId == profileId
    val rolls = remember(profileId) { rollsOf(profileId) }
    val filter = rolls.filter
    var reel by remember { mutableStateOf<CurioPick?>(null) }
    val rolling = reel != null
    val list = rememberLazyListState()

    val matches = remember(filter, saved, ready) { if (ready) CurioPicksStore.diceMatches(filter) else 0 }
    val loosen = remember(filter, matches, ready) { if (ready && matches == 0) CurioPicksStore.diceLoosen(filter) else null }
    val genres = remember(saved, ready) { if (ready) CurioPicksStore.diceGenres() else emptyList() }

    fun roll() {
        if (rolling) return
        val covers = CurioPicksStore.diceSample(filter, 40).shuffled().take(REEL)
        reel = covers.firstOrNull() ?: return
        scope.launch {
            try {
                list.animateScrollToItem(0)
                covers.forEachIndexed { index, pick ->
                    reel = pick
                    // Slower towards the end, as a die is.
                    delay(70L + index * 14L)
                }
                rolls.next()
            } finally {
                reel = null
            }
        }
    }

    NuvioScreen(modifier = Modifier.fillMaxSize(), listState = list, titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = stringResource(Res.string.curio_dice_title), onBack = onBack) }
        if (!ready) {
            item(key = "empty") { Note(stringResource(Res.string.curio_dice_empty)) }
            return@NuvioScreen
        }
        val pick = rolls.current
        if (rolling || pick != null) {
            item(key = "pick") {
                Result(
                    reel = reel,
                    pick = pick,
                    onOpen = { CurioPicksStore.reportOpened(it.key); onOpen(it.toPreview()) },
                    onAgain = ::roll,
                    onNotForMe = {
                        CurioStateRepository.rate(profileId, it.key, CurioRating.NotForMe)
                        rolls.dropCurrent()
                        roll()
                    },
                )
            }
        }
        if (rolls.usedUp && !rolling) item(key = "used_up") { Note(stringResource(Res.string.curio_dice_used_up)) }
        item(key = "questions") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Question(Res.string.curio_dice_q_type) {
                    choice(Res.string.curio_dice_any, filter.kind == null && !filter.anime) { rolls.answer(filter.copy(kind = null, anime = false)) }
                    choice(Res.string.curio_type_movies, filter.kind == CurioTitleKind.Movie) { rolls.answer(filter.copy(kind = CurioTitleKind.Movie, anime = false)) }
                    choice(Res.string.curio_type_series, filter.kind == CurioTitleKind.Series) { rolls.answer(filter.copy(kind = CurioTitleKind.Series, anime = false)) }
                    choice(Res.string.curio_type_anime, filter.anime) { rolls.answer(filter.copy(kind = null, anime = true)) }
                }
                Question(Res.string.curio_dice_q_mood) {
                    choice(Res.string.curio_dice_any, filter.mood == null) { rolls.answer(filter.copy(mood = null)) }
                    CurioMoodId.entries.drop(1).forEach { mood -> choice(mood.label, filter.mood == mood) { rolls.answer(filter.copy(mood = mood)) } }
                }
                Question(Res.string.curio_dice_q_length) {
                    choice(Res.string.curio_dice_any, filter.length == null) { rolls.answer(filter.copy(length = null)) }
                    CurioDiceLength.entries.forEach { length -> choice(length.label, filter.length == length) { rolls.answer(filter.copy(length = length)) } }
                }
                Question(Res.string.curio_dice_q_genre) {
                    choice(Res.string.curio_dice_any, filter.genre == null) { rolls.answer(filter.copy(genre = null)) }
                    items(genres, key = { it }) { genre -> Chip(genre, selected = filter.genre == genre, onClick = { rolls.answer(filter.copy(genre = genre)) }) }
                }
                Question(Res.string.curio_dice_q_era) {
                    choice(Res.string.curio_dice_any, filter.era == null) { rolls.answer(filter.copy(era = null)) }
                    CurioDiceEra.entries.forEach { era -> choice(era.label, filter.era == era) { rolls.answer(filter.copy(era = era)) } }
                }
            }
        }
        item(key = "roll") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NuvioPrimaryButton(text = stringResource(Res.string.curio_dice_roll), enabled = matches > 0 && !rolling, onClick = ::roll)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Note(
                        if (matches == 0) stringResource(Res.string.curio_dice_none) else stringResource(Res.string.curio_dice_matches, matches),
                        Modifier.weight(1f),
                    )
                    if (filter != AnyDiceFilter) TextButton(onClick = { rolls.answer(AnyDiceFilter) }) { Text(stringResource(Res.string.curio_dice_reset)) }
                }
                if (loosen != null) {
                    val field = stringResource(diceFieldLabel(loosen.field))
                    OutlinedButton(onClick = { rolls.answer(filter.without(loosen.field)) }) {
                        Text(stringResource(Res.string.curio_dice_loosen, field, loosen.matchesIfLoosened))
                    }
                }
            }
        }
        // Titles marked Not for me since are left out.
        val before = rolls.before.filter { state.ratingOf(it.key) != CurioRating.NotForMe }
        if (before.isNotEmpty()) {
            item(key = "before") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.curio_dice_before), style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(before, key = { it.key }) { old ->
                            Cover(old, Modifier.size(width = 70.dp, height = 105.dp).clickable(enabled = !rolling) { rolls.show(old); scope.launch { list.animateScrollToItem(0) } })
                        }
                    }
                }
            }
        }
    }
}

private const val REEL = 14

private fun LazyListScope.choice(label: StringResource, selected: Boolean, onClick: () -> Unit) =
    item(key = label.key) { Chip(stringResource(label), selected = selected, onClick = onClick) }

@Composable
private fun Question(title: StringResource, choices: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = choices)
    }
}

@Composable
private fun Result(reel: CurioPick?, pick: CurioPick?, onOpen: (CurioPick) -> Unit, onAgain: () -> Unit, onNotForMe: (CurioPick) -> Unit) {
    val shown = reel ?: pick ?: return
    NuvioSurfaceCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Crossfade(shown, animationSpec = tween(if (reel == null) 350 else 60)) { cover ->
                Box(Modifier.clickable(enabled = reel == null) { onOpen(cover) }) { Cover(cover, Modifier.size(width = 160.dp, height = 240.dp)) }
            }
            if (reel != null || pick == null) {
                Note(stringResource(Res.string.curio_dice_rolling))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            Text(pick.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(pick.facts(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Text(pick.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            pick.overview?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            }
            NuvioPrimaryButton(text = stringResource(Res.string.curio_dice_open), onClick = { onOpen(pick) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAgain) { Text(stringResource(Res.string.curio_dice_again)) }
                TextButton(onClick = { onNotForMe(pick) }) { Text(stringResource(Res.string.curio_not_for_me)) }
            }
        }
    }
}

private fun diceFieldLabel(field: String): StringResource = when (field) {
    "genre" -> Res.string.curio_dice_name_genre
    "era" -> Res.string.curio_dice_name_era
    "length" -> Res.string.curio_dice_name_length
    "mood" -> Res.string.curio_dice_name_mood
    else -> Res.string.curio_dice_name_type
}

private val CurioDiceLength.label: StringResource
    get() = when (this) {
        CurioDiceLength.Under90 -> Res.string.curio_dice_len_short
        CurioDiceLength.From90To120 -> Res.string.curio_dice_len_mid
        CurioDiceLength.Over120 -> Res.string.curio_dice_len_long
    }

private val CurioDiceEra.label: StringResource
    get() = when (this) {
        CurioDiceEra.Seventies -> Res.string.curio_dice_era_70s
        CurioDiceEra.Eighties -> Res.string.curio_dice_era_80s
        CurioDiceEra.Nineties -> Res.string.curio_dice_era_90s
        CurioDiceEra.TwoThousands -> Res.string.curio_dice_era_2000s
        CurioDiceEra.TwentyTens -> Res.string.curio_dice_era_2010s
        CurioDiceEra.Recent -> Res.string.curio_dice_era_recent
    }
