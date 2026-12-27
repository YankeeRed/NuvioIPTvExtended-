package com.nuvio.app.features.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadPick
import com.nuvio.app.features.downloads.DownloadPickState
import com.nuvio.app.features.downloads.DownloadPicks
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.SeasonPackDialog
import com.nuvio.app.features.torrentsearch.TorboxReady
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_remove
import nuvio.composeapp.generated.resources.action_retry
import nuvio.composeapp.generated.resources.download_picker_choose_episode
import nuvio.composeapp.generated.resources.download_picker_choose_source
import nuvio.composeapp.generated.resources.download_picker_download_all
import nuvio.composeapp.generated.resources.download_picker_episode_load_failed
import nuvio.composeapp.generated.resources.download_picker_failed
import nuvio.composeapp.generated.resources.download_picker_in_downloads
import nuvio.composeapp.generated.resources.download_picker_no_episodes
import nuvio.composeapp.generated.resources.download_picker_saved
import nuvio.composeapp.generated.resources.download_picker_starting
import nuvio.composeapp.generated.resources.downloads_status_failed
import nuvio.composeapp.generated.resources.episodes_season
import nuvio.composeapp.generated.resources.episodes_specials
import nuvio.composeapp.generated.resources.season_pack_find
import nuvio.composeapp.generated.resources.season_pack_waiting
import nuvio.composeapp.generated.resources.streams_episode_fallback_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun EpisodeDownloadPicker(
    type: String,
    id: String,
    title: String?,
    onBack: () -> Unit,
    onChoose: (MetaDetails, MetaVideo) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    var meta by remember(type, id) { mutableStateOf(MetaDetailsRepository.peek(type, id)) }
    var loading by remember(type, id) { mutableStateOf(meta == null) }
    var retry by remember(type, id) { mutableIntStateOf(0) }
    var selectedSeason by rememberSaveable(type, id) { mutableStateOf<Int?>(null) }

    LaunchedEffect(type, id, retry) {
        if (meta?.videos?.isNotEmpty() == true) return@LaunchedEffect
        loading = true
        meta = try {
            MetaDetailsRepository.fetch(type, id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        loading = false
    }

    val currentMeta = meta
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(tokens.spacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NuvioBackButton(onClick = onBack, buttonSize = NuvioTokens.Space.s48)
            Column {
                Text(
                    text = stringResource(Res.string.download_picker_choose_episode),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.colors.textPrimary,
                )
                (currentMeta?.name ?: title)?.takeIf { it.isNotBlank() }?.let { name ->
                    Text(name, color = tokens.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (loading || currentMeta == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) {
                    NuvioLoadingIndicator()
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(Res.string.download_picker_episode_load_failed), color = tokens.colors.textPrimary)
                        TextButton(onClick = { retry += 1 }) { Text(stringResource(Res.string.action_retry)) }
                    }
                }
            }
            return
        }

        val today = CurrentDateProvider.todayIsoDate()
        val episodesBySeason = remember(currentMeta, today) {
            currentMeta.sortedPlayableEpisodes()
                .filter { it.season != null && it.episode != null && it.isReleasedBy(today) }
                .distinctBy { it.season to it.episode }
                .groupBy { normalizeSeasonNumber(it.season) }
        }
        val season = selectedSeason?.takeIf { it in episodesBySeason } ?: episodesBySeason.keys.firstOrNull()
        if (season == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.download_picker_no_episodes), color = tokens.colors.textPrimary)
            }
            return
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = tokens.spacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
        ) {
            items(episodesBySeason.keys.toList()) { number ->
                val label = if (number == SPECIALS_SEASON_NUMBER) stringResource(Res.string.episodes_specials)
                    else stringResource(Res.string.episodes_season, number)
                FilterChip(selected = number == season, onClick = { selectedSeason = number }, label = { Text(label) }, colors = FilterChipDefaults.filterChipColors(
                    labelColor = tokens.colors.textPrimary,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ))
            }
        }
        if (season != SPECIALS_SEASON_NUMBER) {
            var findingPack by rememberSaveable(season) { mutableStateOf(false) }
            LaunchedEffect(Unit) { TorboxReady.ensureLoaded() }
            val pending by TorboxReady.pending.collectAsStateWithLifecycle()
            val onItsWay = pending.any { it.season?.show?.id == currentMeta.id && it.season?.season == season }
            TextButton(
                onClick = { findingPack = true },
                enabled = !onItsWay,
                modifier = Modifier.padding(horizontal = NuvioTokens.Space.s8),
            ) {
                Text(stringResource(if (onItsWay) Res.string.season_pack_waiting else Res.string.season_pack_find))
            }
            if (findingPack) {
                SeasonPackDialog(currentMeta, season, episodesBySeason.getValue(season).first()) { findingPack = false }
            }
        }
        val profileId = ProfileRepository.activeProfileId
        val picks = DownloadPicks.of(profileId, currentMeta.id)
        val downloads by remember {
            DownloadsRepository.ensureLoaded()
            DownloadsRepository.uiState
        }.collectAsStateWithLifecycle()
        val saved = remember(downloads, currentMeta.id) {
            downloads.items.filter { it.parentMetaId == currentMeta.id }.associateBy { it.seasonNumber to it.episodeNumber }
        }
        key(season) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(episodesBySeason.getValue(season)) { episode ->
                    EpisodeRow(
                        episode = episode,
                        pick = picks.firstOrNull { it.episode.seasonNumber == episode.season && it.episode.episodeNumber == episode.episode },
                        saved = saved[episode.season to episode.episode],
                        onChoose = { onChoose(currentMeta, episode) },
                    )
                }
            }
        }
        if (picks.isNotEmpty()) {
            val waiting = picks.count { it.state != DownloadPickState.STARTING }
            NuvioPrimaryButton(
                text = if (waiting > 0) stringResource(Res.string.download_picker_download_all, waiting)
                    else stringResource(Res.string.download_picker_starting),
                enabled = waiting > 0,
                modifier = Modifier.padding(horizontal = tokens.spacing.screenHorizontal, vertical = NuvioTokens.Space.s12),
                onClick = { DownloadPicks.downloadAll(profileId, currentMeta.id) },
            )
        }
    }
}

