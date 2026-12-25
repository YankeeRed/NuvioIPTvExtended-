package com.nuvio.app.features.downloads

import co.touchlab.kermit.Logger
import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.livetv.ondemand.OnDemandStreams
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.PlayerStreamsRepository
import com.nuvio.app.features.player.isAnimeContent
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamFilterGroup
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamTags
import com.nuvio.app.features.streams.streamFilterTags
import com.nuvio.app.features.usenet.UsenetPlayback
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.isSeriesTypeForContinueWatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** Settings › Downloads › Smart downloads. Kept with the downloads, so per phone and not synced. */
@Serializable
data class SmartDownloadSettings(
    /** How many of each show's next episodes to keep on the phone; 0 is off. */
    val episodes: Int = 0,
    /** The biggest file it may pick, in GB; 0 is no limit. */
    val maxGb: Int = 4,
    val removeWatched: Boolean = false,
    /** Sources to try first: options by the name of their [StreamFilterGroup], so an unknown one can't spoil the file. */
    val prefer: Map<String, Set<String>> = emptyMap(),
    val preferForAnimeOnly: Boolean = false,
    /** Leaves an episode alone while no source has everything in [prefer]. */
    val onlyPreferred: Boolean = false,
    /** Episodes it already saved once. A deleted one isn't downloaded again. */
    val handled: List<String> = emptyList(),
)

internal val SmartDownloadSettings.preferredTags: StreamTags
    get() = StreamFilterGroup.entries.associateWith { prefer[it.name].orEmpty() }.filterValues { it.isNotEmpty() }

internal fun SmartDownloadSettings.togglePreferred(group: StreamFilterGroup, option: String): SmartDownloadSettings {
    val options = prefer[group.name].orEmpty()
    val changed = if (option in options) options - option else options + option
    return copy(prefer = if (changed.isEmpty()) prefer - group.name else prefer + (group.name to changed))
}

/**
 * [streams] in the order to try them, the best matches first; sources in one list are equally good.
 * With [onlyPreferred] just those that match in every group picked.
 */
internal fun smartDownloadTiers(
    streams: List<StreamItem>,
    preferred: StreamTags,
    onlyPreferred: Boolean,
): List<List<StreamItem>> {
    if (preferred.isEmpty()) return listOf(streams)
    val scored = streams.map { stream ->
        val own = streamFilterTags(stream)
        stream to preferred.filter { (group, options) -> own[group].orEmpty().any { it in options } }.keys
    }
    if (onlyPreferred) return listOf(scored.filter { it.second.size == preferred.size }.map { it.first })
    // Being able to follow the voices matters more than the picture.
    fun score(matched: Set<StreamFilterGroup>) =
        matched.size + (if (StreamFilterGroup.DUB in matched) 200 else 0) + (if (StreamFilterGroup.LANGUAGE in matched) 100 else 0)
    return scored.groupBy({ score(it.second) }, { it.first }).entries.sortedByDescending { it.key }.map { it.value }
}

/** The next [count] unwatched episodes that are out, from (or after) [season] × [episode]. */
internal fun smartDownloadWindow(
    videos: List<MetaVideo>,
    season: Int,
    episode: Int,
    includeCurrent: Boolean,
    count: Int,
    nowMs: Long,
    isWatched: (MetaVideo) -> Boolean,
): List<MetaVideo> = videos.asSequence()
    .filter { (it.season ?: 0) > 0 && it.episode != null }
    .filter { (parseEpisodeReleaseEpochMs(it.released) ?: Long.MAX_VALUE) <= nowMs }
    .sortedWith(compareBy({ it.season }, { it.episode }))
    .distinctBy { it.season to it.episode }
    .filter { video ->
        val videoSeason = video.season ?: 0
        val videoEpisode = video.episode ?: 0
        videoSeason > season || (videoSeason == season && (videoEpisode > episode || (includeCurrent && videoEpisode == episode)))
    }
    .filterNot(isWatched)
    .take(count.coerceAtLeast(0))
    .toList()

private val sizeInText = Regex("""(\d+(?:[.,]\d+)?)\s*(GB|GiB|MB|MiB)\b""", RegexOption.IGNORE_CASE)

/** The file's size from the source, or from the text addons put it in ("💾 2.3 GB"); null when unknown. */
internal fun smartDownloadSizeBytes(known: Long?, texts: List<String?>): Long? {
    known?.takeIf { it > 0L }?.let { return it }
    val match = texts.firstNotNullOfOrNull { text -> text?.let(sizeInText::find) } ?: return null
    val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    val unit = if (match.groupValues[2].startsWith("G", ignoreCase = true)) GB else GB / 1024
    return (amount * unit).toLong()
}

