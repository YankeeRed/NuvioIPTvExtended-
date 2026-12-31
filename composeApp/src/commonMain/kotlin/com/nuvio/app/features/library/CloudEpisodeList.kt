package com.nuvio.app.features.library

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.features.cloud.CloudEpisode
import com.nuvio.app.features.cloud.CloudEpisodeFixes
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.cloud.CloudTitleGroup
import com.nuvio.app.features.cloud.EpisodeNumber
import com.nuvio.app.features.cloud.episodes
import com.nuvio.app.features.cloud.playbackVideoId
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.downloads.CloudSeasonDownload
import com.nuvio.app.features.downloads.CloudSeasonPick
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.cloudSeasonPicks
import com.nuvio.app.features.downloads.savedEpisodes
import com.nuvio.app.features.downloads.watchStatusOf
import com.nuvio.app.features.streams.releaseResolution
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** The files of a show in the cloud: a season to pick, and one row per episode with its copies inside. */
@Composable
internal fun CloudEpisodeList(
    group: CloudTitleGroup,
    onFileSelected: (CloudLibraryItem, CloudLibraryFile) -> Unit,
) {
    val title = group.title ?: return
    val fixes by CloudEpisodeFixes.numbers.collectAsStateWithLifecycle()
    val episodes = remember(group, fixes) { group.episodes() }
    var fixing by remember(title.id) { mutableStateOf<List<Pair<CloudLibraryItem, CloudLibraryFile>>?>(null) }
    val scope = rememberCoroutineScope()
    if (episodes.isEmpty()) return
    // Null for the files that name no season.
    val seasons = remember(episodes) { episodes.map { it.season }.distinct() }
    var picked by rememberSaveable(title.id) { mutableStateOf(seasons.first() ?: OTHER) }
    val season = seasons.firstOrNull { (it ?: OTHER) == picked } ?: seasons.first()
    var open by rememberSaveable(title.id, season) { mutableStateOf<Int?>(null) }
    val names by produceState(emptyMap<Pair<Int?, Int?>, String>(), title.id, group.items) {
        val details = try {
            MetaDetailsRepository.fetch(title.type, title.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        CloudEpisodeFixes.learn(group.items, details?.videos.orEmpty())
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
                    else seasonLabel(number),
                    selected = number == season,
                    onClick = { picked = number ?: OTHER },
                )
            }
        }
    }
    val progress by remember {
        WatchProgressRepository.ensureLoaded()
        WatchProgressRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedItems by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    // Episode numbers of the season on screen.
    val watched = remember(title.id, episodes, season, progress, watchedItems) {
        if (season == null) emptySet<Int?>()
        else episodes.filter { it.season == season && it.episode != null }.map { it.episode }.filter { number ->
            watchStatusOf(progress, "${title.id}:$season:$number", title.id, title.type, season, number).isWatched
        }.toSet()
    }
    if (season != null) CloudSeasonDownloadButton(title, episodes, season, watched)
    episodes.filter { it.season == season }.forEach { entry ->
        val number = entry.episode
        if (number == null) {
            entry.copies.forEach { (item, file) -> CloudLibraryFileRow(file = file, onClick = { onFileSelected(item, file) }, onEdit = { fixing = listOf(item to file) }) }
            return@forEach
        }
        val isOpen = open == number
        CloudEpisodeRow(
            entry = entry,
            name = names[entry.season to number]?.takeIf { it.isNotBlank() },
            isOpen = isOpen,
            isWatched = number in watched,
            isUnknown = names.isNotEmpty() && names[entry.season to number] == null,
            onEdit = { fixing = entry.copies },
            onClick = {
                val only = entry.copies.singleOrNull()
                if (only != null) onFileSelected(only.first, only.second) else open = number.takeUnless { isOpen }
            },
        )
        if (isOpen && entry.copies.size > 1) {
            Column(modifier = Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.copies.forEach { (item, file) ->
                    CloudLibraryFileRow(file = file, onClick = { onFileSelected(item, file) }, detail = item.providerName, onEdit = { fixing = listOf(item to file) })
                }
            }
        }
    }
    fixing?.let { copies ->
        val keys = copies.map { (item, file) -> item.playbackVideoId(file) }
        fun fix(number: EpisodeNumber?) {
            fixing = null
            scope.launch { CloudEpisodeFixes.set(keys, number) }
        }
        EpisodePickDialog(
            showType = title.type,
            showId = title.id,
            fileName = copies.joinToString("\n") { it.second.name.substringAfterLast('/') },
            onPick = { fix(EpisodeNumber(it.season!!, it.episode!!)) },
            onDismiss = { fixing = null },
            onReset = if (keys.any(CloudEpisodeFixes::isByHand)) ({ fix(null) }) else null,
        )
    }
}

