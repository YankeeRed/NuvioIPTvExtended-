package com.nuvio.app.features.downloads

import co.touchlab.kermit.Logger
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.download_switched
import org.jetbrains.compose.resources.getString

/** How a source is remembered on a download that gave up on it. */
internal fun downloadSourceKey(addonId: String?, label: String, subtitle: String?): String =
    listOf(addonId.orEmpty(), label, subtitle.orEmpty()).joinToString("|")

internal val DownloadItem.sourceKey: String get() = downloadSourceKey(providerAddonId, streamTitle, streamSubtitle)
internal val StreamItem.downloadSourceKey: String get() = downloadSourceKey(addonId, streamLabel, streamSubtitle)

/** Another source can stand in for this download: a movie or an episode an add-on found, not a picked playlist item or a file. */
internal val DownloadItem.canSwitchSource: Boolean
    get() = !isFile && folder == null && playlistSource == null && triedSources.size < DownloadWatch.MAX_SWITCHES

/** Notices which downloads get no answer. Told every few seconds how things stand. */
internal class DownloadWatch {
    private val silentSince = mutableMapOf<String, Long>()
    private val going = mutableSetOf<String>()
    private val done = mutableSetOf<String>()

    /** The downloads that need another source now, each named once. [asking]: those that run or had to ask again, not the ones that wait for their turn or for Wi-Fi. */
    fun stuck(items: List<DownloadItem>, asking: Set<String>, online: Boolean, nowMs: Long): List<DownloadItem> {
        val ids = items.mapTo(mutableSetOf()) { it.id }
        silentSince.keys.retainAll(ids)
        going.retainAll(ids)
        done.retainAll(ids)
        if (!online) {
            silentSince.clear()
            return emptyList()
        }
        return items.filter { item ->
            val silent = item.status == DownloadStatus.Downloading && item.downloadedBytes == 0L && item.id in asking
            if (!silent) silentSince.remove(item.id)
            val late = silent && nowMs - silentSince.getOrPut(item.id) { nowMs } >= if (item.torrentSource != null) TORRENT_PATIENCE_MS else PATIENCE_MS
            // One that had failed before the app was opened is left as it is.
            val failed = item.status == DownloadStatus.Failed && item.id in going && item.progressFraction < WORTH_KEEPING
            if (item.status == DownloadStatus.Downloading) going += item.id else going -= item.id
            (late || failed) && item.canSwitchSource && done.add(item.id)
        }
    }

    companion object {
        const val MAX_SWITCHES = 3
        const val PATIENCE_MS = 60_000L
        /** Finding people to get a torrent from takes longer. */
        const val TORRENT_PATIENCE_MS = 180_000L
        private const val WORTH_KEEPING = 0.1f
    }
}

/** Gives a download whose source doesn't answer, or that failed at the start, the next best source. */
internal object DownloadRescue {
    private const val LOOK_EVERY_MS = 5_000L
    private val log = Logger.withTag("DownloadRescue")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val watch = DownloadWatch()
    private var started = false

    private val _looking = MutableStateFlow<Set<String>>(emptySet())
    /** Downloads another source is being looked for. */
    val looking: StateFlow<Set<String>> = _looking.asStateFlow()

    /** Keeps an eye on the downloads for as long as the app runs. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        if (started) return
        started = true
        scope.launch {
            DownloadsRepository.ensureLoaded()
            combine(DownloadsRepository.uiState, DownloadsRepository.smartSettings) { state, settings ->
                settings.switchSources && state.items.any { it.status == DownloadStatus.Downloading }
            }.distinctUntilChanged().collectLatest { busy ->
                while (busy) {
                    look()
                    delay(LOOK_EVERY_MS)
                }
                // The last one may have stopped because it failed.
                if (DownloadsRepository.smartSettings.value.switchSources) look()
            }
        }
    }

    private fun look() {
        val asking = DownloadQueue.line.value.running.mapTo(mutableSetOf()) { it.itemId } + DownloadRetries.reasons.value.keys
        watch.stuck(DownloadsRepository.uiState.value.items, asking, SmartDownloads.networkAllowed(true), DownloadsClock.nowEpochMs())
            .forEach { item ->
                scope.launch {
                    _looking.update { it + item.id }
                    try {
                        switch(item)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        log.w(error) { "No other source" }
                    } finally {
                        _looking.update { it - item.id }
                    }
                }
            }
    }

    /** The user may have paused, removed or restarted it while the search ran, or the source answered after all. */
    private fun stillStuck(item: DownloadItem): Boolean {
        val now = DownloadsRepository.uiState.value.items.firstOrNull { it.id == item.id } ?: return false
        return now.status == DownloadStatus.Failed || (now.status == DownloadStatus.Downloading && now.downloadedBytes == 0L)
    }

    private suspend fun switch(item: DownloadItem) {
        val meta = MetaDetailsRepository.fetch(item.parentMetaType, item.parentMetaId) ?: return
        val video = meta.videos.firstOrNull { it.id == item.videoId }
            ?: MetaVideo(id = item.videoId, title = item.episodeTitle ?: item.title, season = item.seasonNumber, episode = item.episodeNumber)
        val tried = item.triedSources + item.sourceKey
        for (stream in SmartDownloads.otherSources(meta, video, item, tried.toSet())) {
            if (!stillStuck(item)) return
            val playable = SmartDownloads.playable(stream, video) ?: continue
            // A torrent shows this phone to others, so it never stands in for a plain link.
            if (playable.playableDirectUrl == null && item.torrentSource == null) continue
            if (!stillStuck(item)) return
            val result = DownloadsRepository.enqueueFromStream(
                contentType = item.contentType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                parentMetaType = item.parentMetaType,
                title = item.title,
                logo = item.logo,
                poster = item.poster,
                background = item.background,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
                episodeThumbnail = item.episodeThumbnail,
                stream = playable,
                vodCategory = item.vodCategory,
                smart = item.smart,
                triedSources = tried,
            )
            log.i { "Switched source: $result" }
            if (result == DownloadEnqueueResult.Replaced || result == DownloadEnqueueResult.Started) {
                NuvioToastController.show(getString(Res.string.download_switched, item.nameWithCode()))
                return
            }
        }
    }
}

/** "Show S1E2", or a movie's name. */
internal fun DownloadItem.nameWithCode(): String =
    if (isEpisode) "$title S${seasonNumber}E$episodeNumber" else title