/**
 * Saves the next episodes of the shows in Continue Watching. It works while Home is on screen: the
 * searches stop when a title or the player opens, and carry on with the next visit. The downloads
 * themselves are ordinary ones and keep going.
 */
internal object SmartDownloads {
    private const val MAX_SHOWS = 5
    private const val MAX_ACTIVE = 3
    private const val MAX_SOURCES_TRIED = 4
    private const val SEARCH_TIMEOUT_MS = 45_000L
    private const val RETRY_AFTER_MS = 60 * 60_000L
    private const val SPARE_BYTES = 2L * GB

    private val log = Logger.withTag("SmartDownloads")
    private val triedAt = mutableMapOf<String, Long>()
    private var triedWith: SmartDownloadSettings? = null

    /** Set by Android: true on Wi-Fi or another connection that isn't paid for by the megabyte. */
    var isUnmetered: () -> Boolean = { true }

    /** [shows] as Continue Watching orders them; the first few get their next episodes. */
    suspend fun run(shows: List<ContinueWatchingItem>) {
        DownloadsRepository.ensureLoaded()
        val settings = DownloadsRepository.smartSettings.value
        if (settings.episodes <= 0) return
        if (settings.removeWatched) removeWatched()
        // Other choices can find a source where there was none.
        val choices = settings.copy(handled = emptyList())
        if (choices != triedWith) triedAt.clear()
        triedWith = choices
        val series = shows.filter {
            it.parentMetaType.isSeriesTypeForContinueWatching() && it.seasonNumber != null && it.episodeNumber != null
        }.distinctBy { it.parentMetaId }.take(MAX_SHOWS)
        for (show in series) {
            val meta = MetaDetailsRepository.fetch(show.parentMetaType, show.parentMetaId) ?: continue
            val window = smartDownloadWindow(
                videos = meta.videos,
                season = show.seasonNumber ?: continue,
                episode = show.episodeNumber ?: continue,
                includeCurrent = show.isNextUp,
                count = settings.episodes,
                nowMs = DownloadsClock.nowEpochMs(),
                isWatched = { WatchedRepository.isWatched(show.parentMetaId, show.parentMetaType, it.season, it.episode) },
            )
            for (video in window) {
                if (!canStartAnother(settings)) return
                val key = smartKey(show.parentMetaId, video)
                if (key in DownloadsRepository.smartSettings.value.handled || isSaved(show.parentMetaId, video)) continue
                val now = DownloadsClock.nowEpochMs()
                if (now - (triedAt[key] ?: 0L) < RETRY_AFTER_MS) continue
                val profile = ProfileRepository.activeProfileId
                val saved = download(show, meta, video, settings, profile)
                // Marked only once the search ran to its end: leaving Home in the middle tries again.
                triedAt[key] = now
                if (saved) DownloadsRepository.updateSmartSettings { it.copy(handled = (it.handled + key).takeLast(MAX_HANDLED)) }
            }
        }
    }

    private fun canStartAnother(settings: SmartDownloadSettings): Boolean {
        if (!isUnmetered()) return false
        val items = DownloadsRepository.uiState.value.items
        if (items.count { it.smart && it.status == DownloadStatus.Downloading } >= MAX_ACTIVE) return false
        val free = MediaDownloads.source?.freeBytes() ?: return true
        return free > SPARE_BYTES + (settings.maxGb.takeIf { it > 0 } ?: UNLIMITED_GUESS_GB) * GB
    }

    private fun isSaved(showId: String, video: MetaVideo) = DownloadsRepository.uiState.value.items.any {
        it.parentMetaId == showId && it.seasonNumber == video.season && it.episodeNumber == video.episode
    }

    private fun removeWatched() {
        val progress = WatchProgressRepository.uiState.value
        DownloadsRepository.uiState.value.items
            .filter { it.smart && it.status == DownloadStatus.Completed && it.watchStatus(progress).isWatched }
            .forEach { DownloadsRepository.cancelDownload(it.id) }
    }

