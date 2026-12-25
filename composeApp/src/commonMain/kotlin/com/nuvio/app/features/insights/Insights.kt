package com.nuvio.app.features.insights

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.isEndedSeriesStatus
import com.nuvio.app.features.details.parseRuntimeMinutes
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.isEpisode
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.serialization.Serializable

/** What is needed of a title's details: how long it (or one episode of it) runs, and its genres. */
@Serializable
internal data class TitleFacts(
    val minutes: Int? = null,
    val genres: List<String> = emptyList(),
    /** A show's released episodes, for one marked watched as a whole. */
    val episodes: Int = 0,
    /** A show's released episodes, by season. */
    val seasons: Map<Int, List<Int>> = emptyMap(),
    /** Listed episodes that aren't out yet. */
    val toCome: Int = 0,
    val ended: Boolean = false,
    val readAtMs: Long = 0,
)

/** A running show gets new episodes, so what is known of it is read again after a while. */
internal fun TitleFacts.isOld(isShow: Boolean, nowMs: Long): Boolean =
    isShow && nowMs - readAtMs > (if (ended) 60L else 1L) * 24 * 60 * 60_000

/** One watched film, or a show with how many of its episodes were watched (0: only the show itself is marked). */
internal data class WatchedTitle(val id: String, val type: String, val episodes: Int) {
    val isShow: Boolean get() = type.isEpisodicType()
    val key: String get() = "$type:$id"
}

internal data class GenreShare(val genre: String, val percent: Int)

internal data class InsightsSummary(
    val minutes: Long,
    val films: Int,
    val episodes: Int,
    /** Biggest first; what is left over is [othersPercent]. */
    val genres: List<GenreShare>,
    val othersPercent: Int,
)

/** The genre given to Japanese animation; shown translated. */
internal const val ANIME_GENRE = "Anime"

internal fun watchedTitles(items: Collection<WatchedItem>): List<WatchedTitle> =
    items.filterNot { it.type == CloudLibraryContentType }
        .groupBy { (if (it.type.isEpisodicType()) "series" else "movie") to it.id }
        .map { (key, marks) ->
            WatchedTitle(
                id = key.second,
                type = key.first,
                episodes = marks.filter { it.isEpisode }.distinctBy { it.season to it.episode }.size,
            )
        }

/** Films and shows begun and not finished. */
internal fun watchingCount(entries: Collection<WatchProgressEntry>): Int =
    entries.filterNot { it.isEffectivelyCompleted || it.parentMetaType == CloudLibraryContentType }.distinctBy { it.parentMetaId }.size

internal fun factsOf(meta: MetaDetails, released: List<MetaVideo>, nowMs: Long = 0): TitleFacts {
    val animation = meta.genres.any { it.equals("Animation", ignoreCase = true) }
    val japanese = meta.type == "anime" || meta.id.startsWith("kitsu:") || meta.id.startsWith("mal:") ||
        meta.country.orEmpty().let { it.contains("Japan", ignoreCase = true) || it.trim() == "JP" }
    val genres = meta.genres.map(String::trim).filter(String::isNotEmpty)
    val numbered = released.mapNotNull { video -> video.episode?.let { (video.season ?: 1) to it } }.distinct()
    val toCome = meta.videos.mapNotNull { video -> video.episode?.let { (video.season ?: 1) to it } }.distinct().count { it.first > 0 && it !in numbered }
    return TitleFacts(
        minutes = parseRuntimeMinutes(meta.runtime)?.takeIf { it > 0 }
            ?: meta.videos.mapNotNull { it.runtime?.takeIf { minutes -> minutes > 0 } }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
        genres = (if (animation && japanese) genres.map { if (it.equals("Animation", ignoreCase = true)) ANIME_GENRE else it } else genres).distinct(),
        episodes = released.size,
        seasons = numbered.groupBy({ it.first }, { it.second }).mapValues { it.value.sorted() },
        toCome = toCome,
        ended = isEndedSeriesStatus(meta.status) || (meta.status == null && toCome == 0),
        readAtMs = nowMs,
    )
}

internal const val GENRES_SHOWN = 7

internal fun summarize(titles: List<WatchedTitle>, facts: Map<String, TitleFacts>): InsightsSummary {
    var minutes = 0L
    var episodes = 0
    val weights = HashMap<String, Double>()
    titles.forEach { title ->
        val fact = facts[title.key]
        val count = if (!title.isShow) 1 else title.episodes.takeIf { it > 0 } ?: fact?.episodes ?: 0
        if (title.isShow) episodes += count
        if (fact == null) return@forEach
        minutes += count.toLong() * (fact.minutes ?: 0)
        // Every title counts once, shared between its genres.
        fact.genres.forEach { weights[it] = (weights[it] ?: 0.0) + 1.0 / fact.genres.size }
    }
    val total = weights.values.sum()
    val top = weights.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }).take(GENRES_SHOWN)
    val rest = (total - top.sumOf { it.value }).takeIf { it > 0.000_001 } ?: 0.0
    val percents = wholePercents(top.map { it.value } + rest)
    return InsightsSummary(
        minutes = minutes,
        films = titles.count { !it.isShow },
        episodes = episodes,
        genres = top.mapIndexed { i, entry -> GenreShare(entry.key, percents[i]) }.filter { it.percent > 0 },
        othersPercent = percents.last(),
    )
}

/** Whole percentages of [parts] that add up to exactly 100 (all 0 when there is nothing). */
internal fun wholePercents(parts: List<Double>): List<Int> {
    val total = parts.sum()
    if (total <= 0.0) return parts.map { 0 }
    val exact = parts.map { it * 100 / total }
    val whole = exact.map { it.toInt() }.toMutableList()
    exact.indices.sortedByDescending { exact[it] - whole[it] }.take(100 - whole.sum()).forEach { whole[it]++ }
    return whole
}
