package com.nuvio.app.features.tracking

import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** While it is on, nothing a profile plays is remembered on this device or sent to a tracker. Never synced. */
internal object PrivateViewing {
    /** Shares the on-device storage of the torrent searches, in places no profile has. */
    private const val FIRST_SLOT = -300
    private val _on = MutableStateFlow<Map<Int, Boolean>>(emptyMap())

    /** By profile, for those that were asked about. */
    val on: StateFlow<Map<Int, Boolean>> = _on.asStateFlow()

    fun isOn(profileId: Int = ProfileRepository.activeProfileId): Boolean {
        _on.value[profileId]?.let { return it }
        val stored = runCatching { TorrentSearchStorage.load(FIRST_SLOT - profileId) }.getOrNull() == "on"
        _on.update { if (profileId in it) it else it + (profileId to stored) }
        return _on.value[profileId] == true
    }

    fun set(on: Boolean, profileId: Int = ProfileRepository.activeProfileId) {
        _on.update { it + (profileId to on) }
        runCatching { TorrentSearchStorage.save(FIRST_SLOT - profileId, if (on) "on" else null) }
    }

    fun removeProfile(profileId: Int) = set(false, profileId)

    fun clearLocalState() {
        _on.value = emptyMap()
    }
}
