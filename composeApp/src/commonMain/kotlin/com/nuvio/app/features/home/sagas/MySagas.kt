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
    /** Only in an answer of Gemini, until [withPlaces] has used them. */
    val places: List<WrittenPlace> = emptyList(),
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
internal fun MySaga.tidied(): MySaga = withSeasonsSorted().withoutSameTitles().withoutDoubles()

/** "Title (2024) show S0" stands for all the extras of a show, and what an AI wrote behind a finished stop isn't a name. */
private val SagaStop.isLeftover: Boolean get() = seasons?.last == 0 || names.any(LEFTOVER::containsMatchIn)

private val LEFTOVER = Regex("""\(\d{4}\) show\b""")

internal fun MySaga.withoutDoubles(): MySaga {
    val seenOrders = mutableSetOf<List<String>>()
    val names = mutableSetOf<String>()
    val tidy = orders.mapNotNull { order ->
        val seen = mutableSetOf<String>()
        val parts = order.parts.map { part ->
            part.copy(name = part.name.trim(), stops = part.stops.mapNotNull(::sagaStopOrNull).filter { !it.isLeftover && seen.add(it.key) }.map { it.line })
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

/** The order of a list made by hand. */
private const val MY_ORDER = "My order"

/** Gemini put this in order already, so there is nothing to ask it for. */
internal val MySaga.isOrdered: Boolean get() = orders.any { it.name != MY_ORDER }

/** Puts [stop] at the end of every order that doesn't have it. */
internal fun MySaga.plus(stop: SagaStop): MySaga = copy(
    orders = orders.ifEmpty { listOf(WrittenOrder(MY_ORDER, listOf(WrittenPart()))) }.map { order ->
        if (order.parts.any { part -> part.stops.any { sagaStopOrNull(it)?.key == stop.key } }) return@map order
        val parts = order.parts.ifEmpty { listOf(WrittenPart()) }
        order.copy(parts = parts.dropLast(1) + parts.last().let { it.copy(stops = it.stops + stop.line) })
    },
    removed = removed - stop.key,
)

/** The same title can be dated a year apart, and shows can be cut into seasons differently. */
internal fun SagaStop.isSameTitleAs(other: SagaStop): Boolean {
    if (isShow != other.isShow || kotlin.math.abs(year - other.year) > 1) return false
    return names.any { name -> other.names.any { sameName(name, it) } }
}

/** "KonoSuba: An Explosion on This Wonderful World!" is often written without the "KonoSuba:". */
internal fun sameName(one: String, other: String): Boolean {
    fun ends(long: String, short: String) = plainTitle(long.substringAfter(':', "")).let { it.length >= 8 && it == plainTitle(short) }
    // "Movie: Legend of Crimson" is the film that is called "KonoSuba: … Legend of Crimson".
    fun isFilm(listed: String, film: String) = FILM.containsMatchIn(listed) && plainTitle(listed.replace(FILM, "")).let { it.length >= 8 && plainTitle(film).endsWith(it) }
    return plainTitle(one) == plainTitle(other) || ends(one, other) || ends(other, one) || isFilm(one, other) || isFilm(other, one)
}

/**
 * Leaves out what an order lists twice under two names. [titleOf]: what a stop was found to be. A film or OVA found
 * twice is one whatever years it was written with: the one closer to its real year stays, or the later one when no add-on dates it.
 */
internal fun MySaga.withoutSameTitles(titleOf: (SagaStop) -> SagaTitle? = { null }): MySaga = copy(orders = orders.map { order ->
    fun titleId(stop: SagaStop) = titleOf(stop)?.ref
    val best = order.stops.filter { !it.isShow }.groupBy(::titleId).filterKeys { it != null }.mapValues { (_, same) ->
        val year = titleOf(same.first())?.year?.take(4)?.toIntOrNull()
        if (year == null) same.maxBy { it.year } else same.minBy { kotlin.math.abs(it.year - year) }
    }
    val seen = mutableListOf<SagaStop>()
    fun isSeen(stop: SagaStop) = seen.any { other ->
        other.isShow == stop.isShow && other.year == stop.year && other.seasons == stop.seasons && other.episodes == stop.episodes &&
            (other.isSameTitleAs(stop) || titleId(stop).let { it != null && it == titleId(other) })
    }
    order.copy(parts = order.parts.map { part ->
        part.copy(stops = part.stops.filter { line ->
            val stop = sagaStopOrNull(line) ?: return@filter true
            // The film's own page is better than the special a show lists it as.
            fun isListedFilm(it: SagaStop) = !it.isShow && FILM.containsMatchIn(it.name)
            if (isListedFilm(stop) && order.stops.any { !isListedFilm(it) && it.year == stop.year && it.isSameTitleAs(stop) }) return@filter false
            if (!stop.isShow && best[titleId(stop)]?.let { it.key != stop.key } == true) return@filter false
            !isSeen(stop).also { seen += stop }
        })
    }.filter { it.stops.isNotEmpty() })
})

/** What was taken out by hand, as far as its key tells. */
private fun MySaga.removedStops(): List<SagaStop> = removed.mapNotNull { key ->
    val (name, year, kind) = key.split('|').takeIf { it.size >= 3 } ?: return@mapNotNull null
    year.toIntOrNull()?.let { SagaStop(listOf(name), it, kind == "show") }
}

private val WrittenOrder.stops: List<SagaStop> get() = parts.flatMap { it.stops }.mapNotNull(::sagaStopOrNull)

/**
 * Splits shows that are whole here by episodes where [fresh] does. An order of [fresh] that isn't here is added when
 * it splits a show, because that is the one with the films in the right place. What is split already stays that way.
 */
internal fun MySaga.splitLike(fresh: MySaga): MySaga {
    val split = orders.map { order ->
        val source = fresh.orders.firstOrNull { it.name.equals(order.name, ignoreCase = true) }?.stops ?: return@map order
        order.stops.filter { it.isShow && it.seasons == null && it.episodes == null }.fold(order) { changed, show -> changed.split(show, source) }
    }
    val gone = removedStops().filter { taken -> stops.none { it.isSameTitleAs(taken) } }
    val more = fresh.orders.filter { new -> orders.none { it.name.equals(new.name, ignoreCase = true) } && new.stops.any { it.episodes != null } }
        .map { new ->
            new.copy(parts = new.parts.map { part ->
                part.copy(stops = part.stops.filter { line -> sagaStopOrNull(line)?.let { stop -> gone.none(stop::isSameTitleAs) } == true })
            }.filter { it.stops.isNotEmpty() })
        }.filter { it.parts.isNotEmpty() }
    return copy(orders = split + more)
}

/** For what an AI wrote: the last part of a show split by episodes goes on to its end, so newer episodes aren't left out. */
internal fun MySaga.withOpenEnds(): MySaga = copy(orders = orders.map { order ->
    val last = order.stops.filter { it.isShow }.groupBy { it.titleKey }.values
        .filter { parts -> parts.all { it.episodes != null } }.map { parts -> parts.maxBy { it.episodes!!.last } }
    order.copy(parts = order.parts.map { part ->
        part.copy(stops = part.stops.map { line ->
            last.firstOrNull { it == sagaStopOrNull(line) }?.let { it.copy(episodes = it.episodes!!.first..SagaStop.LAST_EPISODE).line } ?: line
        })
    })
})

/** Puts the parts [source] has of [show] in its place, each behind the title it follows there. */
private fun WrittenOrder.split(show: SagaStop, source: List<SagaStop>): WrittenOrder {
    val pieces = source.filter { it.isSameTitleAs(show) }
    val ranges = pieces.map { it.episodes ?: return this }
    if (ranges.size < 2 || ranges.first().first != 1 || ranges.zipWithNext().any { (one, next) -> one.last + 1 != next.first }) return this
    val lines = parts.map { it.stops.toMutableList() }
    fun placeOf(wanted: (SagaStop) -> Boolean): Pair<Int, Int>? = lines.indices.firstNotNullOfOrNull { part ->
        lines[part].indexOfFirst { line -> sagaStopOrNull(line)?.let(wanted) == true }.takeIf { it >= 0 }?.let { part to it }
    }
    var at = placeOf { it.key == show.key } ?: return this
    lines[at.first][at.second] = show.copy(episodes = ranges.first()).line
    source.drop(source.indexOf(pieces.first()) + 1).forEach { stop ->
        if (stop in pieces) {
            // Nothing of the show may get lost at the end.
            val range = if (stop == pieces.last()) stop.episodes!!.first..SagaStop.LAST_EPISODE else stop.episodes!!
            at = at.first to at.second + 1
            lines[at.first].add(at.second, show.copy(episodes = range).line)
        } else {
            placeOf { it.isSameTitleAs(stop) }?.takeIf { it.first > at.first || (it.first == at.first && it.second > at.second) }?.let { at = it }
        }
    }
    return copy(parts = parts.mapIndexed { i, part -> part.copy(stops = lines[i]) })
}

/**
 * Adds the titles of [fresh] that aren't here yet, each behind the one it follows there. What was changed or
 * taken out by hand stays that way.
 */
internal fun MySaga.updatedWith(fresh: MySaga): MySaga {
    val known = stops + removedStops()
    fun knownAs(stop: SagaStop) = known.firstOrNull { it.isSameTitleAs(stop) }
    fun key(line: String) = sagaStopOrNull(line)?.key
    return copy(
        orders = orders.map { order ->
            val source = fresh.orders.firstOrNull { it.name.equals(order.name, ignoreCase = true) } ?: fresh.orders.firstOrNull() ?: return@map order
            val parts = order.parts.map { it.stops.toMutableList() }
            if (parts.isEmpty()) return@map order
            var before: String? = null
            val listed = source.stops
            /** The one in this order that is [stop]. A show can be split differently here: then the part that ends about where it does. */
            fun hereAs(stop: SagaStop): SagaStop? {
                val here = parts.flatten().mapNotNull(::sagaStopOrNull).filter { it.isSameTitleAs(stop) }
                if (!stop.isShow || here.size < 2) return here.firstOrNull()
                stop.seasons?.let { its -> here.firstOrNull { it.seasons?.contains(its.last) == true } }?.let { return it }
                val pieces = listed.filter { it.isSameTitleAs(stop) }
                val end = pieces.indexOf(stop) + 1
                return here[((end * here.size + pieces.size - 1) / pieces.size - 1).coerceIn(here.indices)]
            }
            listed.forEach { stop ->
                fun placeOf(key: String?) = parts.firstOrNull { stops -> stops.any { key(it) == key } }
                val old = if (placeOf(stop.key) != null) stop else hereAs(stop) ?: knownAs(stop)
                if (old == null) {
                    val part = placeOf(before)
                    if (part != null) part.add(part.placeFor(stop, part.indexOfFirst { key(it) == before } + 1, order.name), stop.line) else parts.first().add(0, stop.line)
                }
                // One that was taken out isn't there to follow.
                val now = (old ?: stop).key
                if (placeOf(now) != null) before = now
            }
            order.copy(parts = order.parts.mapIndexed { i, old -> old.copy(stops = parts[i]) })
        },
    )
}

/**
 * This list in the orders of [fresh], with everything new from there. Titles only this list has are kept behind the one
 * they followed, a show split by episodes here stays split, and what was taken out by hand stays out.
 */
internal fun MySaga.orderedLike(fresh: MySaga): MySaga {
    if (stops.isEmpty()) return copy(orders = fresh.orders)
    val gone = removedStops().filter { taken -> stops.none { it.isSameTitleAs(taken) } }
    val kept = fresh.orders.map { order ->
        order.copy(parts = order.parts.map { part ->
            part.copy(stops = part.stops.filter { line -> sagaStopOrNull(line)?.let { stop -> gone.none(stop::isSameTitleAs) } == true })
        }.filter { it.stops.isNotEmpty() })
    }.filter { it.parts.isNotEmpty() }
    if (kept.isEmpty()) return this
    val mine = copy(orders = orders.filter { old -> kept.any { it.name.equals(old.name, ignoreCase = true) } })
    return copy(orders = kept).splitLike(mine).updatedWith(this)
}

/** In a release order a film doesn't go behind one that came out in a later year. A later season only has the year of its show. */
private fun List<String>.placeFor(film: SagaStop, wanted: Int, order: String): Int {
    if (film.isShow || !order.startsWith("release", ignoreCase = true)) return wanted
    var place = wanted
    while (place > 0 && sagaStopOrNull(this[place - 1])?.let { !it.isShow && it.year > film.year } == true) place--
    return place
}

/** The built-in sagas without the [deleted] ones. */
internal fun builtInSagas(deleted: Set<String>): List<Saga> = SagaCatalog.all.filterNot { it.id in deleted }

/** What the row on Home shows: everything but the [hidden] ones. */
internal fun <T> shownSagas(sagas: List<Pair<Saga, T>>, hidden: Set<String>): List<Pair<Saga, T>> = sagas.filterNot { it.first.id in hidden }

/** A new saga that wasn't saved yet. [from]: the title whose page it was made from. */
@Serializable
internal data class SagaDraft(val from: String = "", val saga: MySaga = MySaga())

/** The one to go on with on a page that was opened for the title [from], or for any with an empty one. */
internal fun SagaDraft?.goesOnFor(from: String): MySaga? = this?.takeIf { (from.isEmpty() || it.from == from) && it.saga.id.isNotEmpty() }?.saga

/** The user's sagas and the built-in ones taken off Home or deleted, as a backup keeps them. */
@Serializable
internal data class SagaBackup(
    val sagas: List<MySaga> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val deleted: Set<String> = emptySet(),
) {
    /** A saga that is in both stays as it is here. */
    fun plus(saved: SagaBackup) = SagaBackup(
        sagas + saved.sagas.filter { other -> sagas.none { it.id == other.id } }, hidden + saved.hidden, deleted + saved.deleted,
    )
}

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

    private val _deleted = MutableStateFlow<Set<String>>(emptySet())
    /** Ids of the built-in sagas the user deleted: they are nowhere in the app until brought back. Read before [sagas]. */
    val deleted: StateFlow<Set<String>> = _deleted.asStateFlow()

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

    /** The unsaved new saga, which would be lost when the phone closes the app in the background. */
    suspend fun draft(profileId: Int): SagaDraft? = withContext(Dispatchers.Default) {
        lock.withLock { LiveTvFiles.readSmall(LiveTvDirs.STATE, draftFile(profileId)) }?.let { runCatching { json.decodeFromString<SagaDraft>(it) }.getOrNull() }
    }

    /** Null when it was saved or thrown away. */
    suspend fun keepDraft(profileId: Int, draft: SagaDraft?) = withContext(Dispatchers.Default) {
        lock.withLock {
            runCatching {
                if (draft == null) LiveTvFiles.delete(LiveTvDirs.STATE, draftFile(profileId)) else LiveTvFiles.writeSmall(LiveTvDirs.STATE, draftFile(profileId), json.encodeToString(draft))
            }
        }
        Unit
    }

    /** Everything the user made or took away, for a backup. Null when that is nothing. */
    suspend fun saved(profileId: Int): SagaBackup? = withContext(Dispatchers.Default) {
        lock.withLock {
            read(profileId)
            SagaBackup(_sagas.value.orEmpty(), _hidden.value, _deleted.value).takeIf { it != SagaBackup() }
        }
    }

    /** Adds the sagas of a backup that aren't here. True when anything changed. */
    suspend fun add(profileId: Int, saved: SagaBackup): Boolean = withContext(Dispatchers.Default) {
        lock.withLock {
            read(profileId)
            val own = SagaBackup(_sagas.value.orEmpty(), _hidden.value, _deleted.value)
            val new = own.plus(saved)
            if (new == own) return@withLock false
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, file(profileId), json.encodeToString(new.sagas))
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, hiddenFile(profileId), json.encodeToString(new.hidden))
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, deletedFile(profileId), json.encodeToString(new.deleted))
            _sagas.value = new.sagas
            _hidden.value = new.hidden
            _deleted.value = new.deleted
            true
        }
    }

    /** Deletes sagas that are built in, or brings them back. */
    suspend fun setDeleted(ids: Collection<String>, delete: Boolean) = withContext(Dispatchers.Default) {
        lock.withLock {
            val profileId = ProfileRepository.activeProfileId
            read(profileId)
            val new = if (delete) _deleted.value + ids else _deleted.value - ids.toSet()
            LiveTvFiles.writeSmall(LiveTvDirs.STATE, deletedFile(profileId), json.encodeToString(new))
            _deleted.value = new
        }
    }

    private fun read(profileId: Int) {
        if (openProfile == profileId) return
        _deleted.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, deletedFile(profileId))
            ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }.orEmpty()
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
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, draftFile(profileId)) }
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, deletedFile(profileId)) }
        SagaLog.clear(profileId)
        if (openProfile == profileId) forget()
    }

    fun clearLocalState() {
        runCatching { LiveTvFiles.list(LiveTvDirs.STATE).filter { it.startsWith(PREFIX) }.forEach { LiveTvFiles.delete(LiveTvDirs.STATE, it) } }
        forget()
        SagaAi.clearLocalState()
        SagaLog.clearAll()
    }

    /** Reads everything again the next time. What is stored stays. */
    fun forget() {
        openProfile = null
        _sagas.value = null
        _hidden.value = emptySet()
        _deleted.value = emptySet()
        SagaNewsCheck.forget()
    }

    internal fun newsFile(profileId: Int) = "${PREFIX}news_$profileId.json"

    private fun file(profileId: Int) = "$PREFIX$profileId.json"

    private fun deletedFile(profileId: Int) = "${PREFIX}deleted_$profileId.json"

    private fun draftFile(profileId: Int) = "${PREFIX}draft_$profileId.json"

    private fun hiddenFile(profileId: Int) = "$HIDDEN_PREFIX$profileId.json"
}
