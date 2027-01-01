package com.nuvio.app.features.downloads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** A download that runs or waits for its turn. [order]: the lowest goes first. */
internal class DownloadPlace(val itemId: String, val order: Long)

internal data class DownloadLine(val running: List<DownloadPlace> = emptyList(), val waiting: List<DownloadPlace> = emptyList()) {
    fun isWaiting(itemId: String): Boolean = waiting.any { it.itemId == itemId } && running.none { it.itemId == itemId }
}

/** Lets only so many downloads run at the same time; the others wait in the order they were added. */
internal open class DownloadSlots {
    /** How many may run at once; 0 is no limit. A lower number doesn't stop those that are running. */
    val limit = MutableStateFlow(0)
    private val _line = MutableStateFlow(DownloadLine())
    val line: StateFlow<DownloadLine> = _line.asStateFlow()

    /** [onLine] is told when this download starts to wait, and when its wait is over. */
    suspend fun <T> withSlot(itemId: String, order: Long, onLine: () -> Unit = {}, block: suspend () -> T): T {
        val place = DownloadPlace(itemId, order)
        _line.update { it.copy(waiting = it.waiting + place) }
        try {
            if (!start(place)) {
                onLine()
                combine(_line, limit) { _, _ -> }.first { start(place) }
                onLine()
            }
            return block()
        } finally {
            _line.update { DownloadLine(it.running.filter { other -> other !== place }, it.waiting.filter { other -> other !== place }) }
        }
    }

    private fun start(place: DownloadPlace): Boolean {
        while (true) {
            val now = _line.value
            val most = limit.value
            if (most > 0 && (now.running.size >= most || now.waiting.minByOrNull { it.order } !== place)) return false
            if (_line.compareAndSet(now, DownloadLine(now.running + place, now.waiting.filter { it !== place }))) return true
        }
    }
}

/** Movies, shows and files from the Downloads page. */
internal object DownloadQueue : DownloadSlots()

/** Why a download that goes on by itself had to ask again, by its id. Gone once its source answers. */
internal object DownloadRetries {
    private val _reasons = MutableStateFlow<Map<String, String>>(emptyMap())
    val reasons: StateFlow<Map<String, String>> = _reasons.asStateFlow()

    fun set(itemId: String, reason: String?) = _reasons.update { if (reason == null) it - itemId else it + (itemId to reason) }
}

/** The most the slider in Settings › Downloads goes to before No limit. */
internal const val MAX_ACTIVE_DOWNLOADS = 10
