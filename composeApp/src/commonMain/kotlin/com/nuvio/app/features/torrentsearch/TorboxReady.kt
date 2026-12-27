package com.nuvio.app.features.torrentsearch

import co.touchlab.kermit.Logger
import com.nuvio.app.core.deeplink.buildTorboxDeepLinkUrl
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.cloud.toCloudLibraryItem
import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.TorboxApiClient
import com.nuvio.app.features.debrid.TorboxCloudItemDto
import com.nuvio.app.features.downloads.CloudSeasonDownload
import com.nuvio.app.features.downloads.DownloadsClock
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationRequest
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.season_pack_started
import nuvio.composeapp.generated.resources.torbox_ready_not_found
import nuvio.composeapp.generated.resources.torbox_ready_text
import nuvio.composeapp.generated.resources.torbox_ready_title
import org.jetbrains.compose.resources.getString

/** A torrent added to TorBox from the app that TorBox was still fetching when last asked. */
@Serializable
internal data class TorboxPending(
    val id: String? = null,
    val hash: String? = null,
    val title: String,
    val addedAtMs: Long,
    /** Saved to the phone as soon as TorBox has it. */
    val season: TorboxSeason? = null,
)

/** The season of a show a torrent was picked for. */
@Serializable
internal data class TorboxSeason(val show: CloudTitle, val season: Int)

internal enum class TorboxProgress { Fetching, Ready, Gone }

/** TorBox has every file. Without its own word on that, a finished progress counts. */
internal val TorboxCloudItemDto.isReady: Boolean
    get() = !files.isNullOrEmpty() && (downloadPresent ?: downloadFinished ?: ((progress ?: downloadProgress ?: 0.0) >= 1.0))

/** What becomes of [pending] when TorBox shows [item] for it; null when TorBox doesn't list it. */
internal fun torboxProgress(pending: TorboxPending, item: TorboxCloudItemDto?, nowMs: Long): TorboxProgress {
    val waited = nowMs - pending.addedAtMs
    return when {
        item?.isReady == true -> TorboxProgress.Ready
        // One waiting for a free slot isn't listed yet; one that was deleted never will be again.
        item == null && waited > TORBOX_UNLISTED_MS -> TorboxProgress.Gone
        waited > TORBOX_WAIT_MS -> TorboxProgress.Gone
        else -> TorboxProgress.Fetching
    }
}

private const val TORBOX_UNLISTED_MS = 24 * 60 * 60_000L
private const val TORBOX_WAIT_MS = 7 * 24 * 60 * 60_000L

/** Tells when TorBox has fetched what was added from the search. Each profile waits for its own. */
internal object TorboxReady {
    private val log = Logger.withTag("TorboxReady")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val checking = Mutex()
    private var loadedProfile: Int? = null

    private val _pending = MutableStateFlow<List<TorboxPending>>(emptyList())
    val pending: StateFlow<List<TorboxPending>> = _pending.asStateFlow()

    private val _opened = MutableStateFlow<CloudLibraryItem?>(null)
    /** The fetched torrent whose files are shown now. */
    val opened: StateFlow<CloudLibraryItem?> = _opened.asStateFlow()

    /** Set by Android: whether to keep asking while the app is closed. */
    var checkInBackground: (Boolean) -> Unit = {}

    private fun file(profile: Int) = "torbox_pending_$profile.json"

    fun ensureLoaded() {
        val profile = ProfileRepository.activeProfileId
        if (loadedProfile == profile) return
        loadedProfile = profile
        _pending.value = runCatching {
            LiveTvFiles.readSmall(LiveTvDirs.STATE, file(profile))?.let { json.decodeFromString<List<TorboxPending>>(it) }
        }.getOrNull().orEmpty()
        checkInBackground(_pending.value.isNotEmpty())
    }

    fun add(added: TorboxAddResult.Added, title: String, season: TorboxSeason? = null) {
        if (added.id == null && added.hash == null) return
        ensureLoaded()
        val new = TorboxPending(added.id, added.hash, title, DownloadsClock.nowEpochMs(), season)
        store(_pending.value.filterNot { it.id == new.id && it.hash == new.hash } + new)
        scope.launch { runCatching { EpisodeReleaseNotificationPlatform.requestAuthorization() } }
    }

