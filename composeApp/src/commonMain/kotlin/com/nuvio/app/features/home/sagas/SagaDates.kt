package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo

/** The day [stop] came out: of a show the first episode it stands for, of anything else the one a show lists it with. */
private fun dayOf(stop: SagaStop, shows: List<Pair<SagaStop, List<MetaVideo>>>): String? {
    if (!stop.isShow) return specialOf(stop, shows)?.second?.day
    val episodes = shows.firstOrNull { (show, _) -> kotlin.math.abs(show.year - stop.year) <= 1 && sameShow(show, stop) }?.second.orEmpty()
        .filter { (it.season ?: 0) > 0 && it.episode != null }.distinctBy { it.season to it.episode }.sortedWith(compareBy({ it.season }, { it.episode }))
    val first = stop.episodes?.first
    val its = if (first != null) listOfNotNull(episodes.getOrNull(first - 1)) else episodes.filter { it.season == (stop.seasons?.first ?: episodes.first().season) }
    return its.mapNotNull { it.day }.minOrNull()
}

/** The special [stop] is, with its show. One of another year could just have the same name. */
private fun specialOf(stop: SagaStop, shows: List<Pair<SagaStop, List<MetaVideo>>>): Pair<SagaStop, MetaVideo>? = shows.firstNotNullOfOrNull { (show, videos) ->
    specialFor(stop, videos.filter { it.season == 0 && it.episode != null }, show)?.takeIf { it.releaseYear == stop.year }?.let { show to it }
}

private val MetaVideo.day: String? get() = released?.take(10)?.takeIf { it.length == 10 && releaseYear != null }

/**
 * Sorts the release order by the days the user's add-ons list: an AI often doesn't know when an OVA came out. In the other
 * orders it only sets right an OVA that is behind a season of its show from after it, unless the AI named its episode.
 */
internal fun MySaga.withDates(shows: List<Pair<SagaStop, List<MetaVideo>>>): MySaga = if (shows.isEmpty()) this else copy(
    orders = orders.map { if (it.name.startsWith("release", ignoreCase = true)) it.byDay(shows) else it.withOvasBeforeLaterSeasons(shows, places) },
).withoutDoubles()

private class Dated(val part: Int, val line: String, val day: String?, val year: Int?)

private fun WrittenOrder.byDay(shows: List<Pair<SagaStop, List<MetaVideo>>>): WrittenOrder {
    val listed = parts.flatMapIndexed { i, part ->
        part.stops.map { line ->
            val stop = sagaStopOrNull(line)
            val day = stop?.let { dayOf(it, shows) }
            // A later season only has the year of its show.
            Dated(i, line, day, day?.take(4)?.toInt() ?: stop?.takeIf { it.isStart }?.year)
        }
    }
    val sorted = listed.filter { it.day != null }.sortedBy { it.day }.toMutableList()
    if (sorted.size < 2) return this
    // What only has a year stays behind what it was behind, as far as the years allow.
    listed.forEachIndexed { i, its ->
        if (its.day != null) return@forEachIndexed
        val previous = if (its.year == null) listed.subList(maxOf(i - 1, 0), i) else listed.subList(0, i)
        val behind = (previous.maxOfOrNull(sorted::indexOf) ?: -1) + 1
        val from = if (its.year == null) 0 else sorted.indexOfLast { it.year != null && it.year < its.year } + 1
        val until = if (its.year == null) sorted.size else sorted.indexOfFirst { it.year != null && it.year > its.year }.let { if (it < 0) sorted.size else it }
        sorted.add(behind.coerceIn(from, maxOf(from, until)), its)
    }
    if (sorted == listed) return this
    val part = partsOf(sorted.map { it.part })
    return copy(parts = parts.mapIndexed { i, its -> its.copy(stops = sorted.filterIndexed { at, _ -> part[at] == i }.map { it.line }) }.filter { it.stops.isNotEmpty() })
}

/** The parts of a sorted list, one after the other: as many as possible keep theirs, and the rest join what is before them. */
private fun partsOf(parts: List<Int>): List<Int> {
    val length = IntArray(parts.size) { 1 }
    val before = IntArray(parts.size) { -1 }
    for (i in parts.indices) for (j in 0 until i) if (parts[j] <= parts[i] && length[j] + 1 > length[i]) {
        length[i] = length[j] + 1
        before[i] = j
    }
    val kept = generateSequence(parts.indices.maxByOrNull { length[it] }) { at -> before[at].takeIf { it >= 0 } }.toSet()
    var part = kept.minOrNull()?.let { parts[it] } ?: 0
    return parts.mapIndexed { i, its -> if (i in kept) its.also { part = it } else part }
}

private fun WrittenOrder.withOvasBeforeLaterSeasons(shows: List<Pair<SagaStop, List<MetaVideo>>>, places: List<WrittenPlace>): WrittenOrder {
    val placed = places.filter { it.after != null }.mapNotNull { sagaStopOrNull(it.title) }
    val rows = parts.map { it.stops.toMutableList() }
    for (line in parts.flatMap { it.stops }) {
        val stop = sagaStopOrNull(line)?.takeIf { stop -> !stop.isShow && placed.none { it.isSameTitleAs(stop) } } ?: continue
        val (show, ova) = specialOf(stop, shows) ?: continue
        val day = ova.day ?: continue
        if (!ova.isOva || (ova.runtime ?: 0) >= FILM_MINUTES) continue
        fun isLater(other: String) = sagaStopOrNull(other)?.let { it.isShow && sameShow(it, show) && (dayOf(it, shows) ?: "") > day } == true
        val from = rows.indexOfFirst { line in it }
        val to = rows.indexOfFirst { it.any(::isLater) }.takeIf { it in 0..from } ?: continue
        val at = rows[to].indexOfFirst(::isLater)
        if (to == from && at > rows[from].indexOf(line)) continue
        rows[from].remove(line)
        rows[to].add(at, line)
    }
    return copy(parts = parts.mapIndexed { i, part -> part.copy(stops = rows[i].toList()) }.filter { it.stops.isNotEmpty() })
}
