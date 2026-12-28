package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.insights.TitleFactsRepository
import com.nuvio.app.features.insights.WatchedTitle
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.search.TitleLookup
import kotlin.concurrent.Volatile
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class SagaTitle(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val banner: String? = null,
    val year: String? = null,
    /** Empty when it has none, null while nobody looked. */
    val logo: String? = null,
    /** For what is only a special of the show [id]: its number. */
    val special: Int? = null,
)

/** [title] is null when nobody knew it. */
@Serializable
internal data class SagaAnswer(
    val title: SagaTitle? = null,
    val askedAt: Long = 0L,
    /** How good the search was at the time: what it missed is asked again once it got better. */
    val search: Int = 0,
)

private const val SEARCH = 9

/** An older version took an OVA for one of the same name from years before. [key]: its [SagaStop.titleKey]. */
internal fun SagaAnswer.isOtherSpecial(key: String): Boolean {
    val year = title?.takeIf { it.special != null }?.year?.take(4)?.toIntOrNull() ?: return false
    return key.split('|').getOrNull(1)?.toIntOrNull()?.let { kotlin.math.abs(it - year) > 2 } == true
}

/** Whether a series called [name] is this film: a short name without a year could just as well be the show it belongs to. */
internal fun SagaStop.isEpisodic(name: String, releaseInfo: String?): Boolean =
    names.any { plainTitle(it) == plainTitle(name) } && (!releaseInfo.isNullOrBlank() || name.split(' ').count { word -> word.any(Char::isLetterOrDigit) } >= 4)

/** Finds the titles of a saga in the user's own add-ons (or TMDB) and remembers them on this device. */
internal object SagaTitles {
    private const val FILE = "saga_titles.json"
    private const val ORDERS_FILE = "saga_orders.json"
    private const val PLAYING_FILE = "saga_playing.json"
    private const val AT_ONCE = 4
    private const val SPECIALS_OF = 12
    private const val ASK_AGAIN_MS = 3 * 24 * 3_600_000L
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val loadLock = Mutex()
    @Volatile private var loaded = false
    private val _answers = MutableStateFlow<Map<String, SagaAnswer>>(emptyMap())

    /** By [SagaStop.titleKey]. */
    val answers: StateFlow<Map<String, SagaAnswer>> = _answers.asStateFlow()
    private val _orders = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The order picked for each saga, by its id. */
    val orders: StateFlow<Map<String, String>> = _orders.asStateFlow()

    private val _playing = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The saga each profile played last, by the profile's number. */
    val playing: StateFlow<Map<String, String>> = _playing.asStateFlow()

    /** Reads what is remembered, without asking anyone. */
    suspend fun load() = withContext(Dispatchers.Default) {
        if (loaded) return@withContext
        loadLock.withLock {
            if (loaded) return@withLock
            // Specials found before 9 can have the picture of another one.
            _answers.value = read<Map<String, SagaAnswer>>(FILE).orEmpty()
                .filterNot { (key, answer) -> answer.isOtherSpecial(key) || (answer.title?.special != null && answer.search < SEARCH) }
            _orders.value = read<Map<String, String>>(ORDERS_FILE).orEmpty()
            _playing.value = read<Map<String, String>>(PLAYING_FILE).orEmpty()
            TitleFactsRepository.load(emptyList()) {}
            loaded = true
        }
    }

