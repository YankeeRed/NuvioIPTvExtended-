package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.insights.TitleFacts
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.watchedItemKeys

/**
 * One title on a saga's line: a film, a show, or some [seasons] or [episodes] of a show. [year] is when it (the show) began.
 * Episodes count on from the first one through all seasons, because every site cuts a long show into seasons differently.
 */
internal data class SagaStop(
    val names: List<String>,
    val year: Int,
    val isShow: Boolean,
    val seasons: IntRange? = null,
    val episodes: IntRange? = null,
) {
    val name: String get() = names.first()

    /** What it is looked up by: the seasons of a show are all the same title. */
    val titleKey: String get() = "${plainTitle(name)}|$year|${if (isShow) "show" else "film"}"
    val key: String get() = titleKey + seasons?.let { "|${it.first}-${it.last}" }.orEmpty() + episodes?.let { "|e${it.first}-${it.last}" }.orEmpty()

    /** The last season is open ("S2+"). */
    val openEnded: Boolean get() = seasons?.last == LAST_SEASON

    /** Not a later part of a show. */
    val isStart: Boolean get() = (seasons?.first ?: 1) <= 1 && (episodes?.first ?: 1) <= 1

    companion object {
        const val LAST_SEASON = 99
        const val LAST_EPISODE = 99_999
    }
}

/** Whether the episode that is [number] in the whole show, in [season], belongs to this stop. */
internal fun SagaStop.has(season: Int?, number: Int): Boolean = (seasons == null || (season != null && season in seasons)) && (episodes == null || number in episodes)

internal data class SagaPart(val name: String, val stops: List<SagaStop>)

/** One way to watch a saga: as released, as the story goes, or only the films. */
internal data class SagaOrder(val name: String, val parts: List<SagaPart>) {
    val stops: List<SagaStop> = parts.flatMap { it.stops }
}

/** [color] is the colour of its line, [short] what the line is called on its badge. */
internal data class Saga(val id: String, val name: String, val short: String, val color: Long, val orders: List<SagaOrder>) {
    /** The stop whose logo is that of the whole saga: the one with the same name. */
    val logoStop: SagaStop? by lazy {
        val wanted = plainTitle(SagaCatalog.logoTitles[id] ?: name)
        orders.flatMap { it.stops }.firstOrNull { stop -> stop.names.any { plainTitle(it) == wanted } }
    }
}

private val STOP = Regex("""^(.+) \((\d{4})\)(?: (show)(?: S(\d+)(?:-(\d+)|(\+))?| E(\d+)(?:-(\d+)|(\+))?)?)?$""")

/** "Loki (2021) show S1" or "Naruto (2002) show E1-101": several names for the same title are parted by " / ". */
internal fun parseSagaStop(line: String): SagaStop {
    val match = requireNotNull(STOP.matchEntire(line)) { "Not a stop: $line" }
    val (names, year, show, from, to, open, fromEpisode, toEpisode, openEpisodes) = match.destructured
    val first = from.toIntOrNull()
    val last = if (open.isNotEmpty()) SagaStop.LAST_SEASON else to.toIntOrNull() ?: first
    val firstEpisode = fromEpisode.toIntOrNull()
    val lastEpisode = if (openEpisodes.isNotEmpty()) SagaStop.LAST_EPISODE else toEpisode.toIntOrNull() ?: firstEpisode
    val episodes = firstEpisode?.let { it..lastEpisode!! }
    require(episodes == null || (episodes.first >= 1 && !episodes.isEmpty())) { "Not a stop: $line" }
    return SagaStop(names.split(" / "), year.toInt(), show.isNotEmpty(), first?.let { it..last!! }, episodes)
}

/** Lines starting with "#" begin a new part. */
internal fun sagaOrder(name: String, text: String): SagaOrder {
    val parts = mutableListOf<Pair<String, MutableList<SagaStop>>>()
    text.lines().map(String::trim).filter(String::isNotEmpty).forEach { line ->
        if (line.startsWith("#")) parts += line.drop(1).trim() to mutableListOf() else parts.last().second += parseSagaStop(line)
    }
    return SagaOrder(name, parts.map { (part, stops) -> SagaPart(part, stops) })
}

