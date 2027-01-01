package com.nuvio.app.features.home.sagas

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Ways from the page of a film or show to its sagas. */
internal class SagaLinks(val onOpen: (sagaId: String) -> Unit, val onMake: (title: String) -> Unit)

internal val LocalSagaLinks = staticCompositionLocalOf<SagaLinks?> { null }

/** A film or show the way sagas know it; null for other kinds, like channels. */
internal fun sagaStopOf(name: String, type: String, releaseInfo: String?): Pair<String, Boolean>? {
    val isShow = when (type.trim().lowercase()) {
        "movie", "film" -> false
        "series", "show", "tv", "anime" -> true
        else -> return null
    }
    val year = Regex("""(?:19|20)\d{2}""").find(releaseInfo.orEmpty())?.value
    return name.trim().takeIf { it.isNotEmpty() }?.let { (if (year == null) it else "$it ($year)") to isShow }
}

/** The ones of [sagas] a title is part of, found by its [id] or by name and year. */
internal fun sagasWith(sagas: List<Saga>, answers: Map<String, SagaAnswer>, id: String, name: String, isShow: Boolean, year: Int?): List<Saga> {
    val wanted = plainTitle(name)
    return sagas.filter { saga ->
        saga.orders.any { order ->
            order.stops.any { stop ->
                answers[stop.titleKey]?.title?.id == id || (
                    stop.isShow == isShow && year != null && kotlin.math.abs(stop.year - year) <= 1 &&
                        wanted.isNotEmpty() && stop.names.any { plainTitle(it) == wanted }
                    )
            }
        }
    }
}

/** Opens the sagas [meta] is part of, or makes one from it. Only while sagas are on Home, where a new one goes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SagaDetailButtons(meta: MetaDetails) {
    val links = LocalSagaLinks.current ?: return
    val settings by LiveTvPreferences.settings.collectAsStateWithLifecycle()
    if (!settings.sagasRow) return
    val (title, isShow) = remember(meta.name, meta.type, meta.releaseInfo) { sagaStopOf(meta.name, meta.type, meta.releaseInfo) } ?: return
    LaunchedEffect(Unit) { SagaTitles.load() }
    val answers by SagaTitles.answers.collectAsStateWithLifecycle()
    val mine = rememberMySagas() ?: return
    val own = remember(mine, answers, title, meta.id) { sagasWith(mine, answers, meta.id, meta.name, isShow, yearIn(title)) }
    val deleted by MySagas.deleted.collectAsStateWithLifecycle()
    val builtIn = remember(answers, title, meta.id, deleted) { sagasWith(builtInSagas(deleted), answers, meta.id, meta.name, isShow, yearIn(title)) }
    FlowRow(
        modifier = Modifier.padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        (own + builtIn).forEach { saga ->
            SagaButton(Icons.Rounded.Timeline, stringResource(Res.string.sagas_detail_open, saga.name)) { links.onOpen(saga.id) }
        }
        if (own.isEmpty()) SagaButton(Icons.Rounded.Add, stringResource(Res.string.sagas_detail_make)) { links.onMake(title) }
    }
}

private fun yearIn(title: String): Int? = Regex("""\((\d{4})\)$""").find(title)?.groupValues?.get(1)?.toInt()

@Composable
private fun SagaButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    if (LocalTicketLook.current) {
        val colors = MaterialTheme.nuvio.colors
        Row(
            Modifier.height(48.dp).clip(RoundedCornerShape(4.dp)).border(1.5.dp, colors.accent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = colors.accent)
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    OutlinedButton(onClick = onClick) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
