package com.nuvio.app.features.streams.useful

import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.ondemand.OnDemandStreams
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.tracking.PrivateViewing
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

@Serializable
internal data class AddonUse(
    val searches: List<SourceSearch> = emptyList(),
    /** By profile, then add-on. */
    val picks: Map<Int, Map<String, Int>> = emptyMap(),
) {
    fun reports(profileId: Int) = addonReports(searches.filter { it.profileId == profileId }, picks[profileId].orEmpty())
}

/** Which add-ons inside AIOStreams are worth having. Only for advice: nothing here changes a source list. Kept on this device. */
internal object AddonUsefulness {
    private const val FILE = "addon_usefulness.json"
    private const val MOST_PER_PROFILE = 60
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var loaded = false
    private val _state = MutableStateFlow(AddonUse())
    val state: StateFlow<AddonUse> = _state.asStateFlow()

    fun load() {
        scope.launch { lock.withLock { read() } }
    }

    /** Remembers an add-on's answer when it has AIOStreams' statistics in it. A title searched again replaces its last time. */
    fun searched(profileId: Int, addonId: String, type: String, videoId: String, season: Int?, episode: Int?, streams: List<StreamItem>) {
        if (streams.none { it.isNotice }) return
        val isMovie = type.equals("movie", true)
        if (!isMovie && !type.equals("series", true) && !type.equals("anime", true)) return
        scope.launch {
            if (PrivateViewing.isOn(profileId)) return@launch
            val id = OnDemandStreams.baseId(null, videoId)
            val meta = if (id.none(Char::isDigit)) null else MetaDetailsRepository.peek(type, id) ?: try {
                MetaDetailsRepository.fetch(type, id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val wanted = WantedVideo(
                names = listOfNotNull(meta?.name?.takeIf { it.isNotBlank() } ?: OnDemandStreams.titleHint(id).takeIf { it.isNotBlank() }),
                year = meta?.releaseInfo?.take(4)?.toIntOrNull(),
                isMovie = isMovie,
                season = season,
                episode = episode,
            )
            val search = searchOf(streams, wanted, "$addonId|$type|$videoId|$season|$episode", profileId, LiveTvClock.nowMs()) ?: return@launch
            change { use ->
                val (own, others) = use.searches.filterNot { it.profileId == profileId && it.key == search.key }.partition { it.profileId == profileId }
                use.copy(searches = others + (own + search).takeLast(MOST_PER_PROFILE))
            }
        }
    }

    /** A source was tapped: the best sign that its add-on is of use. */
    fun picked(profileId: Int, stream: StreamItem) {
        scope.launch {
            if (PrivateViewing.isOn(profileId)) return@launch
            change { use ->
                val names = use.searches.lastOrNull { it.profileId == profileId && it.key.startsWith(stream.addonId + "|") }?.pulls?.map { it.name }
                val name = names?.let { addonOf(stream, it) } ?: return@change use
                val own = use.picks[profileId].orEmpty()
                use.copy(picks = use.picks + (profileId to own + (name to (own[name] ?: 0) + 1)))
            }
        }
    }

    fun clear(profileId: Int) {
        scope.launch { change { use -> AddonUse(use.searches.filterNot { it.profileId == profileId }, use.picks - profileId) } }
    }

    fun clearLocalState() {
        scope.launch { change { AddonUse() } }
    }

    private suspend fun change(edit: (AddonUse) -> AddonUse) = lock.withLock {
        read()
        val changed = edit(_state.value)
        if (changed == _state.value) return@withLock
        _state.value = changed
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(changed)) }
    }

    private fun read() {
        if (loaded) return
        loaded = true
        _state.value = runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { json.decodeFromString<AddonUse>(it) } }.getOrNull() ?: AddonUse()
    }
}