internal fun plainTitle(name: String): String = name.lowercase().replace("&", "and").filter(Char::isLetterOrDigit)

/** Longer names are cut off in a list. */
private const val LONG_NAME = 45

/** Whether only the end of [name], or its season, would tell it apart, and that end comes late. */
internal fun isLongName(name: String): Boolean = name.length > LONG_NAME

/** A long [name] without the beginning it shares with [others] of its saga: "Legend of Crimson". Whole when only something like "3 OVA" would be left. */
internal fun distinctName(name: String, others: Collection<String>): String {
    if (!isLongName(name)) return name
    fun rest(start: String) = name.drop(start.length).trimStart(' ', ':', '-', '\u2013', '\u2014')
    // A new part has to begin there: "Doctor Strange in the…" stays whole.
    fun parted(start: String) = start.last() in "!?." || name.drop(start.length).trimStart().firstOrNull() in listOf(':', '-', '\u2013', '\u2014')
    val start = others.filter { it.isNotEmpty() && it.length < name.length && name.startsWith(it, ignoreCase = true) && parted(it) }.maxByOrNull { it.length }
        ?: name.substringBefore(": ").takeIf { head -> head != name && others.any { it != name && it.startsWith("$head:", ignoreCase = true) } }
        ?: return name
    return rest(start).takeIf { left -> left.split(' ').any { word -> word.count(Char::isLetter) >= 4 } } ?: name
}

internal enum class StopState {
    Done,
    /** Some episodes watched. */
    Started,
    Ahead,
    NotOut,
    /** Nobody knows this title (yet): it doesn't count. */
    Unknown,
}

/**
 * [at]: the first episode that isn't watched, or the last one when all are, and [until]: the last one that is out. Both
 * are counted like the stop itself: through the whole show for "Episodes 60-157", and from its own first one for a season.
 */
internal data class StopStatus(val state: StopState, val seen: Int = 0, val at: Int = 0, val until: Int = 0) {
    /** "61/157" */
    val count: String? get() = "$at/$until".takeIf { until > 1 }
}

internal data class SagaProgress(val statuses: Map<String, StopStatus>, val done: Int, val total: Int, val next: SagaStop?) {
    val begun: Boolean get() = done > 0 || statuses.values.any { it.state == StopState.Started }
    val finished: Boolean get() = done > 0 && next == null
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total

    /** Watched stops of [part], and how many there are to watch. */
    fun countOf(part: SagaPart): Pair<Int, Int> {
        val states = part.stops.map { of(it).state }.filter { it != StopState.Unknown && it != StopState.NotOut }
        return states.count { it == StopState.Done } to states.size
    }

    fun of(stop: SagaStop): StopStatus = statuses[stop.key] ?: StopStatus(StopState.Ahead)
}

