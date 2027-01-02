package com.nuvio.app.features.downloads

import co.touchlab.kermit.Logger
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.time.parseEpisodeReleaseEpochMs
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.library.SameTitles
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.ondemand.OnDemandStreams
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.PlayerStreamsRepository
import com.nuvio.app.features.player.isAnimeContent
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.streams.STREAM_FILTER_UNKNOWN
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamAutoPlaySource
import com.nuvio.app.features.streams.StreamFilterGroup
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.StreamTags
import com.nuvio.app.features.streams.streamFilterTags
import com.nuvio.app.features.usenet.UsenetPlayback
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.isSeriesTypeForContinueWatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.download_limit_remove_watched
import nuvio.composeapp.generated.resources.download_limit_toast
import nuvio.composeapp.generated.resources.download_next_looking
import nuvio.composeapp.generated.resources.download_next_no_source
import nuvio.composeapp.generated.resources.download_next_none
import nuvio.composeapp.generated.resources.download_next_saved
import nuvio.composeapp.generated.resources.download_next_started
import org.jetbrains.compose.resources.getString

/** Settings › Downloads › Smart downloads. Kept with the downloads, so per phone and not synced. */
@Serializable
data class SmartDownloadSettings(
    /** How many of each show's next episodes to keep on the phone; 0 is off. */
    val episodes: Int = 0,
    /** The biggest file it may pick, in GB; 0 is no limit. */
    val maxGb: Int = 4,
    val removeWatched: Boolean = false,
    /** With [removeWatched]: also downloads the user started, not only those Smart downloads saved. */
    val removeAllWatched: Boolean = false,
    /** Sources to try first: options by the name of their [StreamFilterGroup], so an unknown one can't spoil the file. */
    val prefer: Map<String, Set<String>> = emptyMap(),
    val preferForAnimeOnly: Boolean = false,
    /** Leaves an episode alone while no source has everything in [prefer]. */
    val onlyPreferred: Boolean = false,
    /** Episodes it already saved once. A deleted one isn't downloaded again. */
    val handled: List<String> = emptyList(),
    /** Also look for episodes while the app is closed. */
    val inBackground: Boolean = true,
    /** Searches and downloads over mobile data too, not only on Wi-Fi. */
    val mobileData: Boolean = false,
    /** How much of an episode, in percent, has to be watched for the next one to download; 0 is off. */
    val nextAtPercent: Int = 0,
    /** Shows, episodes and films that stay after watching, see [isLocked]. */
    val locked: Set<String> = emptySet(),
    /** On "Choose an episode to download": tapping one takes its best source instead of opening the list. */
    val pickOnTap: Boolean = false,
    /** Picking for a whole season and season packs leave out watched episodes. */
    val onlyUnwatched: Boolean = false,
    /** Gives a download that gets no answer the next best source, see [DownloadRescue]. */
    val switchSources: Boolean = true,
    /** The most room movies and shows should take on the phone, in GB; 0 is no limit. */
    val storageLimitGb: Int = 0,
)

internal val SmartDownloadSettings.isOn: Boolean get() = episodes > 0 || nextAtPercent > 0

/** Whether [entry] has got far enough for the next episode to download. */
internal fun SmartDownloadSettings.wantsNextAfter(entry: WatchProgressEntry): Boolean =
    nextAtPercent > 0 && entry.durationMs > 0L && entry.seasonNumber != null && entry.episodeNumber != null &&
        entry.parentMetaType.isSeriesTypeForContinueWatching() &&
        entry.lastPositionMs * 100 >= entry.durationMs * nextAtPercent

internal val SmartDownloadSettings.worksInBackground: Boolean get() = episodes > 0 && inBackground

private fun showLock(showId: String) = "show:${showId.trim()}"

internal fun SmartDownloadSettings.isShowLocked(showId: String): Boolean = showLock(showId) in locked

/** Locked by itself, or with its whole show. */
internal fun SmartDownloadSettings.isLocked(item: DownloadItem): Boolean =
    item.logicalContentKey in locked || (item.isEpisode && isShowLocked(item.parentMetaId))

internal fun SmartDownloadSettings.lock(item: DownloadItem, on: Boolean): SmartDownloadSettings =
    copy(locked = if (on) locked + item.logicalContentKey else locked - item.logicalContentKey)

internal fun SmartDownloadSettings.lockShow(showId: String, on: Boolean): SmartDownloadSettings =
    copy(locked = if (on) locked + showLock(showId) else locked - showLock(showId))

