package com.nuvio.app.features.insights

import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.watched.releasedMainSeasonEpisodes
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Lengths and genres of watched titles, kept on this device so each is only asked for once. */
internal object TitleFactsRepository {
    private const val FILE = "title_facts.json"
    private const val AT_ONCE = 4
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private var loaded = false
    private val _facts = MutableStateFlow<Map<String, TitleFacts>>(emptyMap())
    val facts: StateFlow<Map<String, TitleFacts>> = _facts.asStateFlow()

    /** Gets what is missing for [titles]; [onProgress] is told how many titles are done. */
    suspend fun load(titles: List<WatchedTitle>, onProgress: (Int) -> Unit) = withContext(Dispatchers.Default) {
        lock.withLock {
            if (!loaded) {
                _facts.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)
                    ?.let { runCatching { json.decodeFromString<Map<String, TitleFacts>>(it) }.getOrNull() }.orEmpty()
                loaded = true
            }
            val now = EpisodeReleaseDatePlatform.nowEpochMs()
            val missing = titles.filter { title -> _facts.value[title.key]?.isOld(title.isShow, now) != false }
            var done = titles.size - missing.size
            onProgress(done)
            missing.chunked(AT_ONCE).forEach { batch ->
                val found = coroutineScope { batch.map { async { it.key to fetch(it) } }.awaitAll() }
                val new = found.mapNotNull { (key, fact) -> fact?.let { key to it } }
                if (new.isNotEmpty()) {
                    _facts.update { it + new }
                    runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_facts.value)) }
                }
                done += batch.size
                onProgress(done)
            }
        }
    }

    private suspend fun fetch(title: WatchedTitle): TitleFacts? = try {
        MetaDetailsRepository.fetch(type = title.type, id = title.id, cacheResult = false)?.let { meta ->
            factsOf(meta, meta.releasedMainSeasonEpisodes(CurrentDateProvider.todayIsoDate()), EpisodeReleaseDatePlatform.nowEpochMs())
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}
