package com.nuvio.app.features.cloud

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CloudSourceState(
    /** Files already in the cloud are listed as sources. */
    val inSources: Boolean = true,
    /** Season packs come before single episodes. */
    val packsFirst: Boolean = false,
)

/** How sources use what is already in the cloud. Kept on this device. */
internal object CloudSourceSettings {
    private const val FILE = "cloud_sources.json"
    private val json = Json { ignoreUnknownKeys = true }
    private val _state by lazy {
        MutableStateFlow(
            runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { json.decodeFromString<CloudSourceState>(it) } }.getOrNull()
                ?: CloudSourceState(),
        )
    }
    val state: StateFlow<CloudSourceState> get() = _state

    fun update(change: (CloudSourceState) -> CloudSourceState) {
        val changed = change(_state.value)
        _state.value = changed
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(changed)) }
    }
}
