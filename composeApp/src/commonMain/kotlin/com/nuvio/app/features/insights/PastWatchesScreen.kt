package com.nuvio.app.features.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.search.TitleLookup
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.releasedMainSeasonEpisodes
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Marks films, whole shows or single seasons watched that were seen before, somewhere else. */
@Composable
internal fun PastWatchesScreen(onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MetaPreview>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val watched by remember { WatchedRepository.ensureLoaded(); WatchedRepository.uiState }.collectAsStateWithLifecycle()
    val fullShows by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()

    LaunchedEffect(query) {
        val text = query.trim()
        if (text.length < 2) {
            results = null
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(450)
        results = TitleLookup.find(text, series = null).titles
        searching = false
    }

    NuvioScreen(modifier = Modifier.fillMaxSize(), titleAddsStatusBar = true) {
        stickyHeader { NuvioScreenHeader(title = stringResource(Res.string.insights_add_past), onBack = onBack) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(Res.string.past_watches_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NuvioInputField(value = query, onValueChange = { query = it }, placeholder = stringResource(Res.string.past_watches_hint))
            }
        }
        val found = results
        when {
            searching -> item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { NuvioLoadingIndicator() }
            }
            found == null -> Unit
            found.isEmpty() -> item {
                Text(stringResource(Res.string.past_watches_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> items(found, key = { it.stableKey() }) { title ->
                PastWatchCard(
                    title = title,
                    isWatched = WatchingState.isPosterWatched(watchedKeys = watched.watchedKeys, item = title, fullyWatchedSeriesKeys = fullShows),
                )
            }
        }
    }
}

@Composable
private fun PastWatchCard(title: MetaPreview, isWatched: Boolean) {
    val scope = rememberCoroutineScope()
    val isShow = title.type.isEpisodicType()
    val failed = stringResource(Res.string.past_watches_failed)
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf<MetaDetails?>(null) }
    var open by remember { mutableStateOf(false) }

    /** The show's details, needed to know its episodes; says so when they can't be had. */
    suspend fun details(): MetaDetails? =
        show ?: MetaDetailsRepository.fetch(type = title.type, id = title.id)
            ?.takeIf { it.releasedMainSeasonEpisodes(CurrentDateProvider.todayIsoDate()).isNotEmpty() }
            .also { if (it == null) NuvioToastController.show(failed) else show = it }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } finally {
                busy = false
            }
        }
    }

    NuvioSurfaceCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = title.poster,
                contentDescription = null,
                modifier = Modifier.size(width = 56.dp, height = 82.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                title.releaseInfo?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (isShow) {
                    TextButton(enabled = !busy, onClick = { if (open) open = false else run { open = details() != null } }) {
                        Text(stringResource(Res.string.past_watches_seasons))
                    }
                }
            }
            MarkButton(
                isWatched = isWatched,
                addText = stringResource(if (isShow) Res.string.past_watches_whole_show else Res.string.past_watches_add),
                enabled = !busy,
                onClick = { run { if (!isShow || details() != null) WatchingActions.togglePosterWatched(title) } },
            )
        }
        val meta = show
        if (open && meta != null) {
            val seasons = remember(meta) { meta.releasedMainSeasonEpisodes(CurrentDateProvider.todayIsoDate()).groupBy { it.season ?: 1 } }
            seasons.forEach { (season, episodes) ->
                // Read again whenever anything is marked or unmarked.
                val seen = remember(watched, episodes) { episodes.count { WatchedRepository.isWatched(meta.id, meta.type, it.season, it.episode) } }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.past_watches_season, season, seen, episodes.size),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    MarkButton(
                        isWatched = seen == episodes.size,
                        addText = stringResource(Res.string.past_watches_add),
                        enabled = !busy,
                        onClick = { WatchingActions.toggleSeasonWatched(meta, episodes, areCurrentlyWatched = seen == episodes.size) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkButton(isWatched: Boolean, addText: String, enabled: Boolean, onClick: () -> Unit) {
    if (isWatched) {
        OutlinedButton(onClick = onClick, enabled = enabled) { Text(stringResource(Res.string.past_watches_remove)) }
    } else {
        Button(onClick = onClick, enabled = enabled) { Text(addText) }
    }
}
