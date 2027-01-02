package com.nuvio.app.features.home.sagas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.core.ui.Chip
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.insights.TitleFactsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.TitleLookup
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val MAX_SUGGESTIONS = 5
private val draftJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private val SagaAiProblem.text: StringResource
    get() = when (this) {
        SagaAiProblem.Key -> Res.string.sagas_ai_problem_key
        SagaAiProblem.Limit -> Res.string.sagas_ai_problem_limit
        SagaAiProblem.Busy -> Res.string.sagas_ai_problem_busy
        SagaAiProblem.Unreachable -> Res.string.sagas_ai_problem_unreachable
        SagaAiProblem.Answer -> Res.string.sagas_ai_problem_answer
        SagaAiProblem.NoSuchSaga -> Res.string.sagas_ai_problem_unknown
    }

/** Makes a saga ([sagaId] empty) or changes one the user made. With [from], Gemini is asked for that title at once. */
@Composable
internal fun SagaEditScreen(sagaId: String, from: String = "", onBack: () -> Unit, onSaved: (sagaId: String) -> Unit) {
    val scope = rememberCoroutineScope()
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val profileId = profiles.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    LaunchedEffect(profileId) { SagaAi.ensureLoaded(); MySagas.open(profileId) }
    val mine by MySagas.sagas.collectAsStateWithLifecycle()
    val aiKey by SagaAi.key.collectAsStateWithLifecycle()
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val original = mine?.firstOrNull { it.id == sagaId && sagaId.isNotEmpty() }

    // Kept as text, so turning the phone doesn't lose it.
    var written by rememberSaveable { mutableStateOf<String?>(null) }
    val draft = remember(written) { written?.let { runCatching { draftJson.decodeFromString<MySaga>(it) }.getOrNull() } }
    fun change(saga: MySaga) { written = draftJson.encodeToString(saga) }
    LaunchedEffect(mine, sagaId) {
        if (sagaId.isEmpty() || written != null || mine == null) return@LaunchedEffect
        if (original == null) onBack() else change(original)
    }

    val asked by SagaAsking.question.collectAsStateWithLifecycle()
    // Not one for another title than this page was opened for.
    val question = asked?.takeIf { it.profileId == profileId && it.sagaId == sagaId && (from.isEmpty() || it.from == from) }
    val asking = question?.running == true
    val problem = question?.problem
    val problemDetail = question?.detail

    // A question that went on while this page was closed is picked up again.
    var name by rememberSaveable { mutableStateOf(from.ifEmpty { question?.title.orEmpty() }) }
    // The suggestion that was tapped: its name needs no more suggestions.
    var picked by rememberSaveable { mutableStateOf(from.ifEmpty { question?.title.orEmpty() }) }
    var wish by rememberSaveable { mutableStateOf("") }
    var changingKey by rememberSaveable { mutableStateOf(false) }
    var orderIndex by rememberSaveable { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var splitting by remember { mutableStateOf<SagaStop?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var startingOver by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var showsLog by remember { mutableStateOf(false) }

    val changed = draft != null && draft != original
    fun leave() { if (changed) leaving = true else onBack() }
    PlatformBackHandler(enabled = changed) { leaving = true }

    fun ask(title: String) { if (!asking) SagaAsking.start(profileId, sagaId, title, draft?.wish ?: wish, from, draft?.stops.orEmpty()) }
    var begun by rememberSaveable { mutableStateOf(false) }
    // A new saga that wasn't saved is gone on with, before anything is asked again.
    var restored by remember { mutableStateOf(sagaId.isNotEmpty()) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(profileId) {
        if (sagaId.isNotEmpty()) return@LaunchedEffect
        if (written == null && question == null) {
            MySagas.draft(profileId).goesOnFor(from)?.takeIf { written == null }?.let {
                begun = true
                change(it)
                NuvioToastController.show(getString(Res.string.sagas_draft_back))
            }
        }
        restored = true
    }
    LaunchedEffect(draft, restored) {
        if (sagaId.isNotEmpty() || !restored || draft == null) return@LaunchedEffect
        delay(400)
        if (!finished) MySagas.keepDraft(profileId, SagaDraft(from, draft))
    }
    LaunchedEffect(restored) {
        if (!restored || from.isEmpty() || begun) return@LaunchedEffect
        begun = true
        SagaAi.ensureLoaded()
        // Without a key the page asks for one first.
        if (question == null && SagaAi.key.value != null) ask(from)
    }
    LaunchedEffect(problem) { if (problem == SagaAiProblem.Key) changingKey = true }
    val answer = question?.answer
    LaunchedEffect(answer, draft == null) {
        if (answer == null || (draft == null && sagaId.isNotEmpty())) return@LaunchedEffect
        orderIndex = 0
        if (draft == null) {
            change(answer.copy(id = newId(), name = answer.name.ifBlank { question?.title.orEmpty().trim() }, color = SagaColors.random(), wish = question?.wish.orEmpty()))
            SagaAsking.clear()
            return@LaunchedEffect
        }
        // The list as it is now: it may have been changed meanwhile.
        // What nobody has was most likely made up, so only a new answer can bring it back.
        val unknown = draft.stops.filter { stop -> answers[stop.titleKey]?.let { it.title == null } == true }
        val new = draft.without(unknown).copy(removed = draft.removed).orderedLike(answer)
        fun titles(saga: MySaga) = saga.stops.map { it.titleKey }.toSet().size
        val added = titles(new) - titles(draft)
        val message = when {
            added > 0 -> getString(Res.string.sagas_update_added, added)
            new.orders != draft.orders -> getString(Res.string.sagas_update_sorted)
            else -> getString(Res.string.sagas_update_none)
        }
        change(new)
        SagaAsking.clear()
        NuvioToastController.show(message)
    }

    val stops = remember(draft) { draft?.stops.orEmpty() }
    LaunchedEffect(stops.map { it.titleKey }.toSet()) {
        if (stops.isEmpty()) return@LaunchedEffect
        looking = true
        SagaTitles.find(stops)
        looking = false
    }
    // Two names can turn out to be the same title.
    LaunchedEffect(draft, answers, looking) {
        if (draft == null || looking || draft.stops.isEmpty()) return@LaunchedEffect
        val clean = draft.withoutSameTitles { answers[it.titleKey]?.title }
        if (clean.stops.size < draft.stops.size) change(clean)
    }
    fun notFound(stop: SagaStop) = answers[stop.titleKey]?.let { it.title == null } == true

    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true) {
        stickyHeader {
            NuvioScreenHeader(title = stringResource(if (sagaId.isEmpty()) Res.string.sagas_create else Res.string.sagas_edit), onBack = ::leave)
        }
        if (draft == null) {
            if (sagaId.isNotEmpty()) return@NuvioScreen
            item(key = "name") {
                NuvioSurfaceCard {
                    Note(stringResource(Res.string.sagas_create_intro))
                    Spacer(Modifier.height(12.dp))
                    NuvioInputField(value = name, onValueChange = { name = it }, placeholder = stringResource(Res.string.sagas_create_name))
                    if (!asking && name != picked) {
                        val suggestions = rememberTitleSearch(name)
                        if (suggestions.searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                        suggestions.found.orEmpty().take(MAX_SUGGESTIONS).forEach { (stop, title) ->
                            FoundTitle(stop, title, onClick = { picked = stop.name; name = stop.name })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    NuvioInputField(value = wish, onValueChange = { wish = it }, placeholder = stringResource(Res.string.sagas_create_wish))
                }
            }
            if (aiKey == null || changingKey) {
                item(key = "key") { KeyCard(hasKey = aiKey != null, onDone = { changingKey = false; if (!asking) SagaAsking.clear() }) }
            }
            item(key = "go") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (asking) {
                        Asking(onCancel = SagaAsking::clear)
                    } else {
                        NuvioPrimaryButton(
                            text = stringResource(Res.string.sagas_create_go),
                            enabled = aiKey != null && name.isNotBlank(),
                            onClick = { ask(name) },
                        )
                        OutlinedButton(
                            enabled = name.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { change(MySaga(id = newId(), name = name.trim(), color = SagaColors.random())) },
                        ) { Text(stringResource(Res.string.sagas_create_by_hand)) }
                    }
                    problem?.let { Text(stringResource(it.text), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    problemDetail?.takeIf { problem != null }?.let { Note(stringResource(Res.string.sagas_ai_problem_detail, it)) }
                    Note(stringResource(Res.string.sagas_ai_privacy))
                    if (aiKey != null && !changingKey) {
                        TextButton(onClick = { changingKey = true }) { Text(stringResource(Res.string.sagas_ai_key_change)) }
                    }
                    TextButton(onClick = { showsLog = true }) { Text(stringResource(Res.string.sagas_log)) }
                }
            }
            return@NuvioScreen
        }

        item(key = "about") {
            NuvioSurfaceCard {
                NuvioInputField(value = draft.name, onValueChange = { change(draft.copy(name = it, short = "")) }, placeholder = stringResource(Res.string.sagas_create_name))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SagaColors.forEach { color ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(color))
                                .border(3.dp, if (color == draft.color) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                                .clickable { change(draft.copy(color = color)) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Note(stringResource(if (looking) Res.string.sagas_looking else Res.string.sagas_check_note))
                if (!looking && stops.any { it.isShow }) Note(stringResource(Res.string.sagas_part_hint))
                val missing = stops.filter(::notFound)
                if (!looking && missing.isNotEmpty()) {
                    TextButton(onClick = { change(draft.without(missing)) }) { Text(stringResource(Res.string.sagas_remove_missing, missing.size)) }
                }
            }
        }
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NuvioPrimaryButton(
                    text = stringResource(Res.string.action_save),
                    enabled = draft.name.isNotBlank() && stops.isNotEmpty() && !asking,
                    onClick = {
                        scope.launch {
                            val saved = draft.tidied()
                            try {
                                MySagas.save(saved)
                                finished = true
                                if (sagaId.isEmpty()) MySagas.keepDraft(profileId, null)
                                onSaved(saved.id)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                NuvioToastController.show(getString(Res.string.sagas_save_failed))
                            }
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.sagas_add_title)) }
                    if (sagaId.isEmpty() && draft.isOrdered) {
                        // One question lists and orders it all. Another one is only of use for a new start.
                        if (!asking) OutlinedButton(onClick = { startingOver = true }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.sagas_start_over)) }
                    } else if (!asking) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = draft.name.isNotBlank(),
                            onClick = { if (aiKey == null) changingKey = true else ask(draft.name) },
                        ) { Text(stringResource(Res.string.sagas_update)) }
                    }
                }
                if (asking) Asking(onCancel = SagaAsking::clear)
                problem?.let { Text(stringResource(it.text), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                TextButton(onClick = { showsLog = true }) { Text(stringResource(Res.string.sagas_log)) }
            }
        }
        if (changingKey) item(key = "key") { KeyCard(hasKey = aiKey != null, onDone = { changingKey = false; if (!asking) SagaAsking.clear() }) }
        val index = orderIndex.coerceIn(0, draft.orders.lastIndex.coerceAtLeast(0))
        if (draft.orders.size > 1) {
            item(key = "orders") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.orders.forEachIndexed { i, order -> Chip(label = order.name, selected = i == index, onClick = { orderIndex = i }) }
                }
            }
        }
        val parts = draft.orders.getOrNull(index)?.parts.orEmpty()
        val line = parts.flatMap { it.stops }.mapNotNull(::sagaStopOrNull)
        itemsIndexed(parts, key = { i, _ -> "part:$index:$i" }) { partIndex, part ->
            NuvioSurfaceCard {
                Text(
                    part.name.ifBlank { draft.name }, color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                part.stops.forEachIndexed { i, written ->
                    val stop = sagaStopOrNull(written) ?: return@forEachIndexed
                    EditRow(
                        stop, seasonsText(stop)?.let { "$it · ${stop.name}" } ?: placedName(stop, line) ?: stop.name, answers[stop.titleKey]?.title, notFound(stop),
                        canGoUp = i > 0 || partIndex > 0,
                        canGoDown = i < part.stops.lastIndex || partIndex < parts.lastIndex,
                        onMove = { by -> change(draft.moved(index, partIndex, i, by)) },
                        onRemove = { change(draft.without(listOf(stop))) },
                        onEpisodes = if (stop.isShow) { { splitting = stop } } else null,
                    )
                }
            }
        }
        if (original != null) {
            item(key = "delete") {
                OutlinedButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.sagas_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showsLog) SagaLogDialog(profileId, onDismiss = { showsLog = false })
    splitting?.let { stop ->
        EpisodesDialog(
            stop = stop,
            onDone = { episodes ->
                splitting = null
                draft?.let { change(it.withEpisodes(stop, episodes)) }
            },
            onDismiss = { splitting = null },
            listed = stops.mapNotNull { answers[it.titleKey]?.title?.ref }.toSet(),
            onSpecial = { special, title ->
                scope.launch {
                    SagaTitles.know(special, title)
                    // As it is by now: another one may have been added meanwhile.
                    written?.let { draftJson.decodeFromString<MySaga>(it) }?.let { change(it.plusBehind(stop, special)) }
                }
            },
        )
    }
    if (adding && draft != null) {
        AddTitleDialog(
            onAdd = { stop, title ->
                adding = false
                scope.launch {
                    SagaTitles.know(stop, title)
                    change(draft.plus(stop))
                }
            },
            onDismiss = { adding = false },
        )
    }
    NuvioStatusModal(
        title = stringResource(Res.string.sagas_leave),
        message = stringResource(Res.string.sagas_leave_message),
        isVisible = leaving,
        destructive = true,
        confirmText = stringResource(Res.string.sagas_leave_confirm),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            leaving = false
            finished = true
            scope.launch {
                if (sagaId.isEmpty()) MySagas.keepDraft(profileId, null)
                onBack()
            }
        },
        onDismiss = { leaving = false },
    )
    NuvioStatusModal(
        title = stringResource(Res.string.sagas_start_over),
        message = stringResource(Res.string.sagas_start_over_message),
        isVisible = startingOver,
        destructive = true,
        confirmText = stringResource(Res.string.sagas_start_over),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            startingOver = false
            SagaAsking.clear()
            draft?.let { name = it.name; picked = it.name; wish = it.wish }
            written = null
            scope.launch { MySagas.keepDraft(profileId, null) }
        },
        onDismiss = { startingOver = false },
    )
    NuvioStatusModal(
        title = stringResource(Res.string.sagas_delete),
        message = stringResource(Res.string.sagas_delete_message),
        isVisible = deleting,
        destructive = true,
        confirmText = stringResource(Res.string.sagas_delete),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            deleting = false
            scope.launch {
                runCatching { MySagas.remove(sagaId) }.onFailure { if (it is CancellationException) throw it }
                onBack()
            }
        },
        onDismiss = { deleting = false },
    )
}

