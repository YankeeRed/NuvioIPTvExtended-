package com.nuvio.app.features.downloads

import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.cloud.CloudEpisode
import com.nuvio.app.features.cloud.CloudEpisodeFixes
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudStreams
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.cloud.CloudTitleGroup
import com.nuvio.app.features.cloud.ReleaseName
import com.nuvio.app.features.cloud.cloudStream
import com.nuvio.app.features.cloud.episodes
import com.nuvio.app.features.cloud.namesSeveralSeasons
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.library.SameTitles
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.cloud_season_download_some
import nuvio.composeapp.generated.resources.cloud_source_group
import nuvio.composeapp.generated.resources.download_picker_started
import org.jetbrains.compose.resources.getString

/** One episode to save, with the copy of it to use. */
internal data class CloudSeasonPick(val season: Int, val episode: Int, val item: CloudLibraryItem, val file: CloudLibraryFile)

/** The episodes of [season] that aren't in [saved] or [skipped] (episode numbers), each from its best copy or its [smallest] one. */
internal fun cloudSeasonPicks(
    episodes: List<CloudEpisode>,
    season: Int,
    saved: Set<Pair<Int?, Int?>>,
    smallest: Boolean,
    skipped: Set<Int?> = emptySet(),
): List<CloudSeasonPick> = episodes
    .filter { it.season == season && it.episode != null && (it.season to it.episode) !in saved && it.episode !in skipped }
    .map { entry ->
        // The copies come best first.
        val (item, file) = if (smallest) entry.copies.minBy { it.second.sizeBytes ?: Long.MAX_VALUE } else entry.copies.first()
        CloudSeasonPick(season, entry.episode!!, item, file)
    }

/** The episodes of [showId] in Downloads, saved or on their way. One that failed can be started again. */
internal fun savedEpisodes(downloads: List<DownloadItem>, showId: String): Set<Pair<Int?, Int?>> = downloads
    .filter { it.parentMetaId in SameTitles.twins.value.of(showId) && it.status != DownloadStatus.Failed }
    .map { it.seasonNumber to it.episodeNumber }
    .toSet()

/** Whether this episode of [showId] is saved and ready to play. */
internal fun List<DownloadItem>.isEpisodeDownloaded(
    showId: String,
    season: Int?,
    episode: Int?,
    showName: String? = null,
    episodeName: String? = null,
): Boolean = savedCopies(EpisodeLookup(showId, season, episode, showName, episodeName)).isNotEmpty()

/**
 * The episodes in [item], a torrent that was picked as [season] of a show. Where neither it nor its files name a
 * season ("Show - 05"), they are of the one it was picked for.
 */
internal fun packEpisodes(item: CloudLibraryItem, title: CloudTitle, season: Int): List<CloudEpisode> {
    val episodes = CloudTitleGroup(title, listOf(item)).episodes()
    val saysSeason = namesSeveralSeasons(item) || (item.playableFiles.map { it.name } + item.name).any { ReleaseName.parse(it)?.season != null }
    return if (saysSeason) episodes else episodes.filter { it.episode != null }.map { if (it.season == 0) it else it.copy(season = season) }
}

/** Saves a season to the phone from the copies in the cloud. */
internal object CloudSeasonDownload {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _starting = MutableStateFlow<Set<String>>(emptySet())

    /** Seasons whose downloads are being started, by [keyOf]. */
    val starting: StateFlow<Set<String>> get() = _starting

    fun keyOf(showId: String, season: Int) = "$showId|$season"

    fun start(title: CloudTitle, picks: List<CloudSeasonPick>) {
        val season = picks.firstOrNull()?.season ?: return
        val key = keyOf(title.id, season)
        if (key in _starting.value) return
        _starting.update { it + key }
        scope.launch {
            try {
                val started = begin(title, picks)
                NuvioToastController.show(
                    if (started == picks.size) getString(Res.string.download_picker_started, started)
                    else getString(Res.string.cloud_season_download_some, started, picks.size),
                )
            } finally {
                _starting.update { it - key }
            }
        }
    }

    /** Saves what [item] has of [season]; how many episodes were started, which is 0 when there was nothing to save. */
    suspend fun saveFrom(item: CloudLibraryItem, title: CloudTitle, season: Int): Int {
        DownloadsRepository.ensureLoaded()
        CloudStreams.know(item)
        CloudEpisodeFixes.load()
        CloudEpisodeFixes.learn(listOf(item), detailsOf(title)?.videos.orEmpty())
        val saved = savedEpisodes(DownloadsRepository.uiState.value.items, title.id)
        val picks = cloudSeasonPicks(packEpisodes(item, title, season), season, saved, smallest = false)
            .filterNot { DownloadsRepository.smartSettings.value.onlyUnwatched && WatchedRepository.isWatched(title.id, title.type, it.season, it.episode) }
        return if (picks.isEmpty()) 0 else begin(title, picks)
    }

    private suspend fun detailsOf(title: CloudTitle) = try {
        MetaDetailsRepository.fetch(title.type, title.id)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun begin(title: CloudTitle, picks: List<CloudSeasonPick>): Int {
        val profile = ProfileRepository.activeProfileId
        val details = detailsOf(title)
        val group = getString(Res.string.cloud_source_group)
        var started = 0
        // One after another, so the service isn't asked for a whole season at once.
        for (pick in picks) {
            val source = try {
                resolveDownloadSource(cloudStream(pick.item, pick.file, group), pick.season, pick.episode)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                continue
            }
            if (source !is DownloadSource.Ready) continue
            if (ProfileRepository.activeProfileId != profile) break
            // Started from elsewhere in the meantime.
            if (pick.season to pick.episode in savedEpisodes(DownloadsRepository.uiState.value.items, title.id)) {
                started++
                continue
            }
            val video = details?.videos?.firstOrNull { it.season == pick.season && it.episode == pick.episode }
            val result = DownloadsRepository.enqueueFromStream(
                contentType = title.type,
                videoId = video?.id ?: "${title.id}:${pick.season}:${pick.episode}",
                parentMetaId = title.id,
                parentMetaType = title.type,
                title = details?.name?.ifBlank { null } ?: title.name,
                logo = details?.logo,
                poster = details?.poster ?: title.poster,
                background = details?.background,
                seasonNumber = pick.season,
                episodeNumber = pick.episode,
                episodeTitle = video?.title,
                episodeThumbnail = video?.thumbnail,
                stream = source.stream,
            )
            if (result == DownloadEnqueueResult.Started || result == DownloadEnqueueResult.Replaced) started++
        }
        return started
    }
}
