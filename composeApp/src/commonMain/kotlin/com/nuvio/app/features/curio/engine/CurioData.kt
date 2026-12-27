package com.nuvio.app.features.curio.engine

import com.nuvio.app.features.curio.CurioStateRepository
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What Curio keeps for each profile. Apart from [CurioPicksStore], so removing a profile doesn't start the engine for
 * someone who never opened Curio.
 */
internal object CurioData {
    private val lock = SynchronizedObject()
    private val eventLogs = HashMap<Int, CurioEvents>()

    private val _resets = MutableStateFlow(0)
    /** Goes up whenever saved data was thrown away, so the engine reads it again. */
    val resets: StateFlow<Int> = _resets.asStateFlow()

    fun picksFile(profileId: Int): CurioFile = CurioDeviceFolder.file("picks_$profileId.json")

    private fun eventsFile(profileId: Int): CurioFile = CurioDeviceFolder.file("events_$profileId.json")

    fun events(profileId: Int): CurioEvents = synchronized(lock) {
        eventLogs.getOrPut(profileId) { CurioEvents(eventsFile(profileId)) }
    }

    fun flushEvents() = synchronized(lock) { eventLogs.values.toList() }.forEach { it.flush() }

    fun removeProfile(profileId: Int) {
        synchronized(lock) { eventLogs.remove(profileId) }
        eventsFile(profileId).delete()
        picksFile(profileId).delete()
        reset { CurioStateRepository.forget(profileId) }
    }

    /** Sign-out: what is on disk goes with the rest of the account's storage. */
    fun clearLocalState() {
        synchronized(lock) { eventLogs.clear() }
        reset { CurioStateRepository.clearLocalState() }
    }

    /**
     * Counted before and after, so ratings that vanish here are never taken for ones the user cleared: those would be
     * removed from Trakt too.
     */
    private fun reset(forget: () -> Unit) {
        _resets.update { it + 1 }
        forget()
        _resets.update { it + 1 }
    }
}