private fun newId() = "mine_" + Random.nextLong().toULong().toString(16)

@Composable
private fun Note(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

@Composable
private fun Asking(onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Note(stringResource(Res.string.sagas_ai_asking))
        TextButton(onClick = onCancel) { Text(stringResource(Res.string.action_cancel)) }
    }
}

@Composable
internal fun KeyCard(hasKey: Boolean, onDone: () -> Unit) {
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    NuvioSurfaceCard {
        Text(
            stringResource(Res.string.sagas_ai_key), color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        )
        Note(stringResource(Res.string.sagas_ai_key_desc))
        TextButton(onClick = { runCatching { links.openUri(SagaAi.KEY_PAGE) } }) { Text(stringResource(Res.string.sagas_ai_key_get)) }
        NuvioInputField(value = entered, onValueChange = { entered = it; refused = false }, placeholder = stringResource(Res.string.sagas_ai_key_enter))
        if (refused) Text(stringResource(Res.string.sagas_ai_problem_key), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                enabled = entered.isNotBlank() && !checking,
                onClick = {
                    checking = true
                    refused = false
                    val key = entered
                    scope.launch {
                        val problem = SagaAi.check(key)
                        checking = false
                        if (problem == SagaAiProblem.Key) {
                            refused = true
                            return@launch
                        }
                        val message = getString(
                            when (problem) {
                                null -> Res.string.sagas_ai_key_works
                                SagaAiProblem.Limit -> Res.string.sagas_ai_key_limit
                                else -> Res.string.sagas_ai_key_unchecked
                            },
                        )
                        SagaAi.saveKey(key)
                        NuvioToastController.show(message)
                        onDone()
                    }
                },
            ) { Text(stringResource(if (checking) Res.string.sagas_ai_key_checking else Res.string.action_save)) }
            if (hasKey) {
                TextButton(onClick = { SagaAi.saveKey(null); onDone() }) { Text(stringResource(Res.string.sagas_ai_key_forget)) }
                TextButton(onClick = onDone) { Text(stringResource(Res.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun EditRow(
    stop: SagaStop,
    name: String,
    title: SagaTitle?,
    missing: Boolean,
    canGoUp: Boolean,
    canGoDown: Boolean,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onEpisodes: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = title?.poster, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 36.dp, height = 54.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Column(Modifier.weight(1f).then(if (onEpisodes == null) Modifier else Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onEpisodes)).padding(horizontal = 10.dp)) {
            Text(name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Note(describe(stop, StopStatus(StopState.Ahead), title?.special != null))
            title?.let { foundAs(stop, it) }?.let { Note(stringResource(Res.string.sagas_found_as, it)) }
            if (missing) Text(stringResource(Res.string.sagas_missing), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        IconButton(enabled = canGoUp, onClick = { onMove(-1) }, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.KeyboardArrowUp, stringResource(Res.string.sagas_move_up))
        }
        IconButton(enabled = canGoDown, onClick = { onMove(1) }, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.sagas_move_down))
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) { Icon(Icons.Rounded.Close, stringResource(Res.string.action_remove)) }
    }
}

/** The name [title] has where it was found, when [stop] is called something else. */
internal fun foundAs(stop: SagaStop, title: SagaTitle): String? =
    title.name.takeIf { found -> found.isNotBlank() && stop.names.none { plainTitle(it) == plainTitle(found) } }

private val YEAR = Regex("""(?:19|20)\d{2}""")

/** Null when nothing sensible was typed. An empty [to] means until the end. */
internal fun episodeRange(from: String, to: String): IntRange? {
    val first = from.trim().toIntOrNull() ?: return null
    val last = if (to.isBlank()) SagaStop.LAST_EPISODE else to.trim().toIntOrNull() ?: return null
    return (first..last).takeIf { first >= 1 && last >= first && last <= SagaStop.LAST_EPISODE }
}

/** Which episodes of a show a stop stands for. */
@Composable
internal fun EpisodesDialog(
    stop: SagaStop,
    onDone: (IntRange?) -> Unit,
    onDismiss: () -> Unit,
    /** The [SagaTitle.ref] of everything on the line. */
    listed: Set<String> = emptySet(),
    onSpecial: (SagaStop, SagaTitle) -> Unit = { _, _ -> },
) {
    var from by rememberSaveable { mutableStateOf((stop.episodes?.first ?: 1).toString()) }
    var to by rememberSaveable { mutableStateOf(stop.episodes?.last?.takeIf { it != SagaStop.LAST_EPISODE }?.toString().orEmpty()) }
    val range = episodeRange(from, to)
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val facts by TitleFactsRepository.facts.collectAsStateWithLifecycle()
    val out = answers[stop.titleKey]?.title?.let { facts["${it.type}:${it.id}"] }?.seasons?.filterKeys { it > 0 }?.values?.sumOf { it.size } ?: 0
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.sagas_part_title), message = stringResource(Res.string.sagas_part_message, stop.name)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Note(stringResource(Res.string.sagas_part_first))
                    NuvioInputField(value = from, onValueChange = { from = it }, placeholder = "1", keyboardOptions = numbers)
                }
                Column(Modifier.weight(1f)) {
                    Note(stringResource(Res.string.sagas_part_last))
                    NuvioInputField(value = to, onValueChange = { to = it }, placeholder = stringResource(Res.string.sagas_part_end), keyboardOptions = numbers)
                }
            }
            if (out > 0) Note(stringResource(Res.string.sagas_part_out, out))
            answers[stop.titleKey]?.title?.takeIf { it.type.isEpisodicType() }?.let { Specials(stop, it, listed, onSpecial) }
        }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), onClick = onDismiss)
            if (stop.episodes != null) DialogButton(text = stringResource(Res.string.sagas_part_all), onClick = { onDone(null) })
            DialogButton(
                text = stringResource(Res.string.action_save), style = DialogButtonStyle.Primary, enabled = range != null,
                onClick = { onDone(range?.takeUnless { it.first == 1 && it.last == SagaStop.LAST_EPISODE }) },
            )
        }
    }
}