/** Everything known about what was watched, for working out where on a line somebody is. */
internal class SagaKnowledge(
    private val answers: Map<String, SagaAnswer>,
    private val facts: Map<String, TitleFacts>,
    watched: List<WatchedItem>,
    private val watchedKeys: Set<String>,
    private val fullyWatchedKeys: Set<String>,
    private val thisYear: Int,
) {
    /** Watched films by name, so they count before a title was looked up and under any id. */
    private val filmYears: Map<String, Set<Int>> = watched.filter { it.type == "movie" && it.season == null }
        .mapNotNull { item -> YEAR.find(item.releaseInfo.orEmpty())?.value?.toInt()?.let { plainTitle(item.name) to it } }
        .groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

    fun status(stop: SagaStop): StopStatus {
        if (!stop.isShow && stop.names.any { name -> filmYears[plainTitle(name)].orEmpty().any { kotlin.math.abs(it - stop.year) <= 1 } }) {
            return StopStatus(StopState.Done)
        }
        val answer = answers[stop.titleKey]
        val title = answer?.title
        if (title == null) {
            return StopStatus(if (stop.year > thisYear) StopState.NotOut else if (answer != null) StopState.Unknown else StopState.Ahead)
        }
        if (title.special != null) {
            val seen = watchedItemKeys(title.type, title.id, 0, title.special).any(watchedKeys::contains)
            return StopStatus(if (seen) StopState.Done else if ((title.year?.toIntOrNull() ?: stop.year) > thisYear) StopState.NotOut else StopState.Ahead)
        }
        val keys = watchedItemKeys(title.type, title.id)
        val hasEpisodes = stop.isShow || title.type.isEpisodicType()
        val whole = keys.any { it in watchedKeys || (hasEpisodes && it in fullyWatchedKeys) }
        if (whole && !hasEpisodes) return StopStatus(StopState.Done)
        val out = (YEAR.find(title.year.orEmpty())?.value?.toInt() ?: stop.year) <= thisYear
        if (!hasEpisodes) return StopStatus(if (out) StopState.Ahead else StopState.NotOut)
        val known = facts["${title.type}:${title.id}"] ?.takeIf { it.seasons.isNotEmpty() }
            ?: return StopStatus(if (whole) StopState.Done else if (out) StopState.Ahead else StopState.NotOut)
        val episodes = known.seasons.filterKeys { it > 0 }.toList().sortedBy { it.first }
            .flatMap { (season, numbers) -> numbers.map { season to it } }
            .filterIndexed { i, (season, _) -> stop.has(season, i + 1) }
        if (episodes.isEmpty()) return StopStatus(if (whole) StopState.Done else StopState.NotOut)
        val isSeen = episodes.map { (season, episode) -> whole || watchedItemKeys(title.type, title.id, season, episode).any(watchedKeys::contains) }
        val seen = isSeen.count { it }
        val first = stop.episodes?.first ?: 1
        val until = first + episodes.size - 1
        val state = if (seen == episodes.size) StopState.Done else if (seen > 0) StopState.Started else StopState.Ahead
        return StopStatus(state, seen, at = isSeen.indexOf(false).let { if (it < 0) until else first + it }, until = until)
    }

    fun progress(order: SagaOrder): SagaProgress {
        val statuses = order.stops.associate { it.key to status(it) }
        val counted = statuses.values.filter { it.state != StopState.Unknown && it.state != StopState.NotOut }
        return SagaProgress(
            statuses = statuses,
            done = counted.count { it.state == StopState.Done },
            total = counted.size,
            next = order.stops.firstOrNull { statuses.getValue(it.key).state.let { state -> state == StopState.Started || state == StopState.Ahead } },
        )
    }

    private companion object {
        val YEAR = Regex("""(?:19|20)\d{2}""")
    }
}

/** The stops whose posters stand for the saga: the next one and what follows it, then from the start. */
internal fun coverStops(order: SagaOrder, progress: SagaProgress, count: Int, usable: (SagaStop) -> Boolean = { true }): List<SagaStop> {
    val here = order.stops.indexOf(progress.next).coerceAtLeast(0)
    return (order.stops.drop(here) + order.stops.take(here))
        .filter { stop -> progress.of(stop).state.let { it != StopState.Unknown && it != StopState.NotOut } }
        .filter(usable).distinctBy { it.titleKey }.take(count)
}

/** The stops recommendations are asked for: from the beginning, the middle and the end of the line. */
internal fun tasteStops(order: SagaOrder, known: (SagaStop) -> Boolean): List<SagaStop> {
    val stops = order.stops.filter(known).distinctBy { it.titleKey }
    return if (stops.isEmpty()) emptyList() else listOf(stops.first(), stops[stops.size / 2], stops.last()).distinct()
}

/** What is recommended for a few of its titles, taking turns, without the titles of the saga itself. */
internal fun moreLikeSaga(saga: Saga, lists: List<List<MetaPreview>>, count: Int = 20): List<MetaPreview> {
    val own = saga.orders.flatMap { it.stops }.flatMap { it.names }.map(::plainTitle).toSet()
    return (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        .filter { plainTitle(it.name) !in own }
        .distinctBy { plainTitle(it.name) to (it.type == "movie") }
        .take(count)
}

/** Sagas somebody is in the middle of first (the furthest along before the others), then new ones, then finished ones. */
internal fun <T> sortedForHome(sagas: List<Pair<T, SagaProgress>>): List<Pair<T, SagaProgress>> =
    sagas.sortedWith(
        compareBy<Pair<T, SagaProgress>> { (_, progress) -> if (progress.finished) 2 else if (progress.begun) 0 else 1 }
            .thenByDescending { (_, progress) -> if (progress.finished) 0f else progress.fraction },
    )
