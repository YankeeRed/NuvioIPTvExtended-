package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo
import kotlinx.serialization.Serializable

/** A film or OVA that belongs behind the [after]th episode of [show], counted from its first one through all seasons. */
@Serializable
internal data class WrittenPlace(val title: String = "", val show: String = "", val after: Int? = null)

private const val STORY_ORDER = "Story order"
private const val END = SagaStop.LAST_EPISODE

private val WrittenOrder.isByRelease: Boolean get() = name.startsWith("release", ignoreCase = true)

/**
 * Splits the shows in the story order where a film goes in the middle of them. An AI knows the episode, but often doesn't
 * split the show itself or leaves the whole order out. [shows]: what the add-ons list of them, to count seasons by.
 */
internal fun MySaga.withPlaces(shows: List<Pair<SagaStop, List<MetaVideo>>>): MySaga {
    val done = copy(places = emptyList())
    val read = places.mapNotNull { place ->
        val film = sagaStopOrNull(place.title)?.takeIf { !it.isShow } ?: return@mapNotNull null
        val show = sagaStopOrNull(place.show)?.copy(isShow = true) ?: return@mapNotNull null
        val here = done.stops.firstOrNull { it.isShow && it.year == show.year && sameShow(it, show) } ?: return@mapNotNull null
        Triple(here, film, place.after?.takeIf { it > 0 } ?: return@mapNotNull null)
    }
    return read.groupBy { it.first.titleKey }.values.fold(done) { saga, its ->
        val show = its.first().first.copy(seasons = null, episodes = null)
        saga.split(show, its.map { it.second to it.third }, shows.firstOrNull { (other, _) -> sameShow(other, show) && kotlin.math.abs(other.year - show.year) <= 1 }?.second.orEmpty())
    }
}

private fun MySaga.split(show: SagaStop, films: List<Pair<SagaStop, Int>>, videos: List<MetaVideo>): MySaga {
    // The last episode of each season.
    var count = 0
    val ends = videos.filter { (it.season ?: 0) > 0 && it.episode != null }.distinctBy { it.season to it.episode }
        .groupBy { it.season!! }.toList().sortedBy { it.first }.associate { (season, its) -> count += its.size; season to count }
    // Between two seasons nothing has to be split.
    if (films.none { (_, after) -> after !in ends.values && (ends.isEmpty() || after < count) }) return this
    val others = orders.filterNot { it.isByRelease }
    val story = if (others.isEmpty()) orders.firstOrNull()?.copy(name = STORY_ORDER) else null
    val new = (orders + listOfNotNull(story)).mapNotNull { order ->
        val split = if (order.isByRelease) null else order.split(show, films, videos, ends)
        // A story order that is the same as the release order is of no use.
        split ?: order.takeIf { it !== story }
    }
    return copy(orders = new)
}

private class Placed(val part: Int, val stop: SagaStop, val after: Int)

/**
 * Null when [show] has none of the [films] here, or it isn't clear where something goes. Where [show] is split by
 * episodes already the films stay, but an OVA that was only put behind the same part goes where it came out.
 */
private fun WrittenOrder.split(show: SagaStop, films: List<Pair<SagaStop, Int>>, videos: List<MetaVideo>, ends: Map<Int, Int>): WrittenOrder? {
    val lines = parts.flatMapIndexed { i, part -> part.stops.mapNotNull(::sagaStopOrNull).map { i to it } }
    val own = lines.filter { (_, stop) -> stop.titleKey == show.titleKey }
    if (own.isEmpty() || lines.none { (_, stop) -> films.any { it.first.isSameTitleAs(stop) } }) return null
    val first = lines.indexOf(own.first())
    val last = lines.indexOf(own.last())
    val total = ends.values.maxOrNull() ?: END
    fun startOf(stop: SagaStop) = stop.episodes?.first ?: ((stop.seasons?.first?.let { ends[it - 1] } ?: 0) + 1)
    // Somebody who mixes them up has a reason for it.
    if (own.map { startOf(it.second) }.let { it != it.sorted() }) return null
    val isSplit = own.any { it.second.episodes != null }
    fun toldOf(stop: SagaStop) = films.firstOrNull { it.first.isSameTitleAs(stop) }?.second
    fun before(i: Int) = lines.take(i).indexOfLast { it.second.titleKey == show.titleKey }
    // The parts of the show that a film follows.
    val followed = lines.indices.filter { lines[it].second.titleKey != show.titleKey && toldOf(lines[it].second) != null }.map(::before).toSet()
    val specials = videos.filter { it.season == 0 && it.episode != null }
    val episodes = videos.filter { (it.season ?: 0) > 0 && !it.released.isNullOrBlank() }
    fun ending(after: Int) = if (after >= total) END else after

    val placed = lines.mapIndexedNotNull { i, (part, stop) ->
        if (stop.titleKey == show.titleKey) return@mapIndexedNotNull null
        val told = toldOf(stop)
        val previous = before(i)
        val here = lines.getOrNull(previous)?.second?.let { its -> (its.episodes?.last ?: its.seasons?.last?.let { ends[it] })?.let { ending(it) } }
        val day = if (stop.isShow) null else specialFor(stop, specials, show)?.released?.take(10)
        val after = when {
            told != null -> here?.takeIf { lines[previous].second.episodes != null } ?: ending(told)
            i < first -> 0
            i > last && day == null -> END
            isSplit && (day == null || previous !in followed) -> here ?: return null
            // An OVA nothing else is known of goes where it came out.
            day != null -> ending(episodes.count { it.released!!.take(10) <= day })
            else -> here ?: return null
        }
        Placed(if (told != null) minOf(part, own.last().first) else part, stop, after)
    }.sortedBy { it.after }

    // A show that goes on in the next part of the list does so afterwards.
    val kept = own.zipWithNext().filter { (one, next) -> one.first != next.first }.mapNotNull { (one, _) -> one.second.episodes?.last }
    val cuts = (placed.map { it.after } + kept).filter { it in 1 until END }.distinct().sorted()
    if (cuts.isEmpty()) return null
    /** The part that has the season of this episode. */
    fun partOf(episode: Int): Int {
        own.firstOrNull { (_, stop) -> stop.episodes?.contains(episode) == true }?.let { return it.first }
        val season = ends.entries.firstOrNull { it.value >= episode }?.key
        return (own.lastOrNull { (_, stop) -> stop.seasons == null || season == null || season in stop.seasons } ?: own.last()).first
    }
    val row = placed.filter { it.after == 0 }.map { it.part to it.stop }.toMutableList()
    (listOf(0) + cuts).forEachIndexed { i, cut ->
        val until = cuts.getOrNull(i) ?: END
        row += (if (i == 0) own.first().first else partOf(cut + 1)) to show.copy(episodes = cut + 1..until)
        row += placed.filter { it.after == until }.map { it.part to it.stop }
    }
    // The parts keep their names, and nothing goes back to an earlier one.
    var at = 0
    val sorted = row.map { (part, stop) -> maxOf(at, part).also { at = it } to stop.line }
    return copy(parts = parts.mapIndexed { i, part -> part.copy(stops = sorted.filter { it.first == i }.map { it.second }) }.filter { it.stops.isNotEmpty() })
}
