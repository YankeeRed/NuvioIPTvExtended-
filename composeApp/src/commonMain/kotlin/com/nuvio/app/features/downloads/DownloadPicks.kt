package com.nuvio.app.features.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.servers.serverDownloadMessage
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLaunch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

/** The source picked for one episode, not downloading yet. */
internal class DownloadPick(val episode: StreamLaunch, val videoId: String, val stream: StreamItem) {
    val showId: String get() = episode.parentMetaId ?: videoId
    val key: String get() = keyOf(episode.profileId, showId, episode.seasonNumber, episode.episodeNumber)
    var state by mutableStateOf(DownloadPickState.WAITING)

    companion object {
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

    fun of(profileId: Int, showId: String): List<DownloadPick> = picks.values
        .filter { it.episode.profileId == profileId && it.showId == showId }
        .sortedWith(compareBy({ it.episode.seasonNumber }, { it.episode.episodeNumber }))

    fun put(pick: DownloadPick) {
        picks[pick.key] = pick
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
        val source = resolveDownloadSource(pick.stream, episode.seasonNumber, episode.episodeNumber)
        if (source !is DownloadSource.Ready || ProfileRepository.activeProfileId != episode.profileId) return false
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
            stream = source.stream,
        )
        return result == DownloadEnqueueResult.Started || result == DownloadEnqueueResult.Replaced
    }
}
