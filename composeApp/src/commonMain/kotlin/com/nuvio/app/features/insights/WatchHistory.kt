package com.nuvio.app.features.insights

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.serialization.Serializable

/** One sitting with a film or an episode. */
@Serializable
internal data class WatchPlay(
    /** [HistoryTitle.key]. */
    val title: String,
    val videoId: String,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val startedAtMs: Long,
    val endedAtMs: Long,
    /** Time really spent watching: pauses and jumps aren't in it. */
    val watchedMs: Long = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val finished: Boolean = false,
    /** The source it came from. */
    val source: String? = null,
) {
    val fraction: Float get() = if (finished) 1f else if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** Not one opened by mistake or only to try a source. */
    val counts: Boolean get() = finished || watchedMs >= 60_000L
}

@Serializable
internal data class HistoryTitle(val id: String, val type: String, val name: String, val poster: String? = null) {
    val isShow: Boolean get() = type == SHOW
    val key: String get() = "$type:$id"

    companion object {
        const val SHOW = "series"
        const val FILM = "movie"
        fun typeOf(type: String): String = if (type.isEpisodicType()) SHOW else FILM
    }
}

/** What is saved together: only the month being watched in is written again. */
@Serializable
internal data class HistoryMonth(val titles: Map<String, HistoryTitle> = emptyMap(), val plays: List<WatchPlay> = emptyList())

private const val SAME_SITTING_MS = 30 * 60_000L

/**
 * [last], the newest play of the history, carried on with where the player is now; null when this
 * is a new one: something else, after a long break, or the same video from the start again.
 */
internal fun continued(last: WatchPlay?, now: WatchPlay): WatchPlay? {
    if (last == null || last.title != now.title || last.videoId != now.videoId || last.season != now.season || last.episode != now.episode) return null
    val passed = now.endedAtMs - last.endedAtMs
    if (passed !in 0..SAME_SITTING_MS) return null
    if (last.finished && !now.finished && now.fraction < 0.5f) return null
    // Played on, at up to double speed or so; more than that was a jump.
    val moved = (now.positionMs - last.positionMs).takeIf { it in 0..passed * 5 / 2 } ?: 0L
    return now.copy(
        startedAtMs = last.startedAtMs,
        watchedMs = last.watchedMs + moved.coerceAtMost(passed),
        finished = last.finished || now.finished,
        episodeTitle = now.episodeTitle ?: last.episodeTitle,
        source = now.source ?: last.source,
    )
}

internal data class EpisodeHistory(
    val season: Int,
    val episode: Int,
    val title: String?,
    val finished: Boolean,
    /** When it was finished last, else when it was watched last. */
    val atMs: Long,
    val fraction: Float,
    val times: Int,
    val watchedMs: Long,
    /** Marked by hand or by another tracker, not played here. */
    val markedOnly: Boolean,
)

internal enum class TitleStatus { WATCHING, PAUSED, UP_TO_DATE, FINISHED }

internal data class TitleHistory(
    val title: HistoryTitle,
    val status: TitleStatus,
    /** Shows only, in order. */
    val episodes: List<EpisodeHistory>,
    val episodesWatched: Int,
    /** Released episodes; 0 while unknown. */
    val episodesOut: Int,
    /** Listed ones still to come out. */
    val episodesToCome: Int,
    val episodesLeft: Int,
    val minutesLeft: Long?,
    val fraction: Float,
    val firstAtMs: Long,
    val lastAtMs: Long,
    val watchedMs: Long,
    val timesFinished: Int,
)

private const val PAUSED_AFTER_MS = 30L * 24 * 60 * 60_000