    /** Asks TorBox about everything it is still fetching, and tells what is ready. */
    suspend fun check() = checking.withLock {
        ensureLoaded()
        val profile = ProfileRepository.activeProfileId
        val waiting = _pending.value
        if (waiting.isEmpty()) return@withLock
        DebridSettingsRepository.ensureLoaded()
        val key = DebridSettingsRepository.snapshot().torboxApiKey.trim()
        if (key.isEmpty()) return@withLock
        val now = DownloadsClock.nowEpochMs()
        val done = mutableListOf<TorboxPending>()
        for (one in waiting) {
            val item = try {
                find(key, one.id, one.hash)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                log.w { "TorBox didn't answer: ${error::class.simpleName}" }
                continue
            }
            when (torboxProgress(one, item, now)) {
                TorboxProgress.Fetching -> Unit
                TorboxProgress.Gone -> done += one
                TorboxProgress.Ready -> {
                    val files = item?.let(::cloudItem)
                    val season = one.season
                    val started = if (season == null || files == null) 0 else CloudSeasonDownload.saveFrom(files, season.show, season.season)
                    done += one
                    tell(
                        one, files?.id ?: one.id,
                        if (season != null && started > 0) getString(Res.string.season_pack_started, season.show.name, season.season, started)
                        else getString(Res.string.torbox_ready_text, one.title),
                    )
                }
            }
        }
        // What was added meanwhile stays; another profile's list isn't touched.
        if (done.isEmpty() || loadedProfile != profile) return@withLock
        CloudLibraryRepository.refresh()
        store(_pending.value - done.toSet())
    }

    /** Shows the files of the torrent a notification was about. */
    fun open(id: String) {
        scope.launch {
            DebridSettingsRepository.ensureLoaded()
            val key = DebridSettingsRepository.snapshot().torboxApiKey.trim()
            val item = try {
                if (key.isEmpty()) null else find(key, id, null)?.let(::cloudItem)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (item == null) NuvioToastController.show(getString(Res.string.torbox_ready_not_found)) else _opened.value = item
        }
    }

    fun close() {
        _opened.value = null
    }

    private suspend fun tell(pending: TorboxPending, id: String?, text: String) {
        NuvioToastController.show(text)
        EpisodeReleaseNotificationPlatform.notifyNow(
            EpisodeReleaseNotificationRequest(
                requestId = "torbox:${id ?: pending.hash}",
                notificationTitle = getString(Res.string.torbox_ready_title),
                notificationBody = text,
                releaseDateIso = "",
                deepLinkUrl = buildTorboxDeepLinkUrl(id.orEmpty()),
            ),
        )
    }

    /** Null when TorBox doesn't have it; throws when TorBox can't be asked. */
    private suspend fun find(key: String, id: String?, hash: String?): TorboxCloudItemDto? {
        if (id != null) {
            val response = TorboxApiClient.cloudTorrent(key, id)
            if (response.isSuccessful) return response.body?.data
            // TorBox answers an unknown id with an error of its own.
            val unknown = response.status == 404 || (response.body?.success == false && response.status !in listOf(401, 403, 429))
            return if (unknown) null else error("HTTP ${response.status}")
        }
        val response = TorboxApiClient.listCloudTorrents(key, fresh = true)
        if (!response.isSuccessful || response.body?.success == false) error("HTTP ${response.status}")
        return response.body?.data.orEmpty().firstOrNull { it.hash.equals(hash, ignoreCase = true) }
    }

    private fun cloudItem(item: TorboxCloudItemDto): CloudLibraryItem? =
        item.toCloudLibraryItem(DebridProviders.Torbox.id, DebridProviders.Torbox.displayName, CloudLibraryItemType.Torrent)

    private fun store(pending: List<TorboxPending>) {
        _pending.value = pending
        val profile = loadedProfile ?: return
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, file(profile), json.encodeToString(pending)) }
        checkInBackground(pending.isNotEmpty())
    }
}
