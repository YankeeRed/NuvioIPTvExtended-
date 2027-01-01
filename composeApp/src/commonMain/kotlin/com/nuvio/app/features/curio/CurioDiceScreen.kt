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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.TicketTitle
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.features.curio.engine.CurioDiceLoosen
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

/** The questions before the first roll, one at a time. */
internal enum class CurioDiceStep { Type, Mood, Length, Ready }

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
    var step by mutableStateOf(CurioDiceStep.Type)
        private set
    private val rolled = LinkedHashSet<String>()
    private val backups = ArrayDeque<CurioPick>()

    fun answer(next: CurioDiceFilter) {
        filter = next
        // Backups were drawn for the answers of that moment.
        backups.clear()
        usedUp = false
    }

    /** An answer, and on to the next question. */
    fun answerStep(next: CurioDiceFilter) {
        answer(next)
        forward()
    }

    /** Whether one question was opened again, which leads straight back to the answers. */
    private var changing = false

    private fun forward() {
        step = if (changing) CurioDiceStep.Ready else CurioDiceStep.entries.getOrElse(step.ordinal + 1) { CurioDiceStep.Ready }
        changing = false
    }

    fun change(wanted: CurioDiceStep) {
        changing = true
        step = wanted
    }

    val canGoBack: Boolean get() = step != CurioDiceStep.Ready && (changing || step != CurioDiceStep.Type)

    fun back() {
        if (!canGoBack) return
        step = if (changing) CurioDiceStep.Ready else CurioDiceStep.entries[step.ordinal - 1]
        changing = false
    }

    /** Ready to roll with [wanted], whatever was answered before. */
    fun startWith(wanted: CurioDiceFilter) {
        putAway()
        answer(wanted)
        step = CurioDiceStep.Ready
    }

    /** From the pick back to the answers. */
    fun putAway() {
        current?.let { before = listOf(it) + before.filter { old -> old.key != it.key } }
        current = null
        step = CurioDiceStep.Ready
    }

    suspend fun next() {
        step = CurioDiceStep.Ready
        changing = false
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

internal fun rollsOf(profileId: Int): CurioDiceRolls =
    lastRolls?.takeIf { it.first == profileId }?.second ?: CurioDiceRolls(CurioPicksStore::roll).also { lastRolls = profileId to it }

@Composable
internal fun CurioDiceScreen(onBack: () -> Unit, onOpen: (MetaPreview) -> Unit) {
    val scope = rememberCoroutineScope()
    val (profileId, state) = rememberCurioState()
    val saved by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    val ready = saved?.profileId == profileId
    val rolls = remember(profileId) { rollsOf(profileId) }
    val filter = rolls.filter
    val color = (filter.mood ?: CurioMoodId.ForYou).color
    // The covers going by while the die rolls, and the first of them now.
    var reel by remember { mutableStateOf<List<CurioPick>>(emptyList()) }
    var at by remember { mutableIntStateOf(0) }
    val rolling = reel.isNotEmpty()
    var side by remember { mutableIntStateOf(5) }
    val list = rememberLazyListState()

    val matches = remember(filter, saved, ready, state) { if (ready) CurioPicksStore.diceMatches(filter) else 0 }
    val loosen = remember(filter, matches, ready) { if (ready && matches == 0) CurioPicksStore.diceLoosen(filter) else null }
    val genres = remember(saved, ready) { if (ready) CurioPicksStore.diceGenres() else emptyList() }
    val hand = remember(filter, saved, ready, state) { if (ready) CurioPicksStore.diceSample(filter, HAND) else emptyList() }

    fun roll() {
        if (rolling) return
        val covers = CurioPicksStore.diceSample(filter, 40).shuffled().take(REEL)
        if (covers.isEmpty()) return
        at = 0
        reel = covers
        scope.launch {
            try {
                list.animateScrollToItem(0)
                covers.indices.forEach { index ->
                    at = index
                    side = side % 6 + 1
                    // Slower towards the end, as a die is.
                    delay(70L + index * 14L)
                }
                rolls.next()
            } finally {
                reel = emptyList()
            }
        }
    }
    PlatformBackHandler(enabled = ready && !rolling && rolls.current == null && rolls.canGoBack, onBack = rolls::back)

    NuvioScreen(modifier = Modifier.fillMaxSize(), listState = list, titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = stringResource(Res.string.curio_dice_title), onBack = onBack) }
        if (!ready) {
            item(key = "empty") { Note(stringResource(Res.string.curio_dice_empty)) }
            return@NuvioScreen
        }
        val pick = rolls.current
        when {
            rolling -> item(key = "rolling") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DiceHand(List(minOf(HAND, reel.size)) { reel[(at + it) % reel.size] }, side, color, rolling = true)
                    Note(stringResource(Res.string.curio_dice_rolling), Modifier.fillMaxWidth(), TextAlign.Center)
                }
            }
            pick != null -> item(key = "pick") {
                Result(
                    pick = pick,
                    onOpen = { CurioPicksStore.reportOpened(it.key); onOpen(it.toPreview()) },
                    onAgain = ::roll,
                    onChange = rolls::putAway,
                    onNotForMe = {
                        CurioStateRepository.rate(profileId, it.key, CurioRating.NotForMe)
                        rolls.dropCurrent()
                        roll()
                    },
                )
            }
            rolls.step != CurioDiceStep.Ready -> {
                item(key = "question") {
                    DiceQuestion(rolls.step, filter, countOf = { CurioPicksStore.diceMatches(it) }, onAnswer = rolls::answerStep)
                }
                item(key = "now") { RollNow(hand, matches, onBack = if (rolls.canGoBack) rolls::back else null, onRoll = ::roll) }
            }
            else -> item(key = "ready") {
                DiceReady(
                    filter = filter, hand = hand, matches = matches, loosen = loosen, genres = genres, side = side, color = color,
                    onStep = rolls::change, onAnswer = rolls::answer, onRoll = ::roll,
                )
            }
        }
        if (rolls.usedUp && !rolling) item(key = "used_up") { Note(stringResource(Res.string.curio_dice_used_up)) }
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
/** Covers in the hand behind the die. */
private const val HAND = 5