/**
 * What Remove after watching takes away. [watchedAt] is when a download was watched: null when it
 * wasn't, 0 when only that it was is known. Something watched before the user downloaded it is
 * meant to be seen again, so it stays until then.
 */
internal fun SmartDownloadSettings.removable(items: List<DownloadItem>, watchedAt: (DownloadItem) -> Long?): List<DownloadItem> =
    if (!removeWatched) emptyList() else items.filter { item ->
        if (item.status != DownloadStatus.Completed || isLocked(item)) return@filter false
        if (!item.smart && (!removeAllWatched || item.isFile || item.folder != null)) return@filter false
        val at = watchedAt(item) ?: return@filter false
        item.smart || at >= item.createdAtEpochMs
    }

/** A show in Continue Watching, as kept for the searches done while the app is closed. */
@Serializable
internal data class SmartShow(
    val id: String,
    val type: String,
    val title: String,
    val season: Int,
    val episode: Int,
    val isNextUp: Boolean,
    val logo: String? = null,
    val poster: String? = null,
    val background: String? = null,
)

/** The first [count] shows of Continue Watching. */
internal fun smartShows(items: List<ContinueWatchingItem>, count: Int): List<SmartShow> = items.asSequence()
    .filter { it.parentMetaType.isSeriesTypeForContinueWatching() }
    .distinctBy { it.parentMetaId }
    .mapNotNull {
        SmartShow(
            id = it.parentMetaId, type = it.parentMetaType, title = it.title,
            season = it.seasonNumber ?: return@mapNotNull null, episode = it.episodeNumber ?: return@mapNotNull null,
            isNextUp = it.isNextUp, logo = it.logo, poster = it.poster, background = it.background,
        )
    }
    .take(count)
    .toList()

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