/** Everything known about each title: what was played here, plus what was marked watched or left half-way before. */
internal fun titleHistories(
    titles: Map<String, HistoryTitle>,
    plays: List<WatchPlay>,
    marks: Collection<WatchedItem>,
    progress: Collection<WatchProgressEntry>,
    facts: Map<String, TitleFacts>,
    nowMs: Long,
): List<TitleHistory> {
    val known = LinkedHashMap<String, HistoryTitle>()
    fun add(id: String, type: String, name: String, poster: String?): String {
        val title = HistoryTitle(id, HistoryTitle.typeOf(type), name, poster)
        val old = known[title.key]
        if (old == null || (old.poster == null && poster != null)) known[title.key] = title
        return title.key
    }
    val marksByTitle = marks.filterNot { it.type == CloudLibraryContentType }.groupBy { add(it.id, it.type, it.name, it.poster) }
    val progressByTitle = progress.filterNot { it.parentMetaType == CloudLibraryContentType }
        .groupBy { add(it.parentMetaId, it.parentMetaType, it.title, it.poster) }
    val playsByTitle = plays.filter { it.counts }.groupBy { it.title }
    playsByTitle.keys.forEach { key -> titles[key]?.let { known[key] = it } }

    return known.values.map { title ->
        val mine = playsByTitle[title.key].orEmpty()
        val marked = marksByTitle[title.key].orEmpty()
        val open = progressByTitle[title.key].orEmpty()
        val fact = facts[title.key]
        val dates = mine.flatMap { listOf(it.startedAtMs, it.endedAtMs) } + marked.map { it.markedAtEpochMs } + open.map { it.lastUpdatedEpochMs }
        val first = dates.filter { it > 0 }.minOrNull() ?: 0L
        val last = dates.maxOrNull() ?: 0L
        val watchedMs = mine.sumOf { it.watchedMs }
        val recent = nowMs - last <= PAUSED_AFTER_MS
        if (!title.isShow) {
            val finished = mine.any { it.finished } || marked.isNotEmpty() || open.any { it.isEffectivelyCompleted }
            val fraction = if (finished) 1f else maxOf(mine.maxByOrNull { it.endedAtMs }?.fraction ?: 0f, open.maxOfOrNull { it.progressFraction } ?: 0f)
            return@map TitleHistory(
                title = title,
                status = if (finished) TitleStatus.FINISHED else if (recent) TitleStatus.WATCHING else TitleStatus.PAUSED,
                episodes = emptyList(), episodesWatched = 0, episodesOut = 0, episodesToCome = 0, episodesLeft = 0,
                minutesLeft = fact?.minutes?.let { (it * (1 - fraction)).toLong() }, fraction = fraction,
                firstAtMs = first, lastAtMs = last, watchedMs = watchedMs,
                timesFinished = mine.count { it.finished }.coerceAtLeast(if (finished) 1 else 0),
            )
        }
        val out = fact?.seasons.orEmpty().flatMap { (season, episodes) -> episodes.map { season to it } }
        val wholeShow = marked.filter { it.season == null || it.episode == null }.maxOfOrNull { it.markedAtEpochMs }
        val keys = buildSet<Pair<Int, Int>> {
            mine.forEach { play -> if (play.season != null && play.episode != null) add(play.season to play.episode) }
            marked.forEach { mark -> if (mark.season != null && mark.episode != null) add(mark.season to mark.episode) }
            open.forEach { entry -> if (entry.seasonNumber != null && entry.episodeNumber != null) add(entry.seasonNumber to entry.episodeNumber) }
            if (wholeShow != null) addAll(out)
        }
        val episodes = keys.map { (season, episode) ->
            val played = mine.filter { it.season == season && it.episode == episode }.sortedBy { it.endedAtMs }
            val mark = marked.filter { it.season == season && it.episode == episode }.maxOfOrNull { it.markedAtEpochMs }
                ?: wholeShow.takeIf { (season to episode) in out }
            val entry = open.filter { it.seasonNumber == season && it.episodeNumber == episode }.maxByOrNull { it.lastUpdatedEpochMs }
            val done = played.filter { it.finished }
            val finished = done.isNotEmpty() || mark != null || entry?.isEffectivelyCompleted == true
            EpisodeHistory(
                season = season, episode = episode,
                title = played.lastOrNull { it.episodeTitle != null }?.episodeTitle ?: entry?.episodeTitle,
                finished = finished,
                atMs = done.lastOrNull()?.endedAtMs ?: mark ?: played.lastOrNull()?.endedAtMs ?: entry?.lastUpdatedEpochMs ?: 0L,
                fraction = if (finished) 1f else played.lastOrNull()?.fraction ?: entry?.progressFraction ?: 0f,
                times = done.size.coerceAtLeast(if (finished) 1 else 0),
                watchedMs = played.sumOf { it.watchedMs },
                markedOnly = finished && played.isEmpty(),
            )
        }.sortedWith(compareBy({ it.season }, { it.episode }))
        // Specials don't count towards finishing a show.
        val finishedKeys = episodes.filter { it.finished && it.season > 0 }.mapTo(HashSet()) { it.season to it.episode }
        val left = out.filterNot { it in finishedKeys }
        val toCome = fact?.toCome ?: 0
        TitleHistory(
            title = title,
            status = when {
                out.isNotEmpty() && left.isEmpty() -> if (toCome > 0 || fact?.ended != true) TitleStatus.UP_TO_DATE else TitleStatus.FINISHED
                recent -> TitleStatus.WATCHING
                else -> TitleStatus.PAUSED
            },
            episodes = episodes, episodesWatched = finishedKeys.size, episodesOut = out.size, episodesToCome = toCome,
            episodesLeft = left.size, minutesLeft = fact?.minutes?.let { it.toLong() * left.size },
            fraction = if (out.isEmpty()) 0f else (out.size - left.size).toFloat() / out.size,
            firstAtMs = first, lastAtMs = last, watchedMs = watchedMs,
            timesFinished = 0,
        )
    }.sortedByDescending { it.lastAtMs }
}