    private suspend fun download(
        show: ContinueWatchingItem,
        meta: MetaDetails,
        video: MetaVideo,
        settings: SmartDownloadSettings,
        profile: Int,
    ): Boolean {
        val found = try {
            PlayerStreamsRepository.loadDownloadStreams(
                type = show.parentMetaType,
                videoId = video.id,
                season = video.season,
                episode = video.episode,
                parentMetaId = show.parentMetaId,
            )
            withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                PlayerStreamsRepository.downloadStreamsState.first { state ->
                    !state.isAnyLoading && (state.groups.isNotEmpty() || state.emptyStateReason != null)
                }
            } ?: PlayerStreamsRepository.downloadStreamsState.value
        } finally {
            PlayerStreamsRepository.clearDownloadStreams()
        }
        val streams = candidates(found.groups.flatMap { it.streams }, show.parentMetaId, settings.maxGb)
        val preferred = if (settings.preferForAnimeOnly && !isAnimeContent(show.parentMetaId, meta.genres, meta.country)) emptyMap() else settings.preferredTags
        // Reading what hundreds of source names say takes a moment, so not on the screen's thread.
        var tiers = withContext(Dispatchers.Default) { smartDownloadTiers(streams, preferred, settings.onlyPreferred) }
        repeat(MAX_SOURCES_TRIED) {
            val stream = tiers.firstNotNullOfOrNull(::select) ?: return false
            tiers = tiers.map { it - stream }
            if (!isUnmetered() || ProfileRepository.activeProfileId != profile) return false
            val playable = playable(stream, video) ?: return@repeat
            val result = DownloadsRepository.enqueueFromStream(
                contentType = show.parentMetaType,
                videoId = video.id,
                parentMetaId = show.parentMetaId,
                parentMetaType = show.parentMetaType,
                title = meta.name.ifBlank { show.title },
                logo = meta.logo ?: show.logo,
                poster = meta.poster ?: show.poster,
                background = meta.background ?: show.background,
                seasonNumber = video.season,
                episodeNumber = video.episode,
                episodeTitle = video.title,
                episodeThumbnail = video.thumbnail,
                stream = playable,
                smart = true,
            )
            log.i { "S${video.season}E${video.episode}: $result" }
            if (result == DownloadEnqueueResult.Started) return true
        }
        return false
    }

    /** Sources small enough, the addon that show's other downloads came from first, unknown sizes last. */
    private fun candidates(streams: List<StreamItem>, showId: String, maxGb: Int): List<StreamItem> {
        val sameAddon = DownloadsRepository.uiState.value.items.firstOrNull { it.parentMetaId == showId }?.providerAddonId
        val limit = maxGb * GB
        return streams
            .filter { !OnDemandStreams.isOnDemandGroup(it.addonId) && !it.isUsenet && it.behaviorHints.clearKeys == null }
            .map { stream ->
                stream to smartDownloadSizeBytes(
                    known = stream.clientResolve?.stream?.raw?.size ?: stream.behaviorHints.videoSize ?: stream.debridCacheStatus?.cachedSize,
                    texts = listOf(stream.name, stream.title, stream.description),
                )
            }
            .filter { (_, size) -> maxGb <= 0 || size == null || size <= limit }
            .sortedWith(compareBy({ (_, size) -> maxGb > 0 && size == null }, { (stream, _) -> stream.addonId != sameAddon }))
            .map { it.first }
    }

    /** The source auto-play would pick; with auto-play off, the first one. */
    private fun select(streams: List<StreamItem>): StreamItem? {
        if (streams.isEmpty()) return null
        PlayerSettingsRepository.ensureLoaded()
        val player = PlayerSettingsRepository.uiState.value
        val manual = player.streamAutoPlayMode == StreamAutoPlayMode.MANUAL
        val debrid = DebridSettingsRepository.snapshot()
        return StreamAutoPlaySelector.selectAutoPlayStream(
            streams = streams,
            mode = if (manual) StreamAutoPlayMode.FIRST_STREAM else player.streamAutoPlayMode,
            regexPattern = if (manual) "" else player.streamAutoPlayRegex,
            source = if (manual) StreamAutoPlaySource.ALL_SOURCES else player.streamAutoPlaySource,
            installedAddonNames = AddonRepository.uiState.value.addons.enabledAddons().map { it.displayTitle }.toSet() +
                UsenetPlayback.autoPlayAddonNames(),
            selectedAddons = if (manual) emptySet() else player.streamAutoPlaySelectedAddons,
            selectedPlugins = if (manual) emptySet() else player.streamAutoPlaySelectedPlugins,
            debridEnabled = debrid.canResolvePlayableLinks,
            activeResolverProviderId = debrid.activeResolverProviderId,
        )
    }

    private suspend fun playable(stream: StreamItem, video: MetaVideo): StreamItem? = try {
        when {
            stream.needsServerPreparation -> ServerStreams.prepareDownload(stream)
            DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream) ->
                (DirectDebridPlaybackResolver.resolveToPlayableStream(stream = stream, season = video.season, episode = video.episode)
                    as? DirectDebridPlayableResult.Success)?.stream
            else -> stream
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        log.w { "Source not usable: ${error.message}" }
        null
    }

    private fun smartKey(showId: String, video: MetaVideo) = "$showId|${video.season}|${video.episode}"

    private const val MAX_HANDLED = 500
    private const val UNLIMITED_GUESS_GB = 10
}

private const val GB = 1_073_741_824L
