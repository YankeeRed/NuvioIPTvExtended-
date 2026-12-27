package com.nuvio.app.features.home.sagas

/** "KonoSuba S3", "Overlord Season 4" or "Title 2nd Season": a season written as if it were part of the name. */
private val SEASON_IN_NAME = Regex("""^(.*[^\s:,\-\u2013\u2014])[\s:,\-\u2013\u2014]+(?:S(\d{1,2})|Season (\d{1,2})|(\d{1,2})(?:st|nd|rd|th) Season)$""", RegexOption.IGNORE_CASE)

/** The name without its season, and the season. */
internal fun seasonInName(name: String): Pair<String, Int>? = SEASON_IN_NAME.matchEntire(name.trim())?.let { match ->
    val season = match.groupValues.drop(2).first { it.isNotEmpty() }.toInt()
    if (season == 0) null else match.groupValues[1] to season
}

private fun SagaStop.withoutSeasonInName(): SagaStop {
    if (!isShow || seasons != null || episodes != null) return this
    val season = names.firstNotNullOfOrNull(::seasonInName)?.second ?: return this
    return copy(names = names.map { seasonInName(it)?.first ?: it }.distinct(), seasons = season..season)
}

/** One name may only have something in front: "KonoSuba: God's Blessing…". A longer end is another show: "Naruto Shippuden". */
private fun sameShow(a: SagaStop, b: SagaStop): Boolean = a.names.map(::plainTitle).any { one ->
    b.names.map(::plainTitle).any { other -> one == other || (minOf(one.length, other.length) >= 12 && (one.endsWith(other) || other.endsWith(one))) }
}

private val NUMBER_IN_NAME = Regex("""^(.*\S)\s+(\d{1,2}|II|III|IV|V|VI|VII|VIII|IX|X)$""")
private val ROMAN = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X")

/** "KonoSuba 3" and "Overlord II": the name without its number, and the number. It may just as well be part of the name. */
internal fun numberInName(name: String): Pair<String, Int>? = NUMBER_IN_NAME.matchEntire(name.trim())?.let { match ->
    val number = match.groupValues[2].let { it.toIntOrNull() ?: (ROMAN.indexOf(it) + 1) }
    if (number < 2) null else match.groupValues[1].trimEnd(':', ',', '-', ' ') to number
}

/** A number alone is only a season when the saga has the show without it, from an earlier year: "Mob Psycho 100" stays what it is. */
private fun SagaStop.withoutNumberInName(shows: List<SagaStop>): SagaStop {
    if (!isShow || seasons != null || episodes != null) return this
    val season = names.firstNotNullOfOrNull { name ->
        numberInName(name)?.takeIf { (base, number) ->
            shows.any { it.year < year && (it.seasons?.first ?: 1) < number && sameShow(it, copy(names = listOf(base))) }
        }?.second
    } ?: return this
    return copy(names = names.map { name -> numberInName(name)?.takeIf { it.second == season }?.first ?: name }.distinct(), seasons = season..season)
}

/** Which of [shows] a later season written with another year belongs to, or null when its year is right already. */
private fun showOf(stop: SagaStop, shows: List<SagaStop>): SagaStop? {
    val same = shows.filter { sameShow(it, stop) }
    val starts = same.filter { it.isStart }
    // A remake has the name of the old show, so its seasons may not end up there.
    if (starts.any { it.year == stop.year }) return null
    return starts.filter { it.year < stop.year }.maxByOrNull { it.year }
        ?: same.filter { it.year < stop.year && (it.seasons?.first ?: 1) < (stop.seasons?.first ?: 1) }.minByOrNull { it.year }
}

/**
 * Seasons the way the app looks them up: every season of a show carries the name and first year of that show. An AI
 * can write "Title S3 (2024)", which no add-on knows. Where a later season has its own stop, the show itself stands
 * for the seasons before it.
 */
internal fun MySaga.withSeasonsSorted(): MySaga {
    val named = stops.map { it.withoutSeasonInName() }.filter { it.isShow }
    val shows = named.map { it.withoutNumberInName(named) }
    var changed = false
    val sorted = orders.map { order ->
        val read = order.parts.map { part ->
            part.stops.map { line ->
                val stop = sagaStopOrNull(line)?.withoutSeasonInName()?.withoutNumberInName(named)
                if (stop == null || stop.isStart) return@map line to stop
                val show = showOf(stop, shows)
                line to if (show == null) stop else stop.copy(names = show.names, year = show.year)
            }
        }
        val stops = read.flatten().mapNotNull { it.second }
        order.copy(parts = order.parts.mapIndexed { i, part ->
            part.copy(stops = read[i].map { (line, stop) ->
                if (stop == null) return@map line
                val next = stops.filter { it.titleKey == stop.titleKey }.mapNotNull { it.seasons?.first }.minOrNull()
                val new = if (stop.isShow && stop.seasons == null && stop.episodes == null && next != null && next > 1) stop.copy(seasons = 1..next - 1) else stop
                if (new == sagaStopOrNull(line)) line else new.line.also { changed = true }
            })
        })
    }
    return if (changed) copy(orders = sorted) else this
}