@Composable
private fun CloudEpisodeRow(
    entry: CloudEpisode,
    name: String?,
    isOpen: Boolean,
    isWatched: Boolean,
    /** The show has no such episode. */
    isUnknown: Boolean,
    onEdit: () -> Unit,
    onClick: () -> Unit,
) {
    val number = entry.episode ?: return
    val qualities = remember(entry) {
        entry.copies.mapNotNull { (item, file) -> releaseResolution("${file.name} ${item.name}") }.distinct()
    }
    val copies = if (entry.copies.size > 1) stringResource(Res.string.cloud_library_copies, entry.copies.size) else null
    val watched = if (isWatched) stringResource(Res.string.download_picker_watched) else null
    val provider = entry.copies.map { it.first.providerName }.distinct().joinToString(", ")
    val icon = when {
        copies == null -> Icons.Rounded.PlayArrow
        isOpen -> Icons.Rounded.KeyboardArrowUp
        else -> Icons.Rounded.KeyboardArrowDown
    }
    val iconLabel = if (copies == null) stringResource(Res.string.cloud_library_play_file) else null
    val about = (listOfNotNull(watched, copies) + qualities + provider).joinToString(" • ")
    if (LocalTicketLook.current) return CloudEpisodeTicket(
        number = number, name = name ?: stringResource(Res.string.cloud_library_episode, number), about = about, icon = icon, iconLabel = iconLabel,
        editLabel = stringResource(Res.string.episode_fix_title), isUnknown = isUnknown, onEdit = onEdit, onClick = onClick,
    )
    Surface(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClickLabel = stringResource(Res.string.episode_fix_title), onLongClick = onEdit),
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
                    about,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isUnknown) EditEpisodeButton(onEdit)
            Icon(
                imageVector = icon,
                contentDescription = iconLabel,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun EditEpisodeButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(
            Icons.Rounded.Edit, stringResource(Res.string.episode_fix_title), Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Saves the season to the phone, after asking which episodes, and which copies when they differ in size. */
@Composable
private fun CloudSeasonDownloadButton(title: CloudTitle, episodes: List<CloudEpisode>, season: Int, watched: Set<Int?>) {
    val downloads by remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.uiState
    }.collectAsStateWithLifecycle()
    val starting by CloudSeasonDownload.starting.collectAsStateWithLifecycle()
    val saved = remember(downloads.items, title.id) { savedEpisodes(downloads.items, title.id) }
    val choices by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    val whole = remember(episodes, season, saved) { cloudSeasonPicks(episodes, season, saved, smallest = false) }
    val unwatched = whole.count { it.episode !in watched }
    val skipped = if (choices.onlyUnwatched) watched else emptySet()
    val best = whole.filter { it.episode !in skipped }
    val small = remember(episodes, season, saved, skipped) { cloudSeasonPicks(episodes, season, saved, smallest = true, skipped = skipped) }
    val isStarting = CloudSeasonDownload.keyOf(title.id, season) in starting
    var asking by remember(title.id, season) { mutableStateOf(false) }

    TextButton(onClick = { asking = true }, enabled = whole.isNotEmpty() && !isStarting) {
        Text(
            when {
                isStarting -> stringResource(Res.string.download_picker_starting)
                whole.isEmpty() -> stringResource(Res.string.cloud_season_downloaded)
                season == 0 -> stringResource(Res.string.cloud_specials_download, whole.size)
                else -> stringResource(Res.string.cloud_season_download, whole.size)
            },
        )
    }
    if (!asking || whole.isEmpty()) return
    fun start(picks: List<CloudSeasonPick>) {
        asking = false
        CloudSeasonDownload.start(title, picks)
    }
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(if (season == 0) seasonLabel(0) else stringResource(Res.string.cloud_season_download_title, season)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.cloud_season_download_message, best.size))
                listOf(false, true).forEach { only ->
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = choices.onlyUnwatched == only,
                            role = Role.RadioButton,
                            onClick = { DownloadsRepository.updateSmartSettings { it.copy(onlyUnwatched = only) } },
                        ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = choices.onlyUnwatched == only, onClick = null)
                        Text(
                            if (only) stringResource(Res.string.cloud_season_unwatched, unwatched)
                            else stringResource(Res.string.cloud_season_whole, whole.size),
                        )
                    }
                }
                val sizes = best.sizeText() to small.sizeText()
                TextButton(onClick = { start(best) }, enabled = best.isNotEmpty()) {
                    Text(
                        if (best == small) stringResource(Res.string.cloud_season_download_go, sizes.first)
                        else stringResource(Res.string.cloud_season_download_best, sizes.first),
                    )
                }
                if (best != small) {
                    TextButton(onClick = { start(small) }) { Text(stringResource(Res.string.cloud_season_download_small, sizes.second)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { asking = false }) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

private fun List<CloudSeasonPick>.sizeText(): String = formatCloudBytes(sumOf { it.file.sizeBytes ?: 0L })

private const val OTHER = -1
