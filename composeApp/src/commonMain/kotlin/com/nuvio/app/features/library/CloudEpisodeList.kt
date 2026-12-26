package com.nuvio.app.features.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.cloud.CloudEpisode
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudTitleGroup
import com.nuvio.app.features.cloud.episodes
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.streams.releaseResolution
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The files of a show in the cloud: a season to pick, and one row per episode with its copies inside. */
@Composable
internal fun CloudEpisodeList(
    group: CloudTitleGroup,
    onFileSelected: (CloudLibraryItem, CloudLibraryFile) -> Unit,
) {
    val title = group.title ?: return
    val episodes = remember(group) { group.episodes() }
    if (episodes.isEmpty()) return
    // Null for the files that name no season.
    val seasons = remember(episodes) { episodes.map { it.season }.distinct() }
    var picked by rememberSaveable(title.id) { mutableStateOf(seasons.first() ?: OTHER) }
    val season = seasons.firstOrNull { (it ?: OTHER) == picked } ?: seasons.first()
    var open by rememberSaveable(title.id, season) { mutableStateOf<Int?>(null) }
    val names by produceState(emptyMap<Pair<Int?, Int?>, String>(), title.id) {
        val details = try {
            MetaDetailsRepository.fetch(title.type, title.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        value = details?.videos.orEmpty().associate { (it.season to it.episode) to it.title }
    }

    if (seasons.size > 1 || seasons.first() != null) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            seasons.forEach { number ->
                LibraryChip(
                    label = if (number == null) stringResource(Res.string.cloud_library_other_files)
                    else stringResource(Res.string.episodes_season, number),
                    selected = number == season,
                    onClick = { picked = number ?: OTHER },
                )
            }
        }
    }
    episodes.filter { it.season == season }.forEach { entry ->
        val number = entry.episode
        if (number == null) {
            entry.copies.forEach { (item, file) -> CloudLibraryFileRow(file = file, onClick = { onFileSelected(item, file) }) }
            return@forEach
        }
        val isOpen = open == number
        CloudEpisodeRow(
            entry = entry,
            name = names[entry.season to number]?.takeIf { it.isNotBlank() },
            isOpen = isOpen,
            onClick = {
                val only = entry.copies.singleOrNull()
                if (only != null) onFileSelected(only.first, only.second) else open = number.takeUnless { isOpen }
            },
        )
        if (isOpen && entry.copies.size > 1) {
            Column(modifier = Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.copies.forEach { (item, file) ->
                    CloudLibraryFileRow(file = file, onClick = { onFileSelected(item, file) }, detail = item.providerName)
                }
            }
        }
    }
}

@Composable
private fun CloudEpisodeRow(entry: CloudEpisode, name: String?, isOpen: Boolean, onClick: () -> Unit) {
    val number = entry.episode ?: return
    val qualities = remember(entry) {
        entry.copies.mapNotNull { (item, file) -> releaseResolution("${file.name} ${item.name}") }.distinct()
    }
    val copies = if (entry.copies.size > 1) stringResource(Res.string.cloud_library_copies, entry.copies.size) else null
    val provider = entry.copies.map { it.first.providerName }.distinct().joinToString(", ")
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (name == null) stringResource(Res.string.cloud_library_episode, number)
                    else stringResource(Res.string.cloud_library_episode_named, number, name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (listOfNotNull(copies) + qualities + provider).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = when {
                    copies == null -> Icons.Rounded.PlayArrow
                    isOpen -> Icons.Rounded.KeyboardArrowUp
                    else -> Icons.Rounded.KeyboardArrowDown
                },
                contentDescription = if (copies == null) stringResource(Res.string.cloud_library_play_file) else null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private const val OTHER = -1
