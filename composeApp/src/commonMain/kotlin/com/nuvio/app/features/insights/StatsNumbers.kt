package com.nuvio.app.features.insights

/** The watch time of one day, or of the month that starts on [day]. */
internal data class StatsBar(val day: Long, val filmMs: Long, val showMs: Long) {
    val ms: Long get() = filmMs + showMs
}

/** What the player timed over the days the stats page looks at. */
internal data class SpanStats(
    val filmMs: Long,
    val showMs: Long,
    /** As many days just before these; null when the history doesn't reach back that far. */
    val beforeMs: Long?,
    /** Oldest first, today last. */
    val bars: List<StatsBar>,
    val monthly: Boolean,
    val activeDays: Int,
    val episodes: Int,
    val films: Int,
    val bestDay: StatsBar?,
    /** Episodes and films watched right after each other. */
    val longestSittingMs: Long,
    /** By the hour a play began, 0 to 23. */
    val hours: List<Long>,
    /** Titles by time, most first: the key and that time. */
    val top: List<Pair<String, Long>>,
) {
    val ms: Long get() = filmMs + showMs
}

private const val SITTING_BREAK_MS = 15 * 60_000L

/**
 * [days] back from now, today included; null for everything kept, whose bars are the last thirty days until there is
 * more than that, then months. [dayOf] and [hourOf] are the device's day and hour of a moment, [monthOf] the month of a day.
 */
internal fun spanStats(
    plays: List<WatchPlay>,
    days: Int?,
    nowMs: Long,
    dayOf: (Long) -> Long,
    hourOf: (Long) -> Int,
    monthOf: (Long) -> String,
): SpanStats {
    val today = dayOf(nowMs)
    val counted = plays.filter { it.counts }
    val byDay = counted.groupBy { dayOf(it.startedAtMs) }
    val first = byDay.keys.minOrNull() ?: today
    fun barOf(day: Long, those: List<WatchPlay>): StatsBar {
        val (films, shows) = those.partition { it.isFilm }
        return StatsBar(day, films.sumOf { it.watchedMs }, shows.sumOf { it.watchedMs })
    }
    val chosen = if (days == null) byDay else byDay.filterKeys { it > today - days && it <= today }
    val mine = chosen.values.flatten()
    val total = barOf(today, mine)
    val monthly = days == null && first <= today - 30
    val bars = if (!monthly) {
        val count = days ?: 30
        (count - 1 downTo 0).map { back -> barOf(today - back, byDay[today - back].orEmpty()) }
    } else {
        // Each one from its first day, so the oldest, cut off by where the year begins, is left out.
        (today - 366..today).groupBy(monthOf).values.toList().takeLast(12).dropWhile { it.last() < first }
            .map { month -> barOf(month.first(), month.flatMap { byDay[it].orEmpty() }) }
    }
    val finished = mine.filter { it.finished }
    var longest = 0L
    var sitting = 0L
    var end = Long.MIN_VALUE
    mine.sortedBy { it.startedAtMs }.forEach { play ->
        sitting = if (end != Long.MIN_VALUE && play.startedAtMs - end <= SITTING_BREAK_MS) sitting + play.watchedMs else play.watchedMs
        end = maxOf(end, play.endedAtMs)
        longest = maxOf(longest, sitting)
    }
    val byHour = mine.groupBy { hourOf(it.startedAtMs) }
    return SpanStats(
        filmMs = total.filmMs,
        showMs = total.showMs,
        beforeMs = days?.takeIf { first <= today - 2 * it + 1 }
            ?.let { byDay.filterKeys { day -> day > today - 2 * it && day <= today - it }.values.flatten().sumOf { play -> play.watchedMs } },
        bars = bars,
        monthly = monthly,
        activeDays = chosen.size,
        episodes = finished.filterNot { it.isFilm }.distinctBy { Triple(it.title, it.season, it.episode) }.size,
        films = finished.filter { it.isFilm }.distinctBy { it.title }.size,
        bestDay = chosen.map { (day, those) -> barOf(day, those) }.maxByOrNull { it.ms }?.takeIf { it.ms > 0 },
        longestSittingMs = longest,
        hours = (0..23).map { hour -> byHour[hour].orEmpty().sumOf { it.watchedMs } },
        top = mine.groupBy { it.title }.map { (key, those) -> key to those.sumOf { it.watchedMs } }.filter { it.second > 0 }.sortedByDescending { it.second },
    )
}

/** Titles by all the time that went into them: what was timed here, or the length of what is marked watched when that is more. */
internal fun mostWatchedEver(titles: List<TitleHistory>, facts: Map<String, TitleFacts>): List<Pair<String, Long>> = titles.map { item ->
    val times = if (item.title.isShow) item.episodesWatched else item.timesFinished
    item.title.key to maxOf(item.watchedMs, times.toLong() * (facts[item.title.key]?.minutes ?: 0) * 60_000)
}.filter { it.second > 0 }.sortedByDescending { it.second }
