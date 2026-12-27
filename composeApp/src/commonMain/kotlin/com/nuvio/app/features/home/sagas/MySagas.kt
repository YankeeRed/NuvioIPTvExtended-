package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A part and its stops, each written as "Title (2008)" or "Show (2011) show S1-2". */
@Serializable
internal data class WrittenPart(val name: String = "", val stops: List<String> = emptyList())

@Serializable
internal data class WrittenOrder(val name: String = "", val parts: List<WrittenPart> = emptyList())

/** A saga the user made: with Gemini's help, by hand, or both. */
@Serializable
internal data class MySaga(
    val id: String = "",
    val name: String = "",
    val short: String = "",
    val color: Long = SagaColors.first(),
    val orders: List<WrittenOrder> = emptyList(),
    /** Titles taken out by hand, so an update doesn't bring them back. */
    val removed: Set<String> = emptySet(),
    /** What the user asked Gemini for besides the name, like "without the OVAs". */
    val wish: String = "",
)

internal val SagaColors = listOf(0xFFE5484D, 0xFFE8743B, 0xFFE2B93B, 0xFF55B76A, 0xFF2FB5C7, 0xFF3E8EF7, 0xFF9C6ADE, 0xFFC2556B)

internal fun sagaStopOrNull(line: String): SagaStop? = runCatching { parseSagaStop(line.trim()) }.getOrNull()

/** The way [parseSagaStop] reads it. */
internal val SagaStop.line: String
    get() = names.joinToString(" / ") + " ($year)" + (if (isShow) " show" else "") + seasons?.let {
        " S${it.first}" + if (openEnded) "+" else if (it.last != it.first) "-${it.last}" else ""
    }.orEmpty() + episodes?.let {
        " E${it.first}" + if (it.last == SagaStop.LAST_EPISODE) "+" else if (it.last != it.first) "-${it.last}" else ""
    }.orEmpty()

/** Null while there is nothing on its line. */
internal fun MySaga.toSaga(): Saga? {
    val lines = orders.map { order ->
        SagaOrder(order.name, order.parts.map { part -> SagaPart(part.name.ifBlank { name }, part.stops.mapNotNull(::sagaStopOrNull)) }.filter { it.stops.isNotEmpty() })
    }.filter { it.stops.isNotEmpty() }
    return if (lines.isEmpty()) null else Saga(id, name, short.ifBlank { shortName(name) }, color, lines)
}

/** "Universal Century" → "UC", "Monogatari" → "MON" */
internal fun shortName(name: String): String {
    val words = name.split(' ', '-', ':').filter { word -> word.any(Char::isLetterOrDigit) }
    return (if (words.size > 1) words.take(4).joinToString("") { word -> word.first(Char::isLetterOrDigit).toString() } else words.firstOrNull().orEmpty().take(3)).uppercase()
}

/**
 * What came from an AI, made safe to use: stops it wrote wrong and doubles are left out, and an order that
 * is the same as an earlier one too.
 */
internal fun MySaga.tidied(): MySaga = withSeasonsSorted().withoutDoubles()

private fun MySaga.withoutDoubles(): MySaga {
    val seenOrders = mutableSetOf<List<String>>()
    val names = mutableSetOf<String>()
    val tidy = orders.mapNotNull { order ->
        val seen = mutableSetOf<String>()
        val parts = order.parts.map { part ->
            part.copy(name = part.name.trim(), stops = part.stops.mapNotNull(::sagaStopOrNull).filter { seen.add(it.key) }.map { it.line })
        }.filter { it.stops.isNotEmpty() }
        val name = order.name.trim().ifEmpty { "Release order" }
        if (parts.isEmpty() || !names.add(name) || !seenOrders.add(parts.flatMap { it.stops })) null else WrittenOrder(name, parts)
    }
    return copy(name = name.trim(), short = short.trim().take(5), orders = tidy)
}

internal val MySaga.stops: List<SagaStop> get() = orders.flatMap { it.parts }.flatMap { it.stops }.mapNotNull(::sagaStopOrNull).distinctBy { it.key }

private fun MySaga.mapOrder(index: Int, change: (WrittenOrder) -> WrittenOrder) =
    copy(orders = orders.mapIndexed { i, order -> if (i == index) change(order) else order })