private class DiceOption(val label: StringResource, val icon: ImageVector, val color: Color, val filter: CurioDiceFilter, val chosen: Boolean)

private fun optionsOf(step: CurioDiceStep, filter: CurioDiceFilter): List<DiceOption> = when (step) {
    CurioDiceStep.Type -> listOf(
        DiceOption(Res.string.curio_type_movies, Icons.Default.Movie, CurioMoodId.Quick.color, filter.copy(kind = CurioTitleKind.Movie, anime = false), filter.kind == CurioTitleKind.Movie && !filter.anime),
        DiceOption(Res.string.curio_type_series, Icons.Default.Tv, CurioMoodId.Moving.color, filter.copy(kind = CurioTitleKind.Series, anime = false), filter.kind == CurioTitleKind.Series && !filter.anime),
        DiceOption(Res.string.curio_type_anime, Icons.Default.AutoAwesome, CurioMoodId.Romantic.color, filter.copy(kind = null, anime = true), filter.anime),
        DiceOption(Res.string.curio_dice_type_any, Icons.Default.Casino, CurioMoodId.MindBending.color, filter.copy(kind = null, anime = false), filter.kind == null && !filter.anime),
    )
    CurioDiceStep.Mood -> CurioMoodId.entries.drop(1).map { mood -> DiceOption(mood.label, mood.icon, mood.color, filter.copy(mood = mood), filter.mood == mood) } +
        DiceOption(Res.string.curio_dice_mood_any, Icons.Default.Casino, CurioMoodId.ForYou.color, filter.copy(mood = null), filter.mood == null)
    else -> listOf(
        DiceOption(CurioDiceLength.Under90.label, Icons.Default.Bolt, CurioMoodId.FeelGood.color, filter.copy(length = CurioDiceLength.Under90), filter.length == CurioDiceLength.Under90),
        DiceOption(CurioDiceLength.From90To120.label, Icons.Default.Timer, CurioMoodId.Cozy.color, filter.copy(length = CurioDiceLength.From90To120), filter.length == CurioDiceLength.From90To120),
        DiceOption(CurioDiceLength.Over120.label, Icons.Default.NightsStay, CurioMoodId.MindBending.color, filter.copy(length = CurioDiceLength.Over120), filter.length == CurioDiceLength.Over120),
        DiceOption(Res.string.curio_dice_length_any, Icons.Default.Casino, CurioMoodId.ForYou.color, filter.copy(length = null), filter.length == null),
    )
}

/** One question with its answers as tiles. Tapping one goes on to the next. */
@Composable
internal fun DiceQuestion(step: CurioDiceStep, filter: CurioDiceFilter, countOf: (CurioDiceFilter) -> Int, onAnswer: (CurioDiceFilter) -> Unit) {
    val options = remember(step, filter) { optionsOf(step, filter) }
    val counts = remember(step, filter, countOf) { options.map { countOf(it.filter) } }
    val steps = CurioDiceStep.entries.size - 1
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(steps) { index ->
                Meter(if (index <= step.ordinal) 1f else 0f, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
        val question = stringResource(
            when (step) {
                CurioDiceStep.Type -> Res.string.curio_dice_q_type
                CurioDiceStep.Mood -> Res.string.curio_dice_q_mood
                else -> Res.string.curio_dice_q_length
            },
        )
        if (LocalTicketLook.current) TicketTitle(question, 34.sp, maxLines = 3)
        else Text(question, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        TileGrid(options.zip(counts), columns = if (step == CurioDiceStep.Mood) 3 else 2) { (option, count), modifier ->
            ColorTile(
                stringResource(option.label), option.icon, option.color, onClick = { onAnswer(option.filter) }, modifier = modifier,
                selected = option.chosen, enabled = count > 0, detail = stringResource(Res.string.curio_dice_count, count),
            )
        }
    }
}

/** What fits so far, and a way to skip the other questions. */
@Composable
private fun RollNow(hand: List<CurioPick>, matches: Int, onBack: (() -> Unit)?, onRoll: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
            hand.take(4).forEach { Cover(it, Modifier.size(width = 34.dp, height = 51.dp)) }
        }
        Note(stringResource(Res.string.curio_dice_count, matches), Modifier.weight(1f))
        if (onBack != null) TextButton(onClick = onBack) { Text(stringResource(Res.string.curio_dice_back)) }
        OutlinedButton(onClick = onRoll, enabled = matches > 0) { Text(stringResource(Res.string.curio_dice_now)) }
    }
}

