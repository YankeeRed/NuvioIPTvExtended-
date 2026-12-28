package com.nuvio.app.features.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.servers.serverDownloadMessage
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLaunch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.download_picker_started
import nuvio.composeapp.generated.resources.download_picker_started_some
import org.jetbrains.compose.resources.getString

internal sealed interface DownloadSource {
    data class Ready(val stream: StreamItem) : DownloadSource
    data class Failed(val message: String?) : DownloadSource
}

/** Turns a source from the list into one with a link that can be saved. */
internal suspend fun resolveDownloadSource(stream: StreamItem, season: Int?, episode: Int?): DownloadSource = when {
    stream.needsServerPreparation -> try {
        DownloadSource.Ready(ServerStreams.prepareDownload(stream))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        DownloadSource.Failed(error.serverDownloadMessage())
    }
    DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream) ->
        when (val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(stream = stream, season = season, episode = episode)) {
            is DirectDebridPlayableResult.Success -> DownloadSource.Ready(resolved.stream)
            else -> DownloadSource.Failed(resolved.toastMessage())
        }
    else -> DownloadSource.Ready(stream)
}

internal enum class DownloadPickState { WAITING, STARTING, FAILED }

/** Where looking for the best source of an episode stands. */
internal enum class DownloadSearchState { LOOKING, NOTHING }

/** The source picked for one episode, not downloading yet. [others]: what to try when it doesn't start, for one the app picked. */
internal class DownloadPick(val episode: StreamLaunch, val videoId: String, val stream: StreamItem, val others: List<StreamItem> = emptyList()) {
    val showId: String get() = episode.parentMetaId ?: videoId
    val key: String get() = keyOf(episode.profileId, showId, episode.seasonNumber, episode.episodeNumber)
    var state by mutableStateOf(DownloadPickState.WAITING)

    companion object {
        fun keyOf(episode: StreamLaunch) =
            keyOf(episode.profileId, episode.parentMetaId ?: episode.videoId, episode.seasonNumber, episode.episodeNumber)

        fun keyOf(profileId: Int, showId: String, season: Int?, episode: Int?) = "$profileId|$showId|$season|$episode"
    }
}

/**
 * The sources picked on "Choose episodes to download", until Download all starts them. They stay
 * while the app is open, so leaving the page loses nothing.
 */
internal object DownloadPicks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val picks = mutableStateMapOf<String, DownloadPick>()
    private val searches = mutableStateMapOf<String, DownloadSearchState>()
    private val searchJobs = mutableSetOf<Job>()

    fun of(profileId: Int, showId: String): List<DownloadPick> = picks.values
        .filter { it.episode.profileId == profileId && it.showId == showId }
        .sortedWith(compareBy({ it.episode.seasonNumber }, { it.episode.episodeNumber }))

    fun put(pick: DownloadPick) {
        picks[pick.key] = pick
        searches.remove(pick.key)
    }

    fun searchOf(profileId: Int, showId: String, season: Int?, episode: Int?): DownloadSearchState? =
        searches[DownloadPick.keyOf(profileId, showId, season, episode)]

    /** Picks the best source for each of [episodes] of [meta]. Goes on when the page is left. */
    fun pickBest(meta: MetaDetails, episodes: List<Pair<StreamLaunch, MetaVideo>>) {
        val videos = episodes.associate { (episode, video) -> DownloadPick.keyOf(episode) to video.copy(id = episode.videoId) }
        val asked = episodes.map { it.first }.filter { searches[DownloadPick.keyOf(it)] != DownloadSearchState.LOOKING }
        asked.forEach { searches[DownloadPick.keyOf(it)] = DownloadSearchState.LOOKING }
        val job = scope.launch {
            search(asked) { episode ->
                if (ProfileRepository.activeProfileId != episode.profileId) emptyList()
                else SmartDownloads.bestSources(meta, videos.getValue(DownloadPick.keyOf(episode)))
            }
        }
        searchJobs += job
        job.invokeOnCompletion { scope.launch { searchJobs -= job } }
    }

    /** One after another; [find] gives the sources of an episode, the best first. One picked by hand meanwhile stays. */
    suspend fun search(episodes: List<StreamLaunch>, find: suspend (StreamLaunch) -> List<StreamItem>) {
        episodes.forEach { searches[DownloadPick.keyOf(it)] = DownloadSearchState.LOOKING }
        for (episode in episodes) {
            val key = DownloadPick.keyOf(episode)
            if (searches[key] != DownloadSearchState.LOOKING) continue
            val sources = try {
                find(episode)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                emptyList()
            }
            if (searches[key] != DownloadSearchState.LOOKING) continue
            if (sources.isEmpty()) searches[key] = DownloadSearchState.NOTHING
            else put(DownloadPick(episode, episode.videoId, sources.first(), sources.drop(1)))
        }
    }

    fun stopSearching() {
        searchJobs.toList().forEach(Job::cancel)
        searches.filterValues { it == DownloadSearchState.LOOKING }.keys.toList().forEach { searches.remove(it) }
    }

    fun remove(pick: DownloadPick) {
        if (picks[pick.key] === pick) picks.remove(pick.key)
    }

    fun downloadAll(profileId: Int, showId: String) {
        scope.launch {
            val waiting = of(profileId, showId).filter { it.state != DownloadPickState.STARTING }
            if (waiting.isEmpty()) return@launch
            val started = start(waiting, ::begin)
            NuvioToastController.show(
                if (started == waiting.size) getString(Res.string.download_picker_started, started)
                else getString(Res.string.download_picker_started_some, started, waiting.size),
            )
        }
    }

    /** One after another, so a debrid service or server isn't asked for a whole season at once. */
    suspend fun start(waiting: List<DownloadPick>, begin: suspend (DownloadPick) -> Boolean): Int {
        waiting.forEach { it.state = DownloadPickState.STARTING }
        var started = 0
        for (pick in waiting) {
            // Changed or removed while the ones before it were starting.
            if (picks[pick.key] !== pick) continue
            val ok = try {
                begin(pick)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                false
            }
            if (ok) {
                started++
                remove(pick)
            } else {
                pick.state = DownloadPickState.FAILED
            }
        }
        return started
    }

    private suspend fun begin(pick: DownloadPick): Boolean {
        val episode = pick.episode
        for (stream in listOf(pick.stream) + pick.others) {
            if (picks[pick.key] !== pick) return false
            val source = try {
                resolveDownloadSource(stream, episode.seasonNumber, episode.episodeNumber)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                continue
            }
            if (ProfileRepository.activeProfileId != episode.profileId) return false
            if (source is DownloadSource.Ready && enqueue(pick, source.stream)) return true
        }
        return false
    }

    private fun enqueue(pick: DownloadPick, stream: StreamItem): Boolean {
        val episode = pick.episode
        val result = DownloadsRepository.enqueueFromStream(
            contentType = episode.type,
            videoId = pick.videoId,
            parentMetaId = pick.showId,
            parentMetaType = episode.parentMetaType ?: episode.type,
            title = episode.title,
            logo = episode.logo,
            poster = episode.poster,
            background = episode.background,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber,
            episodeTitle = episode.episodeTitle,
            episodeThumbnail = episode.episodeThumbnail,
            stream = stream,
        )
        return result == DownloadEnqueueResult.Started || result == DownloadEnqueueResult.Replaced
    }
}
