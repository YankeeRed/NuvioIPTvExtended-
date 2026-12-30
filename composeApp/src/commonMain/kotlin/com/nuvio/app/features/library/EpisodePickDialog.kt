package com.nuvio.app.features.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.features.cloud.seasonPlace
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Picks which episode of a show a file really is. [onReset] goes back to what its name says. */
@Composable
internal fun EpisodePickDialog(
    showType: String,
    showId: String,
    fileName: String,
    onPick: (MetaVideo) -> Unit,
    onDismiss: () -> Unit,
    onReset: (() -> Unit)? = null,
) {
    var videos by remember(showId) { mutableStateOf<List<MetaVideo>?>(null) }
    LaunchedEffect(showType, showId) {
        videos = try {
            MetaDetailsRepository.fetch(showType, showId)?.videos.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.episode_fix_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(fileName, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val known = videos
                when {
                    known == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally))
                    known.none { it.season != null && it.episode != null } -> Text(stringResource(Res.string.episode_fix_nothing))
                    else -> EpisodePickList(known, onPick)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        dismissButton = onReset?.let { reset -> { TextButton(onClick = reset) { Text(stringResource(Res.string.episode_fix_reset)) } } },
    )
}

/** The specials first: that is what a file with a wrong number mostly is. */
@Composable
internal fun EpisodePickList(videos: List<MetaVideo>, onPick: (MetaVideo) -> Unit) {
    val bySeason = remember(videos) {
        videos.filter { it.season != null && it.episode != null }.distinctBy { it.season to it.episode }.sortedBy { it.episode }.groupBy { it.season!! }
    }
    val seasons = remember(bySeason) { bySeason.keys.sortedBy(::seasonPlace) }
    var season by remember(bySeason) { mutableStateOf(if (0 in bySeason) 0 else seasons.first()) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (seasons.filter { it == 0 } + seasons.filter { it != 0 }).forEach { number ->
                LibraryChip(label = seasonLabel(number), selected = number == season, onClick = { season = number })
            }
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
            items(bySeason[season].orEmpty(), key = { "${it.season}:${it.episode}" }) { video -> EpisodeChoice(video) { onPick(video) } }
        }
    }
}

@Composable
internal fun seasonLabel(season: Int): String =
    if (season == 0) stringResource(Res.string.episodes_specials) else stringResource(Res.string.episodes_season, season)

@Composable
private fun EpisodeChoice(video: MetaVideo, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = video.thumbnail,
            contentDescription = null,
            modifier = Modifier.size(width = 80.dp, height = 45.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.cloud_library_episode_named, video.episode ?: 0, video.title),
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val facts = listOfNotNull(video.released?.take(10)?.ifBlank { null }?.let(::formatReleaseDateForDisplay), video.runtime?.let { "$it min" })
            if (facts.isNotEmpty()) Text(facts.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