/** Moves a stop one place up (-1) or down (1) in one order; past the end of a part it goes to the next. */
internal fun MySaga.moved(order: Int, part: Int, stop: Int, by: Int): MySaga = mapOrder(order) { written ->
    val parts = written.parts.map { it.stops.toMutableList() }
    val line = parts[part].removeAt(stop)
    when {
        stop + by in 0..parts[part].size -> parts[part].add(stop + by, line)
        by < 0 && part > 0 -> parts[part - 1].add(line)
        by > 0 && part < parts.lastIndex -> parts[part + 1].add(0, line)
        else -> parts[part].add(stop, line)
    }
    written.copy(parts = written.parts.mapIndexed { i, old -> old.copy(stops = parts[i]) })
}

/** Takes stops off the line, out of every order. */
internal fun MySaga.without(stops: Collection<SagaStop>): MySaga {
    val keys = stops.map { it.key }.toSet()
    return copy(
        orders = orders.map { order ->
            order.copy(parts = order.parts.map { part -> part.copy(stops = part.stops.filterNot { sagaStopOrNull(it)?.key in keys }) })
        },
        removed = removed + keys,
    )
}

/**
 * Makes [stop] stand for these [episodes] of its show, or for all of it with null. The rest of the show stays on the
 * list: parts next to it follow, and where there are none the episodes left over get a stop of their own.
 */
internal fun MySaga.withEpisodes(stop: SagaStop, episodes: IntRange?): MySaga = copy(orders = orders.map { order ->
    fun read(line: String) = sagaStopOrNull(line)?.takeIf { it.titleKey == stop.titleKey }
    val listed = order.parts.flatMap { it.stops }.mapNotNull(::read)
    if (listed.none { it.key == stop.key }) return@map order
    fun piece(range: IntRange?) = stop.copy(seasons = null, episodes = range).line
    fun pieces(vararg ranges: IntRange) = ranges.filterNot { it.isEmpty() }.map(::piece)
    val old = stop.episodes ?: 1..SagaStop.LAST_EPISODE
    // A show that was whole or cut into seasons is cut anew.
    val others = if (stop.episodes == null) emptyList() else listed.filter { it.key != stop.key }.mapNotNull { it.episodes }
    fun pieceOf(other: SagaStop): List<String> {
        val its = other.episodes
        return when {
            episodes == null -> if (other.key == stop.key) listOf(piece(null)) else emptyList()
            other.key == stop.key -> pieces(
                if (others.any { it.last == old.first - 1 }) IntRange.EMPTY else old.first..minOf(old.last, episodes.first - 1),
                episodes,
                if (others.any { it.first == old.last + 1 }) IntRange.EMPTY else maxOf(old.first, episodes.last + 1)..old.last,
            )
            stop.episodes == null -> emptyList()
            its == null -> listOf(other.line)
            its.first > old.last -> pieces((if (its.first == old.last + 1) episodes.last + 1 else maxOf(its.first, episodes.last + 1))..its.last)
            its.last < old.first -> pieces(its.first..(if (its.last == old.first - 1) episodes.first - 1 else minOf(its.last, episodes.first - 1)))
            else -> listOf(other.line)
        }
    }
    order.copy(parts = order.parts.map { part -> part.copy(stops = part.stops.flatMap { line -> read(line)?.let(::pieceOf) ?: listOf(line) }) })
})

/** Puts [stop] at the end of every order that doesn't have it. */
internal fun MySaga.plus(stop: SagaStop): MySaga = copy(
    orders = orders.ifEmpty { listOf(WrittenOrder("My order", listOf(WrittenPart()))) }.map { order ->
        if (order.parts.any { part -> part.stops.any { sagaStopOrNull(it)?.key == stop.key } }) return@map order
        val parts = order.parts.ifEmpty { listOf(WrittenPart()) }
        order.copy(parts = parts.dropLast(1) + parts.last().let { it.copy(stops = it.stops + stop.line) })
    },
    removed = removed - stop.key,
)

/**
 * Adds the titles of [fresh] that aren't here yet, each behind the one it follows there. What was changed or
 * taken out by hand stays that way.
 */
