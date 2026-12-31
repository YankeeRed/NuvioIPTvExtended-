package com.nuvio.app.features.curio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioBottomSheetActionRow
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicksStore
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import kotlin.math.abs
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val CurioType.label: StringResource
    get() = when (this) {
        CurioType.All -> Res.string.curio_type_all
        CurioType.Movies -> Res.string.curio_type_movies
        CurioType.Series -> Res.string.curio_type_series
        CurioType.Documentary -> Res.string.curio_type_documentary
        CurioType.Anime -> Res.string.curio_type_anime
    }

internal val CurioMoodId.label: StringResource
    get() = when (this) {
        CurioMoodId.ForYou -> Res.string.curio_mood_for_you
        CurioMoodId.FeelGood -> Res.string.curio_mood_feel_good
        CurioMoodId.Cozy -> Res.string.curio_mood_cozy
        CurioMoodId.Funny -> Res.string.curio_mood_funny
        CurioMoodId.Romantic -> Res.string.curio_mood_romantic
        CurioMoodId.Moving -> Res.string.curio_mood_moving
        CurioMoodId.Scary -> Res.string.curio_mood_scary
        CurioMoodId.Thriller -> Res.string.curio_mood_thriller
        CurioMoodId.Gritty -> Res.string.curio_mood_gritty
        CurioMoodId.MindBending -> Res.string.curio_mood_mind_bending
        CurioMoodId.Strange -> Res.string.curio_mood_strange
        CurioMoodId.HiddenGems -> Res.string.curio_mood_hidden_gems
        CurioMoodId.Family -> Res.string.curio_mood_family
        CurioMoodId.International -> Res.string.curio_mood_international
        CurioMoodId.Quick -> Res.string.curio_mood_quick
    }

/** The active profile and what it told Curio, kept up to date. */
@Composable
internal fun rememberCurioState(): Pair<Int, CurioStoredState> {
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val profileId = remember(profiles) { ProfileRepository.activeProfileId }
    val revision by CurioStateRepository.revision.collectAsStateWithLifecycle()
    return remember(profileId, revision) { profileId to CurioStateRepository.current(profileId) }
}

/** The Curio rows switched on for Home. The engine only starts when there are any. */
@Composable
internal fun rememberCurioHomeRows(): List<CurioHomeRow> {
    val (profileId, state) = rememberCurioState()
    if (state.homeRows.isEmpty()) return emptyList()
    val picks by CurioPicksStore.picks.collectAsStateWithLifecycle(initialValue = CurioPicksStore.picksNow)
    return remember(picks, state.homeRows, profileId) {
        picks?.takeIf { it.profileId == profileId }?.homeRows(state.homeRows).orEmpty()
    }
}

@Composable
internal fun CurioHomeRowSection(
    row: CurioHomeRow,
    sectionPadding: Dp,
    onOpen: ((MetaPreview) -> Unit)?,
    onLongPress: ((MetaPreview) -> Unit)?,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = stringResource(row.type.label)
    NuvioShelfSection(
        title = if (row.type.hasMoods) stringResource(Res.string.curio_home_row, stringResource(row.mood.label), type) else stringResource(Res.string.curio_home_row_plain, type),
        entries = row.picks,
        modifier = modifier,
        headerHorizontalPadding = sectionPadding,
        rowContentPadding = PaddingValues(horizontal = sectionPadding),
        onViewAllClick = onSeeAll,
        key = { it.key },
    ) { pick ->
        val preview = remember(pick) { pick.toPreview() }
        NuvioPosterCard(
            title = pick.title,
            imageUrl = pick.poster,
            onClick = onOpen?.let { open -> { CurioPicksStore.reportOpened(pick.key); open(preview) } },
            onLongClick = onLongPress?.let { press -> { press(preview) } },
        )
    }
}

/** The three answers, and a way to take one back. */
@Composable
internal fun CurioRatingChoices(current: CurioRating?, onRate: (CurioRating) -> Unit) {
    listOf(
        Triple(CurioRating.Loved, Res.string.curio_love, Icons.Default.Favorite),
        Triple(CurioRating.Liked, Res.string.curio_like, Icons.Default.ThumbUp),
        Triple(CurioRating.NotForMe, Res.string.curio_not_for_me, Icons.Default.Block),
    ).forEach { (rating, label, icon) ->
        NuvioBottomSheetActionRow(title = stringResource(label), icon = icon, selected = current == rating, onClick = { onRate(rating) })
    }
    if (current != null) {
        NuvioBottomSheetActionRow(title = stringResource(Res.string.curio_rating_clear), icon = Icons.Default.Close, onClick = { onRate(CurioRating.Cleared) })
    }
}

/** Rating one title, and with [pick] also why it was picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CurioRatingSheet(target: CurioRatingTarget, pick: CurioPick? = null, onDone: () -> Unit) {
    val revision by CurioStateRepository.revision.collectAsStateWithLifecycle()
    val current = remember(target, revision) { CurioStateRepository.current(target.profileId).ratingOf(target.key) }
    val saved = stringResource(Res.string.curio_rated)
    val hidden = stringResource(Res.string.curio_hidden)
    NuvioModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val name = if (target.season != null) stringResource(Res.string.curio_ask_season, target.title, target.season) else target.title
                if (LocalTicketLook.current) TicketTitle(name, 31.sp, maxLines = 3) else Text(
                    name,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Note(stringResource(if (target.promptKey != null) Res.string.curio_ask else Res.string.curio_rate_hint))
                if (pick != null) WhyThis(pick)
            }
            CurioRatingChoices(current) { rating ->
                // Whoever rates uses Curio: the engine passes the rating on, to the picks and to Trakt.
                CurioPicksStore.start()
                CurioStateRepository.rate(target.profileId, target.key, rating)
                NuvioToastController.show(if (rating == CurioRating.NotForMe) hidden else saved)
                onDone()
            }
        }
    }
}

@Composable
private fun WhyThis(pick: CurioPick) {
    Text(stringResource(Res.string.curio_why), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
    Note(pick.reason)
    pick.scoreParts.forEach { part ->
        val color = if (part.value < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(part.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(
                stringResource(if (part.value < 0) Res.string.curio_why_against else Res.string.curio_why_for),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Meter(abs(part.value), color)
    }
}

@Composable
internal fun Meter(share: Float, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(modifier.fillMaxWidth().height(6.dp).clip(shape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().clip(shape).background(color))
    }
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, modifier = modifier, textAlign = align, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Shows the question the player left behind, once [playerGone], and the rating asked for from a poster. */
@Composable
internal fun CurioAskHost(playerGone: Boolean, activeProfileId: Int?) {
    val target = CurioAsk.pending.collectAsStateWithLifecycle().value ?: return
    if (!playerGone || activeProfileId == null) return
    if (target.profileId != activeProfileId) {
        LaunchedEffect(target) { CurioAsk.drop(target) }
        return
    }
    val ready = produceState(target.promptKey == null, target) {
        // The page behind it comes first.
        delay(600)
        value = true
    }.value
    if (ready) CurioRatingSheet(target) { CurioAsk.done(target) }
}
