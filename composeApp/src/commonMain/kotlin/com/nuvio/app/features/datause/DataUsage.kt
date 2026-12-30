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
                val now = LiveTvClock.nowMs()
                var use = _state.value
                var day = watchStatsLocalDay(now)
                repeat(PHONE_DAYS) {
                    val key = localEpochDay(day.startMs)
                    if (day.nextStartMs > use.since && use.days[key]?.closed != true) {
                        DataUsePlatform.phoneTotals(maxOf(day.startMs, use.since), minOf(day.nextStartMs, now))
                            ?.let { use = use.withPhone(key, it, closed = now > day.nextStartMs + SETTLED_MS) }
                    }
                    day = watchStatsLocalDay(day.startMs - 1)
                }
                save(use)
            }
        }
    }

    fun reset() {
        scope.launch { lock.withLock { read(); save(DataUse(since = LiveTvClock.nowMs())) } }
    }

    private fun save(use: DataUse) {
        if (use == _state.value) return
        _state.value = use
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(use)) }
    }

    private fun read() {
        if (loaded) return
        loaded = true
        val saved = runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { json.decodeFromString<DataUse>(it) } }.getOrNull()
        if (saved != null && saved.since > 0) _state.value = saved else save(DataUse(since = LiveTvClock.nowMs()))
    }
}