/** The specials and OVAs of a [show] that aren't on the line, to put there with a tap. */
@Composable
private fun Specials(stop: SagaStop, show: SagaTitle, listed: Set<String>, onSpecial: (SagaStop, SagaTitle) -> Unit) {
    val all by produceState(emptyList<MetaVideo>(), show.id) { value = showDetails(show)?.specials().orEmpty() }
    val left = all.filter { specialRef(show.id, it.episode!!) !in listed }
    if (left.isEmpty()) return
    Text(stringResource(Res.string.sagas_specials), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
        left.forEach { special ->
            val name = special.title.ifBlank { stringResource(Res.string.sagas_special) }
            Text(
                "+ " + listOfNotNull(name, special.releaseYear?.toString()).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                    val new = special.asStop(stop)
                    onSpecial(new, show.withSpecial(special, new.name))
                }.padding(vertical = 9.dp),
            )
        }
    }
}

/** Searches the add-ons and TMDB for a film or show to put on the line. */
@Composable
private fun AddTitleDialog(onAdd: (SagaStop, MetaPreview) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val search = rememberTitleSearch(query)
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.sagas_add_title)) {
        NuvioInputField(value = query, onValueChange = { query = it }, placeholder = stringResource(Res.string.sagas_add_search))
        if (search.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (search.found?.isEmpty() == true) Note(stringResource(Res.string.sagas_add_none))
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            search.found.orEmpty().forEach { (stop, title) -> FoundTitle(stop, title, onClick = { onAdd(stop, title) }) }
        }
    }
}

/** [found] is null until there is an answer. */
private data class TitleSearch(val searching: Boolean = false, val found: List<Pair<SagaStop, MetaPreview>>? = null)

/** Films and shows called [query], shortly after the typing stops. */
@Composable
private fun rememberTitleSearch(query: String): TitleSearch {
    var search by remember { mutableStateOf(TitleSearch()) }
    LaunchedEffect(query) {
        search = TitleSearch()
        if (query.trim().length < 2) return@LaunchedEffect
        delay(600)
        search = TitleSearch(searching = true)
        val titles = try {
            TitleLookup.find(query.trim(), series = null).titles
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        val found = titles.mapNotNull { title ->
            val year = YEAR.find(title.releaseInfo.orEmpty())?.value?.toInt() ?: return@mapNotNull null
            SagaStop(listOf(title.name), year, title.type.isEpisodicType()) to title
        }
        search = TitleSearch(found = found.distinctBy { it.first.key }.take(20))
    }
    return search
}

@Composable
private fun FoundTitle(stop: SagaStop, title: MetaPreview, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = title.poster, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 36.dp, height = 54.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Column(Modifier.weight(1f)) {
            Text(stop.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Note(describe(stop, StopStatus(StopState.Ahead)))
        }
    }
}
