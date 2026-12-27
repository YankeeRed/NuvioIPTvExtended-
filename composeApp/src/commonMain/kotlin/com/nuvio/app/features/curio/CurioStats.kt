package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.CurioDice
import com.nuvio.app.features.curio.engine.CurioDiceFilter
import com.nuvio.app.features.insights.ANIME_GENRE
import com.nuvio.app.features.insights.GENRES_SHOWN
import com.nuvio.app.features.insights.HistoryTitle
import com.nuvio.app.features.insights.TitleFacts
import com.nuvio.app.features.insights.WatchPlay
import com.nuvio.app.features.insights.watchedTitles
import com.nuvio.app.features.insights.wholePercents
import com.nuvio.app.features.watched.WatchedItem

/** The time the page looks at; [days] is null for everything. */
internal enum class CurioSpan(val days: Int?) { Week(7), Month(30), All(null) }

/** One genre of the taste bar, with the watched titles in it. */
internal data class CurioGenre(val name: String, val percent: Int, val titles: List<HistoryTitle>)

/** What a profile watched. [genres] has the biggest first; what is left over is [othersPercent]. */
internal data class CurioStats(
    val filmMinutes: Long = 0,
    val showMinutes: Long = 0,
    val films: Int = 0,
    val episodes: Int = 0,
    val genres: List<CurioGenre> = emptyList(),
    val othersPercent: Int = 0,
) {
    val minutes: Long get() = filmMinutes + showMinutes
    val filmShare: Float get() = if (minutes <= 0) 0f else filmMinutes.toFloat() / minutes
    val isEmpty: Boolean get() = minutes <= 0 && films == 0 && episodes == 0
}

/** Everything marked watched, by the length of each title, as Insights counts it. Never less than what the player itself timed. */
internal fun curioStatsOfAll(
    watched: Collection<WatchedItem>,
    plays: List<WatchPlay>,
    played: Map<String, HistoryTitle>,
    facts: Map<String, TitleFacts>,
): CurioStats {
    val marked = watched.groupBy { "${HistoryTitle.typeOf(it.type)}:${it.id}" }
    var filmMinutes = 0L
    var showMinutes = 0L
    var episodes = 0
    val titles = watchedTitles(watched)
    titles.forEach { title ->
        val fact = facts[title.key]
        val count = if (!title.isShow) 1 else title.episodes.takeIf { it > 0 } ?: fact?.episodes ?: 0
        val minutes = count.toLong() * (fact?.minutes ?: 0)
        if (title.isShow) {
            episodes += count
            showMinutes += minutes
        } else {
            filmMinutes += minutes
        }
    }
    val (genres, others) = genresOf(
        titles.map { title ->
            val items = marked[title.key].orEmpty()
            HistoryTitle(
                id = title.id,
                type = title.type,
                name = items.firstOrNull { it.name.isNotBlank() }?.name ?: played[title.key]?.name.orEmpty(),
                poster = items.firstNotNullOfOrNull { it.poster?.ifBlank { null } } ?: played[title.key]?.poster,
            )
        },
        facts,
    )
    return CurioStats(
        filmMinutes = maxOf(filmMinutes, timed(plays, films = true)),
        showMinutes = maxOf(showMinutes, timed(plays, films = false)),
        films = titles.count { !it.isShow },
        episodes = episodes,
        genres = genres,
        othersPercent = others,
    )
}

/** What the player timed in the last [days] days, today included. [dayOf] is the device's day of a moment. */
internal fun curioStatsOfLast(
    days: Int,
    plays: List<WatchPlay>,
    played: Map<String, HistoryTitle>,
    facts: Map<String, TitleFacts>,
    nowMs: Long,
    dayOf: (Long) -> Long,
): CurioStats {
    val today = dayOf(nowMs)
    val those = plays.filter { it.counts && dayOf(it.startedAtMs) > today - days }
    val (films, shows) = those.filter { it.finished }.partition { it.isFilm }
    val (genres, others) = genresOf(those.map { it.title }.distinct().mapNotNull(played::get), facts)
    return CurioStats(
        filmMinutes = timed(those, films = true),
        showMinutes = timed(those, films = false),
        films = films.distinctBy { it.title }.size,
        episodes = shows.distinctBy { Triple(it.title, it.season, it.episode) }.size,
        genres = genres,
        othersPercent = others,
    )
}

private val WatchPlay.isFilm: Boolean get() = title.startsWith(HistoryTitle.FILM + ":")