internal fun MySaga.updatedWith(fresh: MySaga): MySaga {
    // The same title can be dated a year apart, and shows can be cut into seasons differently.
    val known = stops.map { it.names.map(::plainTitle) to it } + removed.mapNotNull { key ->
        val (name, year, kind) = key.split('|').takeIf { it.size >= 3 } ?: return@mapNotNull null
        year.toIntOrNull()?.let { listOf(name) to SagaStop(listOf(name), it, kind == "show") }
    }
    fun knownAs(stop: SagaStop) = known.firstOrNull { (names, other) ->
        other.isShow == stop.isShow && kotlin.math.abs(other.year - stop.year) <= 1 && stop.names.any { plainTitle(it) in names }
    }?.second
    fun key(line: String) = sagaStopOrNull(line)?.key
    return copy(
        orders = orders.map { order ->
            val source = fresh.orders.firstOrNull { it.name.equals(order.name, ignoreCase = true) } ?: fresh.orders.firstOrNull() ?: return@map order
            val parts = order.parts.map { it.stops.toMutableList() }
            if (parts.isEmpty()) return@map order
            var before: String? = null
            source.parts.flatMap { it.stops }.mapNotNull(::sagaStopOrNull).forEach { stop ->
                fun placeOf(key: String?) = parts.firstOrNull { stops -> stops.any { key(it) == key } }
                val old = if (placeOf(stop.key) != null) stop else knownAs(stop)
                if (old == null) {
                    val part = placeOf(before)
                    if (part != null) part.add(part.indexOfFirst { key(it) == before } + 1, stop.line) else parts.first().add(0, stop.line)
                }
                // One that was taken out isn't there to follow.
                val now = (old ?: stop).key
                if (placeOf(now) != null) before = now
            }
            order.copy(parts = order.parts.mapIndexed { i, old -> old.copy(stops = parts[i]) })
        },
    )
}

/** What the row on Home shows: everything but the [hidden] ones. */
internal fun <T> shownSagas(sagas: List<Pair<Saga, T>>, hidden: Set<String>): List<Pair<Saga, T>> = sagas.filterNot { it.first.id in hidden }

/** The sagas made in the active profile, and the ones it took off Home, kept on this device. */
internal object MySagas {
    private const val PREFIX = "my_sagas_"
    private const val HIDDEN_PREFIX = "my_sagas_hidden_"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Mutex()
    private var openProfile: Int? = null
    private val _sagas = MutableStateFlow<List<MySaga>?>(null)

    /** Null until they were read. */
    val sagas: StateFlow<List<MySaga>?> = _sagas.asStateFlow()

    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    /** Ids of the sagas taken off Home, built in or not. Read before [sagas]. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    suspend fun open(profileId: Int) = withContext(Dispatchers.Default) { lock.withLock { read(profileId) } }

    suspend fun save(saga: MySaga) = change { known -> if (known.any { it.id == saga.id }) known.map { if (it.id == saga.id) saga else it } else listOf(saga) + known }

    suspend fun remove(id: String) = change { known -> known.filterNot { it.id == id } }

    /** Takes sagas off Home, or puts them back. */
    suspend fun setHidden(ids: Collection<String>, hide: Boolean) = withContext(Dispatchers.Default) {
        lock.withLock {
            val profileId = ProfileRepository.activeProfileId
            read(profileId)
            val new = if (hide) _hidden.value + ids else _hidden.value - ids.toSet()
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, hiddenFile(profileId), json.encodeToString(new))
            _hidden.value = new
        }
    }

    private fun read(profileId: Int) {
        if (openProfile == profileId) return
        _hidden.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, hiddenFile(profileId))
            ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }.orEmpty()
        _sagas.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, file(profileId))
            ?.let { runCatching { json.decodeFromString<List<MySaga>>(it) }.getOrNull() }.orEmpty()
            // Lists saved before seasons were put right.
            .map { it.withSeasonsSorted() }
        openProfile = profileId
    }

    private suspend fun change(edit: (List<MySaga>) -> List<MySaga>) = withContext(Dispatchers.Default) {
        lock.withLock {
            val profileId = ProfileRepository.activeProfileId
            read(profileId)
            val new = edit(_sagas.value.orEmpty())
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, file(profileId), json.encodeToString(new))
            _sagas.value = new
        }
    }

    fun removeProfile(profileId: Int) {
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, file(profileId)) }
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, hiddenFile(profileId)) }
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, newsFile(profileId)) }
        if (openProfile == profileId) forget()
    }

    fun clearLocalState() {
        runCatching { LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith(PREFIX) }.forEach { LiveTvFiles.delete(LiveTvDirs.STATE, it) } }
        forget()
        SagaAi.clearLocalState()
    }

    private fun forget() {
        openProfile = null
        _sagas.value = null
        _hidden.value = emptySet()
        SagaNewsCheck.forget()
    }

    internal fun newsFile(profileId: Int) = "${PREFIX}news_$profileId.json"

    private fun file(profileId: Int) = "$PREFIX$profileId.json"

    private fun hiddenFile(profileId: Int) = "$HIDDEN_PREFIX$profileId.json"
}
