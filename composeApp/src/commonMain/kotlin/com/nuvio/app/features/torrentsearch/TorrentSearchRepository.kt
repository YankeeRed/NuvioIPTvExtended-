package com.nuvio.app.features.torrentsearch

import co.touchlab.kermit.Logger
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Holds keys: kept on this device and never synced. */
internal expect object TorrentSearchStorage {
    fun load(profileId: Int): String?
    fun save(profileId: Int, payload: String?)
    fun clear()
}

/** The active profile's torrent searches. */
internal object TorrentSearchRepository {
    private val log = Logger.withTag("TorrentSearchRepository")
    private val json = Json { ignoreUnknownKeys = true }
    private val _sources = MutableStateFlow<List<TorrentSearchSource>>(emptyList())
    val sources: StateFlow<List<TorrentSearchSource>> = _sources.asStateFlow()
    private var loadedProfile: Int? = null

    fun ensureLoaded() {
        val profileId = ProfileRepository.activeProfileId
        if (loadedProfile == profileId) return
        loadedProfile = profileId
        _sources.value = runCatching {
            TorrentSearchStorage.load(profileId)?.let { json.decodeFromString<List<TorrentSearchSource>>(it) }.orEmpty()
        }.onFailure { log.w { "Could not read the torrent searches: ${it::class.simpleName}" } }.getOrDefault(emptyList())
    }

    fun onProfileChanged() {
        loadedProfile = null
        ensureLoaded()
    }

    fun save(source: TorrentSearchSource) {
        ensureLoaded()
        val known = _sources.value
        store(if (known.any { it.id == source.id }) known.map { if (it.id == source.id) source else it } else known + source)
    }

    fun remove(id: String) {
        ensureLoaded()
        store(_sources.value.filterNot { it.id == id })
    }

    fun removeProfile(profileId: Int) {
        runCatching { TorrentSearchStorage.save(profileId, null) }
        if (loadedProfile == profileId) {
            loadedProfile = null
            _sources.value = emptyList()
        }
    }

    fun clearLocalState() {
        runCatching { TorrentSearchStorage.clear() }
        forget()
    }

    /** Reads them again the next time. What is stored stays. */
    fun forget() {
        loadedProfile = null
        _sources.value = emptyList()
    }

    private fun store(sources: List<TorrentSearchSource>) {
        _sources.value = sources
        val profileId = loadedProfile ?: return
        runCatching { TorrentSearchStorage.save(profileId, if (sources.isEmpty()) null else json.encodeToString(sources)) }
            .onFailure { log.w { "Could not save the torrent searches: ${it::class.simpleName}" } }
    }
}