/** The answers in one place, with the die on top. */
@Composable
internal fun DiceReady(
    filter: CurioDiceFilter,
    hand: List<CurioPick>,
    matches: Int,
    loosen: CurioDiceLoosen?,
    genres: List<String>,
    side: Int,
    color: Color,
    onStep: (CurioDiceStep) -> Unit,
    onAnswer: (CurioDiceFilter) -> Unit,
    onRoll: () -> Unit,
) {
    var more by rememberSaveable { mutableStateOf(filter.genre != null || filter.era != null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DiceHand(hand, side, color, rolling = false)
        Button(
            onClick = onRoll, enabled = matches > 0, modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = color.inkOn),
        ) { Text(stringResource(Res.string.curio_dice_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note(
                if (matches == 0) stringResource(Res.string.curio_dice_none) else stringResource(Res.string.curio_dice_matches, matches),
                Modifier.weight(1f),
            )
            if (filter != AnyDiceFilter) TextButton(onClick = { onAnswer(AnyDiceFilter) }) { Text(stringResource(Res.string.curio_dice_reset)) }
        }
        if (loosen != null) {
            val field = stringResource(diceFieldLabel(loosen.field))
            OutlinedButton(onClick = { onAnswer(filter.without(loosen.field)) }) {
                Text(stringResource(Res.string.curio_dice_loosen, field, loosen.matchesIfLoosened))
            }
        }
        val type = when {
            filter.anime -> Res.string.curio_type_anime
            filter.kind == CurioTitleKind.Movie -> Res.string.curio_type_movies
            filter.kind == CurioTitleKind.Series -> Res.string.curio_type_series
            else -> Res.string.curio_dice_type_any
        }
        AnswerRow(Res.string.curio_dice_row_type, stringResource(type)) { onStep(CurioDiceStep.Type) }
        AnswerRow(Res.string.curio_dice_row_mood, stringResource(filter.mood?.label ?: Res.string.curio_dice_mood_any)) { onStep(CurioDiceStep.Mood) }
        AnswerRow(Res.string.curio_dice_row_length, stringResource(filter.length?.label ?: Res.string.curio_dice_length_any)) { onStep(CurioDiceStep.Length) }
        if (!more) {
            TextButton(onClick = { more = true }) { Text(stringResource(Res.string.curio_dice_more)) }
            return@Column
        }
        Question(Res.string.curio_dice_q_genre) {
            choice(Res.string.curio_dice_any, filter.genre == null) { onAnswer(filter.copy(genre = null)) }
            items(genres, key = { it }) { genre -> Chip(genre, selected = filter.genre == genre, onClick = { onAnswer(filter.copy(genre = genre)) }) }
        }
        Question(Res.string.curio_dice_q_era) {
            choice(Res.string.curio_dice_any, filter.era == null) { onAnswer(filter.copy(era = null)) }
            CurioDiceEra.entries.forEach { era -> choice(era.label, filter.era == era) { onAnswer(filter.copy(era = era)) } }
        }
    }
}

@Composable
private fun AnswerRow(name: StringResource, answer: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (LocalTicketLook.current) 4.dp else 14.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(80.dp))
        Text(answer, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LazyListScope.choice(label: StringResource, selected: Boolean, onClick: () -> Unit) =
    item(key = label.key) { Chip(stringResource(label), selected = selected, onClick = onClick) }

@Composable
private fun Question(title: StringResource, choices: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = choices)
    }
}

@Composable
private fun Result(pick: CurioPick, onOpen: (CurioPick) -> Unit, onAgain: () -> Unit, onChange: () -> Unit, onNotForMe: (CurioPick) -> Unit) {
    NuvioSurfaceCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Crossfade(pick, animationSpec = tween(350)) { cover ->
                Box(Modifier.clickable { onOpen(cover) }) { Cover(cover, Modifier.size(width = 180.dp, height = 270.dp)) }
            }
            if (LocalTicketLook.current) TicketTitle(pick.title, 36.sp, maxLines = 3) else Text(pick.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(pick.facts(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Pill(pick.reason, MaterialTheme.colorScheme.primary)
            pick.overview?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            }
            NuvioPrimaryButton(text = stringResource(Res.string.curio_dice_open), onClick = { onOpen(pick) })
            OutlinedButton(onClick = onAgain, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.curio_dice_again)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onChange) { Text(stringResource(Res.string.curio_dice_change)) }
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