/** An episode with the source picked for it. Tapping it picks one, or another. */
@Composable
private fun EpisodeRow(episode: MetaVideo, pick: DownloadPick?, saved: DownloadItem?, onChoose: () -> Unit) {
    val tokens = MaterialTheme.nuvio
    val starting = pick?.state == DownloadPickState.STARTING
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = NuvioTokens.Space.s56)
            .clickable(
                enabled = !starting,
                role = Role.Button,
                onClickLabel = stringResource(Res.string.download_picker_choose_source),
                onClick = onChoose,
            )
            .padding(horizontal = tokens.spacing.screenHorizontal, vertical = NuvioTokens.Space.s10),
        horizontalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (pick != null) Icons.Default.CheckCircle else Icons.Default.Download,
            contentDescription = null,
            tint = tokens.colors.accent,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = localizedEpisodeTitle(episode.title, episode.episode)
                    ?: stringResource(Res.string.streams_episode_fallback_title),
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val status = when (saved?.status) {
                null -> null
                DownloadStatus.Completed -> stringResource(Res.string.download_picker_saved)
                DownloadStatus.Failed -> stringResource(Res.string.downloads_status_failed)
                else -> stringResource(Res.string.download_picker_in_downloads)
            }
            Text(
                text = listOfNotNull(localizedSeasonEpisodeCode(episode.season, episode.episode), status).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
            if (pick != null) {
                Text(
                    text = listOf(pick.stream.streamLabel.replace("\n", " "), pick.stream.addonName).distinct().joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                (pick.stream.streamSubtitle ?: pick.stream.title)?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
                if (pick.state == DownloadPickState.FAILED) {
                    Text(
                        text = stringResource(Res.string.download_picker_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.danger,
                    )
                }
            }
        }
        if (starting) {
            NuvioLoadingIndicator(Modifier.size(NuvioTokens.Space.s24))
        } else if (pick != null) {
            IconButton(onClick = { DownloadPicks.remove(pick) }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.action_remove), tint = tokens.colors.textSecondary)
            }
        }
    }
}