private fun timed(plays: List<WatchPlay>, films: Boolean): Long =
    plays.filter { it.counts && it.isFilm == films }.sumOf { it.watchedMs } / 60_000L

/** Every title counts once, shared between its genres. */
private fun genresOf(titles: List<HistoryTitle>, facts: Map<String, TitleFacts>): Pair<List<CurioGenre>, Int> {
    val weights = HashMap<String, Double>()
    val members = HashMap<String, MutableList<HistoryTitle>>()
    titles.forEach { title ->
        val own = facts[title.key]?.genres.orEmpty()
        own.forEach { genre ->
            weights[genre] = (weights[genre] ?: 0.0) + 1.0 / own.size
            members.getOrPut(genre) { mutableListOf() } += title
        }
    }
    val top = weights.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }).take(GENRES_SHOWN)
    val rest = (weights.values.sum() - top.sumOf { it.value }).takeIf { it > 0.000_001 } ?: 0.0
    val percents = wholePercents(top.map { it.value } + rest)
    val genres = top.mapIndexed { index, (name, _) ->
        // Those with a poster first: they are shown as posters.
        CurioGenre(name, percents[index], members[name].orEmpty().sortedBy { it.poster == null }.take(GENRE_TITLES))
    }
    return genres.filter { it.percent > 0 } to percents.last()
}

private const val GENRE_TITLES = 15

/** Watching earns points, and every level takes more of them than the one before. */
internal object CurioLevels {
    /** On top of a point for every minute. */
    private const val POINTS_PER_FINISHED = 20

    /** The levels a new rank starts at. There is a name for each in [CurioStatsScreen]. */
    val rankStarts: List<Int> = listOf(1, 3, 6, 10, 15, 21, 28, 38, 50)

    fun points(stats: CurioStats): Long = stats.minutes + POINTS_PER_FINISHED.toLong() * (stats.films + stats.episodes)

    fun pointsFor(level: Int): Long = if (level <= 1) 0L else 100L * (level - 1) * level

    fun levelOf(points: Long): Int {
        var level = 1
        while (pointsFor(level + 1) <= points) level++
        return level
    }

    /** How much of the way to the next level is done, 0 to 1. */
    fun progress(points: Long): Float {
        val level = levelOf(points)
        val from = pointsFor(level)
        return ((points - from).toFloat() / (pointsFor(level + 1) - from)).coerceIn(0f, 1f)
    }

    fun rankOf(level: Int): Int = rankStarts.indexOfLast { level >= it }.coerceAtLeast(0)
}

internal enum class CurioTrait { FilmFan, SeriesFan, AnimeFan, Binger, AllRounder, Streak, Critic }

/** What stands out in how somebody watches, at most four. */
internal fun curioTraits(stats: CurioStats, plays: List<WatchPlay>, longestStreak: Int, ratings: Int, dayOf: (Long) -> Long): List<CurioTrait> = buildList {
    if (stats.minutes > 0) {
        if (stats.filmShare >= 0.6f) add(CurioTrait.FilmFan)
        if (stats.filmShare <= 0.3f) add(CurioTrait.SeriesFan)
    }
    if ((stats.genres.firstOrNull { it.name == ANIME_GENRE }?.percent ?: 0) >= 20) add(CurioTrait.AnimeFan)
    val busiest = plays.filter { it.finished && it.episode != null }.groupBy { dayOf(it.startedAtMs) to it.title }.values.maxOfOrNull { it.size } ?: 0
    if (busiest >= 5) add(CurioTrait.Binger)
    if (stats.genres.size >= 5 && stats.genres.first().percent < 25) add(CurioTrait.AllRounder)
    if (longestStreak >= 7) add(CurioTrait.Streak)
    if (ratings >= 20) add(CurioTrait.Critic)
}.take(4)

/** The dice set to [genre], or null when they have none like it. [available] is what the dice can choose from. */
internal fun diceFilterFor(genre: String, available: List<String>): CurioDiceFilter? {
    fun has(name: String) = available.firstOrNull { it.equals(name, ignoreCase = true) }
    if (genre == ANIME_GENRE) return AnyDiceFilter.copy(anime = true).takeIf { has(CurioDice.ANIME) != null }
    val name = has(if (genre.equals("Science Fiction", ignoreCase = true)) "Sci-Fi" else genre) ?: return null
    return AnyDiceFilter.copy(genre = name)
}