/** The choices for a source that stands in for [item], which the user picked: as big as that one, in picture and file. */
internal fun SmartDownloadSettings.likePicked(item: DownloadItem): SmartDownloadSettings {
    val picked = StreamItem(name = item.streamTitle, description = item.streamSubtitle, addonName = item.providerName, addonId = item.providerAddonId.orEmpty())
    val size = smartDownloadSizeBytes(item.totalBytes, listOf(item.streamTitle, item.streamSubtitle))
    val picture = streamFilterTags(picked)[StreamFilterGroup.RESOLUTION].orEmpty() - STREAM_FILTER_UNKNOWN
    return copy(
        maxGb = if (size == null) 0 else (size * 3 / 2 / GB).toInt() + 1,
        prefer = if (picture.isEmpty()) prefer else prefer + (StreamFilterGroup.RESOLUTION.name to picture),
        preferForAnimeOnly = preferForAnimeOnly && picture.isEmpty(),
        onlyPreferred = false,
    )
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
 * searches stop when a title or the player opens, and carry on with the next visit. It also
 * works from the player once enough of an episode was watched ([onProgress]), and on Android a few
 * times a day while the app is closed. The downloads themselves are ordinary ones and
 * keep going.
 */
internal object SmartDownloads {
    private const val MAX_SHOWS = 5
    private const val MAX_ACTIVE = 3
    private const val MAX_SOURCES_TRIED = 4
    private const val SEARCH_TIMEOUT_MS = 45_000L
    private const val RETRY_AFTER_MS = 60 * 60_000L
    private const val LIMIT_TOAST_MS = 8_000L
    private const val REMOVE_DELAY_MS = 2_000L
    private const val SPARE_BYTES = 2L * GB

    private val log = Logger.withTag("SmartDownloads")
    private val triedAt = mutableMapOf<String, Long>()
    private var triedWith: SmartDownloadSettings? = null

    /** Set by Android: whether the connection may be used, with mobile data allowed or not. */
    var networkAllowed: (mobileData: Boolean) -> Boolean = { true }

    /** Room left on the phone; null when unknown. */
    var freeBytes: () -> Long? = { null }

    private val json = Json { ignoreUnknownKeys = true }
    private fun showsFile(profile: Int) = "smart_shows_$profile.json"

    /** [shows] as Continue Watching orders them; the first few get their next episodes. */
    suspend fun run(shows: List<ContinueWatchingItem>) {
        val series = smartShows(shows, MAX_SHOWS)
        val profile = ProfileRepository.activeProfileId
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, showsFile(profile), json.encodeToString(series)) }
        run(series, background = false)
    }

    /** With the app closed: the shows Continue Watching had when Home was last open. */
    suspend fun runInBackground() {
        val shows = runCatching {
            LiveTvFiles.readSmall(LiveTvDirs.STATE, showsFile(ProfileRepository.activeProfileId))
                ?.let { json.decodeFromString<List<SmartShow>>(it) }
        }.getOrNull() ?: return
        run(shows, background = true)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var nextEpisode: Job? = null
    /** One search at a time: they share the list of sources being looked up. */
    private val searching = Mutex()

    /** Told once a minute where the player is with an episode. */
    fun onProgress(entry: WatchProgressEntry) {
        if (!DownloadsRepository.smartSettings.value.wantsNextAfter(entry)) return
        val show = SmartShow(
            id = entry.parentMetaId, type = entry.parentMetaType, title = entry.title,
            season = entry.seasonNumber ?: return, episode = entry.episodeNumber ?: return,
            isNextUp = false, logo = entry.logo, poster = entry.poster, background = entry.background,
        )
        scope.launch {
            if (nextEpisode?.isActive == true || saving.value) return@launch
            nextEpisode = launch {
                runCatching { run(listOf(show), background = false, afterWatching = true) }
                    .onFailure { if (it is CancellationException) throw it else log.w(it) { "No next episode" } }
            }
        }
    }

    private val _saving = MutableStateFlow(false)
    /** While the next episode is being looked up for the player's Download next button. */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** Downloads the episode after this one because the user asked for it, whatever Smart downloads is set to. */
    fun saveNext(type: String, showId: String, title: String, season: Int, episode: Int) {
        if (_saving.value) return
        _saving.value = true
        scope.launch {
            try {
                NuvioToastController.show(getString(Res.string.download_next_looking))
                val message = try {
                    searching.withLock { findNext(SmartShow(showId, type, title, season, episode, isNextUp = false)) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    log.w(error) { "No next episode" }
                    getString(Res.string.download_next_no_source)
                }
                NuvioToastController.show(message)
            } finally {
                _saving.value = false
            }
        }
    }

    /** What to tell the user about it. */
    private suspend fun findNext(show: SmartShow): String {
        DownloadsRepository.ensureLoaded()
        val meta = MetaDetailsRepository.fetch(show.type, show.id) ?: return getString(Res.string.download_next_no_source)
        val video = smartDownloadWindow(
            videos = meta.videos, season = show.season, episode = show.episode, includeCurrent = false, count = 1,
            nowMs = DownloadsClock.nowEpochMs(), isWatched = { false },
        ).firstOrNull() ?: return getString(Res.string.download_next_none)
        val code = "S${video.season}E${video.episode}"
        if (isSaved(show.id, video)) return getString(Res.string.download_next_saved, code)
        val settings = DownloadsRepository.smartSettings.value
        val started = download(show, meta, video, settings, ProfileRepository.activeProfileId, background = false, asked = true)
        return getString(if (started) Res.string.download_next_started else Res.string.download_next_no_source, code)
    }

    private suspend fun run(shows: List<SmartShow>, background: Boolean, afterWatching: Boolean = false) =
        searching.withLock { search(shows, background, afterWatching) }

    private suspend fun search(shows: List<SmartShow>, background: Boolean, afterWatching: Boolean) {
        DownloadsRepository.ensureLoaded()
        val settings = DownloadsRepository.smartSettings.value
        if (!settings.isOn) return
        val count = if (afterWatching) settings.episodes.coerceAtLeast(1) else settings.episodes
        if (count <= 0) return
        // Other choices can find a source where there was none.
        val choices = settings.copy(handled = emptyList())
        if (choices != triedWith) triedAt.clear()
        triedWith = choices
        for (show in shows) {
            val meta = MetaDetailsRepository.fetch(show.type, show.id) ?: continue
            val window = smartDownloadWindow(
                videos = meta.videos,
                season = show.season,
                episode = show.episode,
                includeCurrent = show.isNextUp,
                count = count,
                nowMs = DownloadsClock.nowEpochMs(),
                isWatched = { WatchedRepository.isWatched(show.id, show.type, it.season, it.episode) },
            )
            for (video in window) {
                if (!canStartAnother(settings)) return
                val key = smartKey(show.id, video)
                if (key in DownloadsRepository.smartSettings.value.handled || isSaved(show.id, video)) continue
                val now = DownloadsClock.nowEpochMs()
                if (now - (triedAt[key] ?: 0L) < RETRY_AFTER_MS) continue
                val profile = ProfileRepository.activeProfileId
                val saved = download(show, meta, video, settings, profile, background)
                // Marked only once the search ran to its end: leaving Home in the middle tries again.
                triedAt[key] = now
                if (saved) DownloadsRepository.updateSmartSettings { it.copy(handled = (it.handled + key).takeLast(MAX_HANDLED)) }
            }
        }
    }

    private fun canStartAnother(settings: SmartDownloadSettings): Boolean {
        if (!networkAllowed(settings.mobileData)) return false
        val items = DownloadsRepository.uiState.value.items
        if (items.count { it.smart && it.status == DownloadStatus.Downloading } >= MAX_ACTIVE) return false
        val next = (settings.maxGb.takeIf { it > 0 } ?: UNLIMITED_GUESS_GB) * GB
        if (settings.storageLimitGb > 0 && items.sumOf { it.sizeOnDiskBytes } + next > settings.storageLimitGb * GB) return false
        val free = freeBytes() ?: return true
        return free > SPARE_BYTES + next
    }

    private fun isSaved(showId: String, video: MetaVideo) = DownloadsRepository.uiState.value.items.any {
        it.parentMetaId in SameTitles.twins.value.of(showId) && it.seasonNumber == video.season && it.episodeNumber == video.episode
    }

    /** What would be removed right now with [settings]. */
    fun watchedDownloads(settings: SmartDownloadSettings): List<DownloadItem> {
        val progress = WatchProgressRepository.uiState.value
        return settings.removable(here()) { it.watchedAtMs(progress) }
    }

    /** What would go to get below the storage limit again. */
    fun makeRoom(settings: SmartDownloadSettings): List<DownloadItem> {
        val progress = WatchProgressRepository.uiState.value
        return settings.toMakeRoom(here()) { it.watchedAtMs(progress) }
    }

    /** Without those that are on their way out. */
    private fun here(): List<DownloadItem> {
        val leaving = DownloadRemovals.pending.value
        return DownloadsRepository.uiState.value.items.filterNot { it.id in leaving }
    }

    /** Says so when a download that just finished went over the storage limit. */
    suspend fun watchStorageLimit() {
        DownloadsRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
        WatchedRepository.ensureLoaded()
        var before: Int? = null
        DownloadsRepository.uiState.map { state -> state.items.count { it.status == DownloadStatus.Completed } }.distinctUntilChanged().collect { count ->
            val more = before?.let { count > it } == true
            before = count
            val settings = DownloadsRepository.smartSettings.value
            if (!more || settings.bytesOverLimit(here()) <= 0L) return@collect
            val watched = makeRoom(settings)
            NuvioToastController.show(
                message = getString(Res.string.download_limit_toast, settings.storageLimitGb),
                durationMillis = LIMIT_TOAST_MS,
                actionLabel = if (watched.isEmpty()) null else getString(Res.string.download_limit_remove_watched, watched.size),
                onAction = { DownloadRemovals.remove(watched, keepAfterUndo = false) },
            )
        }
    }

    /** Removes what was watched, now and whenever that changes. Only to be run while nothing plays. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun removeWatchedDownloads() {
        DownloadsRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
        WatchedRepository.ensureLoaded()
        combine(
            DownloadsRepository.smartSettings,
            // Not the whole list: it changes all the time while something downloads.
            DownloadsRepository.uiState.map { state -> state.items.filter { it.status == DownloadStatus.Completed }.map { it.id } }.distinctUntilChanged(),
            WatchProgressRepository.uiState,
            WatchedRepository.uiState,
        ) { settings, _, _, _ -> settings }.collectLatest { settings ->
            if (!settings.removeWatched) return@collectLatest
            // The player may still be letting go of the file.
            delay(REMOVE_DELAY_MS)
            DownloadRemovals.remove(watchedDownloads(settings), keepAfterUndo = true)
        }
    }

    /** Every source the add-ons have for one episode, for when somebody asks for them. */
    suspend fun sourcesOf(type: String, showId: String, video: MetaVideo): List<StreamItem> =
        searching.withLock { loadSources(type, showId, video) }.groups.flatMap { it.streams }

    /** The sources to try for an episode the user wants, the best one first. Goes by the same choices as Smart downloads. */
    suspend fun bestSources(meta: MetaDetails, video: MetaVideo): List<StreamItem> {
        DownloadsRepository.ensureLoaded()
        val settings = DownloadsRepository.smartSettings.value
        return inOrder(searching.withLock { tiersFor(meta.type, meta.id, meta, video, settings) })
    }

    private suspend fun inOrder(from: List<List<StreamItem>>): List<StreamItem> {
        var tiers = from
        return buildList {
            while (size < MAX_SOURCES_TRIED) {
                val stream = tiers.firstNotNullOfOrNull(::select) ?: break
                add(stream)
                tiers = tiers.map { it - stream }
            }
        }
    }

    /**
     * What can stand in for a download whose source doesn't answer, the best first and without those in
     * [tried]. One the user picked gets the same picture size and about the same file size if it can.
     */
    suspend fun otherSources(meta: MetaDetails, video: MetaVideo, item: DownloadItem, tried: Set<String>): List<StreamItem> {
        val saved = DownloadsRepository.smartSettings.value
        val settings = if (item.smart) saved else saved.likePicked(item)
        return inOrder(searching.withLock { tiersFor(item.parentMetaType, item.parentMetaId, meta, video, settings, tried) })
    }

    private suspend fun tiersFor(
        type: String, showId: String, meta: MetaDetails, video: MetaVideo, settings: SmartDownloadSettings, without: Set<String> = emptySet(),
    ): List<List<StreamItem>> {
        val found = loadSources(type, showId, video).groups.flatMap { it.streams }.filterNot { it.downloadSourceKey in without }
        val streams = candidates(found, showId, settings.maxGb)
        val preferred = if (settings.preferForAnimeOnly && !isAnimeContent(showId, meta.genres, meta.country)) emptyMap() else settings.preferredTags
        // Reading what hundreds of source names say takes a moment, so not on the screen's thread.
        return withContext(Dispatchers.Default) { smartDownloadTiers(streams, preferred, settings.onlyPreferred) }
    }

    private suspend fun loadSources(type: String, showId: String, video: MetaVideo): StreamsUiState = try {
        PlayerStreamsRepository.loadDownloadStreams(
            type = type,
            videoId = video.id,
            season = video.season,
            episode = video.episode,
            parentMetaId = showId,
        )
        withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
            PlayerStreamsRepository.downloadStreamsState.first { state ->
                !state.isAnyLoading && (state.groups.isNotEmpty() || state.emptyStateReason != null)
            }
        } ?: PlayerStreamsRepository.downloadStreamsState.value
    } finally {
        PlayerStreamsRepository.clearDownloadStreams()
    }

    private suspend fun download(
        show: SmartShow,
        meta: MetaDetails,
        video: MetaVideo,
        settings: SmartDownloadSettings,
        profile: Int,
        background: Boolean,
        asked: Boolean = false,
    ): Boolean {
        var tiers = tiersFor(show.type, show.id, meta, video, settings)
        repeat(MAX_SOURCES_TRIED) {
            val stream = tiers.firstNotNullOfOrNull(::select) ?: return false
            tiers = tiers.map { it - stream }
            if ((!asked && !networkAllowed(settings.mobileData)) || ProfileRepository.activeProfileId != profile) return false
            val playable = playable(stream, video) ?: return@repeat
            // A torrent may need the VPN, which only the open app can start.
            if (background && playable.playableDirectUrl == null) return@repeat
            val result = DownloadsRepository.enqueueFromStream(
                contentType = show.type,
                videoId = video.id,
                parentMetaId = show.id,
                parentMetaType = show.type,
                title = meta.name.ifBlank { show.title },
                logo = meta.logo ?: show.logo,
                poster = meta.poster ?: show.poster,
                background = meta.background ?: show.background,
                seasonNumber = video.season,
                episodeNumber = video.episode,
                episodeTitle = video.title,
                episodeThumbnail = video.thumbnail,
                stream = playable,
                smart = !asked,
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
            .filterNot(com.nuvio.app.features.streams.BadSources::isBad)
            .filter { !OnDemandStreams.isOnDemandGroup(it.addonId) && !it.isUsenet && it.behaviorHints.clearKeys == null }
            .map { stream ->
                stream to smartDownloadSizeBytes(
                    known = stream.clientResolve?.stream?.raw?.size ?: stream.behaviorHints.videoSize ?: stream.debridCacheStatus?.cachedSize,
                    texts = listOf(stream.name, stream.title, stream.description),
                )
            }
            .filter { (_, size) -> maxGb <= 0 || size == null || size <= limit }
            .sortedWith(compareBy({ (stream, _) -> stream.cloudFileKey == null }, { (_, size) -> maxGb > 0 && size == null }, { (stream, _) -> stream.addonId != sameAddon }))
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

    suspend fun playable(stream: StreamItem, video: MetaVideo): StreamItem? = try {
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