    private suspend inline fun <reified T> read(file: String): T? =
        LiveTvFiles.readSmall(LiveTvDirs.STATE, file)?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }

    suspend fun pick(saga: Saga, order: SagaOrder) = withContext(Dispatchers.Default) {
        load()
        _orders.update { it + (saga.id to order.name) }
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, ORDERS_FILE, json.encodeToString(_orders.value)) }
        Unit
    }

    suspend fun setPlaying(profileId: Int, sagaId: String) = withContext(Dispatchers.Default) {
        load()
        if (_playing.value[profileId.toString()] == sagaId) return@withContext
        _playing.update { it + (profileId.toString() to sagaId) }
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, PLAYING_FILE, json.encodeToString(_playing.value)) }
        Unit
    }

    /**
     * Looks up what isn't known of [stops], in their order. Each shows as soon as a few are found.
     * What has no page of its own is looked for among the specials of the shows in [line].
     */
    suspend fun find(stops: List<SagaStop>, episodes: Boolean = true, line: List<SagaStop> = stops) = withContext(Dispatchers.Default) {
        load()
        lock.withLock {
            val now = LiveTvClock.nowMs()
            val asked = stops.distinctBy { it.titleKey }
                .filter { stop ->
                    val answer = _answers.value[stop.titleKey]
                    answer == null || (answer.title == null && answer.search < SEARCH) || (answer.title?.poster == null && now - answer.askedAt > ASK_AGAIN_MS)
                }
            asked.chunked(AT_ONCE).forEach { batch ->
                val found = coroutineScope { batch.map { async { it.titleKey to look(it) } }.awaitAll() }
                // Only findSpecials below says that nobody has it. When that is cut short, it is asked again.
                val new = found.mapNotNull { (key, answer) -> answer?.let { key to if (it.title == null) it.copy(search = SEARCH - 1) else it } }
                if (new.isEmpty()) return@forEach
                // What was found before isn't lost when it can't be found this time.
                _answers.update { known -> known + new.map { (key, answer) -> key to answer.copy(title = answer.title ?: known[key]?.title) } }
                runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_answers.value)) }
            }
            findSpecials(asked, line)
        }
        if (!episodes) return@withContext
        // How many episodes the shows have, which says how much of them was watched.
        val shows = stops.mapNotNull { _answers.value[it.titleKey]?.title }.filter { it.type.isEpisodicType() }.distinctBy { it.id }
        TitleFactsRepository.load(shows.map { WatchedTitle(it.id, it.type, 0) }) {}
    }

    private suspend fun findSpecials(asked: List<SagaStop>, line: List<SagaStop>) {
        val (shows, films) = asked.filter { stop -> _answers.value[stop.titleKey]?.let { it.title == null && it.search < SEARCH } == true }.partition { it.isShow }
        val unknown = shows.associate { it.titleKey to SagaAnswer(null, LiveTvClock.nowMs(), SEARCH) }
        val found = unknown + specialsFor(films, line)
        if (found.isEmpty()) return
        _answers.update { it + found }
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_answers.value)) }
    }

    private suspend fun specialsFor(lost: List<SagaStop>, line: List<SagaStop>): Map<String, SagaAnswer> {
        if (lost.isEmpty()) return emptyMap()
        val shows = line.filter { it.isShow }.mapNotNull { stop -> _answers.value[stop.titleKey]?.title?.let { stop to it } }
            .filter { (_, show) -> show.special == null && show.type.isEpisodicType() }.distinctBy { (_, show) -> show.id }.take(SPECIALS_OF)
        val details = coroutineScope { shows.map { (stop, show) -> async { Triple(stop, show, showDetails(show)) } }.awaitAll() }
        // A show that didn't answer may be the one: then these are looked up again next time.
        val complete = details.all { it.third != null } && line.none { it.isShow && _answers.value[it.titleKey] == null }
        val byYear = details.map { (its, show, meta) -> show to specialsByYear(lost, meta?.specials().orEmpty(), its, line) }
        return lost.associate { stop ->
            val title = details.firstNotNullOfOrNull { (its, show, meta) -> meta?.let { specialFor(stop, it.specials(), its) }?.let { show.withSpecial(it, stop.name) } }
                ?: byYear.firstNotNullOfOrNull { (show, found) -> found[stop.titleKey]?.let { show.withSpecial(it, stop.name) } }
            stop.titleKey to SagaAnswer(title, LiveTvClock.nowMs(), if (title != null || complete) SEARCH else SEARCH - 1)
        }
    }

    /** Finds the logo of [stop], which only the details of a title have. */
    suspend fun findLogo(stop: SagaStop) = withContext(Dispatchers.Default) {
        find(listOf(stop), episodes = false)
        val title = _answers.value[stop.titleKey]?.title ?: return@withContext
        if (title.logo != null) return@withContext
        val meta = try {
            MetaDetailsRepository.fetch(type = title.type, id = title.id, cacheResult = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return@withContext
        lock.withLock {
            _answers.update { known ->
                val answer = known[stop.titleKey]?.takeIf { it.title?.id == title.id } ?: return@update known
                known + (stop.titleKey to answer.copy(title = answer.title?.copy(logo = meta.logo.orEmpty())))
            }
            runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_answers.value)) }
        }
        Unit
    }

    /** The user picked [title] for [stop], so it isn't looked up. */
    suspend fun know(stop: SagaStop, title: MetaPreview) = know(stop, title.toSagaTitle())

    suspend fun know(stop: SagaStop, title: SagaTitle) = withContext(Dispatchers.Default) {
        load()
        _answers.update { it + (stop.titleKey to SagaAnswer(title, LiveTvClock.nowMs())) }
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(_answers.value)) }
        Unit
    }

    /** Null when nobody answered: asked again next time. */
    private suspend fun look(stop: SagaStop): SagaAnswer? = try {
        val (match, answered) = TitleLookup.identify(stop.names, stop.isShow, stop.year, yearIsFirst = true)
            .let { found -> if (found.first != null || stop.isShow) found else episodic(stop) to found.second }
        if (match == null && !answered) null else SagaAnswer(match?.toSagaTitle(), LiveTvClock.nowMs(), SEARCH)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** Anime add-ons list an OVA or special as a series of its own. */
    private suspend fun episodic(stop: SagaStop): MetaPreview? =
        TitleLookup.identify(stop.names, series = true, year = stop.year, yearIsFirst = true).first?.takeIf { stop.isEpisodic(it.name, it.releaseInfo) }

    private fun MetaPreview.toSagaTitle() = SagaTitle(id, type, name, poster, banner ?: landscapePoster, releaseInfo, logo?.takeIf { it.isNotBlank() })
}