internal data class HistoryDay(val epochDay: Long, val weekday: Int, val watchedMs: Long)

internal data class HistoryTotals(
    val todayMs: Long,
    val weekMs: Long,
    val monthMs: Long,
    val allMs: Long,
    /** The last seven days, today last. */
    val week: List<HistoryDay>,
    val episodesFinished: Int,
    val filmsFinished: Int,
    /** Days in a row with something watched, up to today or yesterday. */
    val streak: Int,
    val longestStreak: Int,
    /** The title most time went into over the last 30 days: its key and that time. */
    val favourite: Pair<String, Long>?,
    val sinceMs: Long?,
)

/** [dayOf] is the device's day of a moment: days since 1970. */
internal fun historyTotals(plays: List<WatchPlay>, nowMs: Long, dayOf: (Long) -> Long): HistoryTotals {
    val counted = plays.filter { it.counts }
    val today = dayOf(nowMs)
    val byDay = counted.groupBy { dayOf(it.startedAtMs) }.mapValues { (_, those) -> those.sumOf { it.watchedMs } }
    fun lastDays(count: Int) = byDay.filterKeys { it > today - count && it <= today }.values.sum()
    var longest = 0
    var run = 0
    var previous = Long.MIN_VALUE
    byDay.keys.sorted().forEach { day ->
        run = if (day - 1 == previous) run + 1 else 1
        previous = day
        longest = maxOf(longest, run)
    }
    val finished = counted.filter { it.finished }
    return HistoryTotals(
        todayMs = byDay[today] ?: 0L,
        weekMs = lastDays(7),
        monthMs = lastDays(30),
        allMs = byDay.values.sum(),
        week = (6 downTo 0).map { back -> HistoryDay(today - back, ((today - back + 3).mod(7L)).toInt(), byDay[today - back] ?: 0L) },
        episodesFinished = finished.count { it.episode != null },
        filmsFinished = finished.count { it.title.startsWith(HistoryTitle.FILM + ":") },
        streak = if (previous >= today - 1) run else 0,
        longestStreak = longest,
        favourite = counted.filter { dayOf(it.startedAtMs) > today - 30 }.groupBy { it.title }
            .mapValues { (_, those) -> those.sumOf { it.watchedMs } }.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.toPair(),
        sinceMs = counted.minOfOrNull { it.startedAtMs },
    )
}
