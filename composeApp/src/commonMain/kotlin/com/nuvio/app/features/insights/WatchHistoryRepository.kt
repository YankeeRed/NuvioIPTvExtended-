package com.nuvio.app.features.insights

import co.touchlab.kermit.Logger
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchstats.watchStatsLocalDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A profile's saved months, by "2026-12". */
internal data class WatchHistory(val months: Map<String, HistoryMonth> = emptyMap()) {
    val plays: List<WatchPlay> by lazy { months.entries.sortedBy { it.key }.flatMap { it.value.plays } }
    val titles: Map<String, HistoryTitle> by lazy { months.entries.sortedBy { it.key }.fold(emptyMap()) { all, month -> all + month.value.titles } }
}

/** Keeps by itself what each profile watches, on this device: every film and episode the player plays. */
internal object WatchHistoryRepository {
    private const val PREFIX = "watch_history_"
    private const val NEW = ".new"
    private val log = Logger.withTag("WatchHistory")
    private val json = Json { ignoreUnknownKeys = true }

    // One thing at a time and in order, so nothing here needs a lock.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val _histories = MutableStateFlow<Map<Int, WatchHistory>>(emptyMap())

    /** By profile; a profile is missing until [open] has read it. */
    val histories: StateFlow<Map<Int, WatchHistory>> = _histories.asStateFlow()

    fun open(profileId: Int) = run { read(profileId) }

    /** Where the player is with [entry], told once a minute and when it stops. */
    fun record(profileId: Int, entry: WatchProgressEntry) {
        if (profileId <= 0 || entry.parentMetaType == CloudLibraryContentType || entry.contentType == CloudLibraryContentType) return
        val title = HistoryTitle(entry.parentMetaId, HistoryTitle.typeOf(entry.parentMetaType), entry.title, entry.poster)
        val now = WatchPlay(
            title = title.key, videoId = entry.videoId, season = entry.seasonNumber, episode = entry.episodeNumber,
            episodeTitle = entry.episodeTitle?.takeIf { it.isNotBlank() }, startedAtMs = entry.lastUpdatedEpochMs, endedAtMs = entry.lastUpdatedEpochMs,
            positionMs = entry.lastPositionMs, durationMs = entry.durationMs, finished = entry.isCompleted,
            source = entry.providerName?.takeIf { it.isNotBlank() },
        )
        run { change(profileId, now, title) { last -> continued(last, now) ?: now } }
    }

    /** What another player app watched of [session], known only once it is closed. */
    fun addTime(session: WatchProgressPlaybackSession, watchedMs: Long) {
        if (watchedMs <= 0 || com.nuvio.app.features.tracking.PrivateViewing.isOn(session.profileId)) return
        run {
            val history = read(session.profileId)
            val last = history.plays.lastOrNull()?.takeIf { it.videoId == session.videoId } ?: return@run
            change(session.profileId, last, null) { it?.copy(watchedMs = it.watchedMs + watchedMs, startedAtMs = it.startedAtMs - watchedMs) ?: last }
        }
    }

    fun removeTitle(profileId: Int, key: String) = removeWhere(profileId) { it.title == key }

    fun removePlay(profileId: Int, play: WatchPlay) = removeWhere(profileId) { it == play }

    /** Everything saved for the profile, once what is being written now is done. */
    suspend fun snapshot(profileId: Int): WatchHistory = withContext(scope.coroutineContext.minusKey(Job)) { read(profileId) }

    /** Adds what a backup has and this device doesn't. Returns how many plays were added. */
    suspend fun merge(profileId: Int, months: Map<String, HistoryMonth>): Int = withContext(scope.coroutineContext.minusKey(Job)) {
        var added = 0
        months.forEach { (name, saved) ->
            val own = read(profileId).months[name] ?: HistoryMonth()
            val merged = mergedMonth(own, saved)
            if (merged.plays.size == own.plays.size) return@forEach
            added += merged.plays.size - own.plays.size
            save(profileId, name, merged)
        }
        added
    }

    fun forget(profileId: Int) = run {
        files(profileId).forEach { LiveTvFiles.delete(LiveTvDirs.STATE, it) }
        _histories.update { it + (profileId to WatchHistory()) }
    }

    fun forgetAll() = run {
        LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith(PREFIX) }.forEach { LiveTvFiles.delete(LiveTvDirs.STATE, it) }
        _histories.value = emptyMap()
    }

    private fun run(action: () -> Unit) {
        scope.launch { runCatching(action).onFailure { log.w(it) { "Couldn't update the watch history" } } }
    }

    private fun removeWhere(profileId: Int, remove: (WatchPlay) -> Boolean) = run {
        read(profileId).months.forEach { (name, month) ->
            val kept = month.plays.filterNot(remove)
            if (kept.size != month.plays.size) {
                val used = kept.mapTo(HashSet()) { it.title }
                save(profileId, name, HistoryMonth(month.titles.filterKeys { it in used }, kept))
            }
        }
    }

    private fun change(profileId: Int, now: WatchPlay, title: HistoryTitle?, change: (WatchPlay?) -> WatchPlay) {
        val history = read(profileId)
        val newest = history.months.filterValues { it.plays.isNotEmpty() }.maxByOrNull { it.key }
        val last = newest?.value?.plays?.lastOrNull()
        val next = change(last)
        val carriesOn = last != null && next.videoId == last.videoId && (next.startedAtMs == last.startedAtMs || title == null)
        // A sitting stays in the month it began in.
        val name = if (carriesOn) newest!!.key else watchStatsLocalDay(now.startedAtMs).key.take(7)
        val month = history.months[name] ?: HistoryMonth()
        save(
            profileId, name,
            HistoryMonth(
                titles = if (title == null) month.titles else month.titles + (title.key to title.copy(poster = title.poster ?: month.titles[title.key]?.poster)),
                plays = (if (carriesOn) month.plays.dropLast(1) else month.plays) + next,
            ),
        )
    }

    private fun save(profileId: Int, name: String, month: HistoryMonth) {
        val file = "$PREFIX${profileId}_$name.json"
        val text = json.encodeToString(month)
        // Never half a file, should the app be stopped just now.
        LiveTvFiles.writeSmall(LiveTvDirs.STATE, "$file$NEW", text)
        LiveTvFiles.replace(LiveTvDirs.STATE, "$file$NEW", file)
        _histories.update { all -> all + (profileId to WatchHistory(all[profileId]?.months.orEmpty() + (name to month))) }
    }

    private fun files(profileId: Int) = LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith("$PREFIX${profileId}_") && it.endsWith(".json") }

    private fun read(profileId: Int): WatchHistory {
        _histories.value[profileId]?.let { return it }
        // Stopped between taking away the old file and naming the new one.
        LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith("$PREFIX${profileId}_") && it.endsWith(".json$NEW") }.forEach { new ->
            val file = new.removeSuffix(NEW)
            if (!LiveTvFiles.exists(LiveTvDirs.STATE, file)) LiveTvFiles.replace(LiveTvDirs.STATE, new, file)
        }
        val months = files(profileId).mapNotNull { file ->
            val month = LiveTvFiles.readSmall(LiveTvDirs.STATE, file)?.let { runCatching { json.decodeFromString<HistoryMonth>(it) }.getOrNull() }
            month?.let { file.removePrefix("$PREFIX${profileId}_").removeSuffix(".json") to it }
        }.toMap()
        return WatchHistory(months).also { history -> _histories.update { it + (profileId to history) } }
    }
}
