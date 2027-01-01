package com.nuvio.app.features.datause

import com.nuvio.app.features.insights.localEpochDay
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.watchstats.watchStatsLocalDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal expect object DataUsePlatform {
    /** Where the app counts at all. */
    val available: Boolean

    /** What the phone counted for this app, sent and received. Null when it won't say. */
    fun phoneTotals(startMs: Long, endMs: Long): NetBytes?
}

/** How much data the app used, for everybody on this phone together. Amounts only: never what was played. */
internal object DataUsage {
    private const val FILE = "data_use.json"
    private const val NEW = "data_use.json.new"
    /** Android keeps its own numbers for about three months. */
    private const val PHONE_DAYS = 80
    /** A day's last numbers reach Android's count a while after midnight. */
    private const val SETTLED_MS = 3 * 3_600_000L
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var loaded = false
    private val _state = MutableStateFlow(DataUse())
    val state: StateFlow<DataUse> = _state.asStateFlow()

    suspend fun add(bytes: Map<DataKind, NetBytes>) {
        val today = localEpochDay(LiveTvClock.nowMs())
        val newDay = lock.withLock {
            read()
            val new = today !in _state.value.days
            save(_state.value.add(today, bytes))
            new
        }
        // Once a day is enough to never miss a day of the phone's own count.
        if (newDay) refresh()
    }

    /** Reads the phone's own count for the days it can still change. */
    fun refresh() {
        scope.launch {
            lock.withLock {
                read()
                save(_state.value.counted(LiveTvClock.nowMs(), PHONE_DAYS, SETTLED_MS, { ms ->
                    watchStatsLocalDay(ms).let { CountedDay(localEpochDay(it.startMs), it.startMs, it.nextStartMs) }
                }, DataUsePlatform::phoneTotals))
            }
        }
    }

    fun reset() {
        scope.launch { lock.withLock { read(); save(DataUse(since = LiveTvClock.nowMs(), filled = true)) } }
    }

    private fun save(use: DataUse) {
        if (use == _state.value) return
        _state.value = use
        // Written beside the old file first: an update can stop the app in the middle of it.
        runCatching {
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, NEW, json.encodeToString(use))
            LiveTvFiles.replace(LiveTvDirs.STATE, NEW, FILE)
        }
    }

    /** What is kept on the phone, for the next start. */
    internal fun saved(): DataUse? = listOf(FILE, NEW).firstNotNullOfOrNull { file ->
        runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, file)?.let { json.decodeFromString<DataUse>(it) } }.getOrNull()?.takeIf { it.since > 0 }
    }

    private fun read() {
        if (loaded) return
        loaded = true
        val saved = saved()
        if (saved != null) _state.value = saved else save(DataUse(since = LiveTvClock.nowMs()))
    }
}
