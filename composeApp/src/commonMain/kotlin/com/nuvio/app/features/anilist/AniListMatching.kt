package com.nuvio.app.features.anilist

import com.nuvio.app.features.home.sagas.plainTitle
import kotlin.math.abs

/** An AniList entry: every season, and often half of one, is its own. Days count from 1970. */
internal data class AniListEntry(
    val id: Int,
    val format: String?,
    val episodes: Int?,
    val startDay: Long?,
    val year: Int?,
    val names: List<String>,
    val sequels: List<Int> = emptyList(),
) {
    val isSeason: Boolean get() = format == "TV" || format == "TV_SHORT" || format == "ONA"
}

/** An episode as the add-ons number it. */
internal data class AiredEpisode(val season: Int, val number: Int, val day: Long?)

/** What the user has on their list for an entry. */
internal data class AniListState(val status: String?, val progress: Int)

internal data class AniListChange(val progress: Int, val status: String)

internal object AniListMatching {
    /** Release days differ a little between Japan and the rest of the world. */
    private const val SLACK_DAYS = 2L

    /** The entry a show begins with: the same name from about the same time, or found by name with the very same start. */
    fun firstSeason(found: List<AniListEntry>, name: String, firstDay: Long): AniListEntry? {
        val near = found.filter { it.isSeason && it.startDay != null }.sortedBy { abs(it.startDay!! - firstDay) }
        fun apart(entry: AniListEntry) = abs(entry.startDay!! - firstDay)
        return near.firstOrNull { apart(it) <= 45 && it.isNamed(name) } ?: near.firstOrNull { apart(it) <= 7 }
    }

    fun film(found: List<AniListEntry>, name: String, year: Int?): AniListEntry? =
        found.firstOrNull { it.format == "MOVIE" && it.isNamed(name) && year != null && it.year != null && abs(it.year - year) <= 1 }

    private fun AniListEntry.isNamed(name: String): Boolean = plainTitle(name).let { wanted -> wanted.isNotEmpty() && names.any { plainTitle(it) == wanted } }

    /**
     * Which of [seasons] an episode belongs to and which one it is there, going by when it aired:
     * add-ons join halves of a season AniList keeps apart, or count on through all of them.
     * Null when it doesn't add up.
     */
    fun place(seasons: List<AniListEntry>, episodes: List<AiredEpisode>, season: Int, number: Int): Pair<AniListEntry, Int>? {
        val order = compareBy<AiredEpisode>({ it.season }, { it.number })
        val target = episodes.firstOrNull { it.season == season && it.number == number } ?: return null
        val day = target.day ?: return null
        val entry = seasons.filter { it.isSeason && it.startDay != null && it.startDay - SLACK_DAYS <= day }.maxByOrNull { it.startDay!! } ?: return null
        val before = episodes.filter { it.season > 0 && order.compare(it, target) <= 0 }
        // An episode without a date in between could belong to either side.
        if (before.any { it.day == null }) return null
        val count = before.distinctBy { it.season to it.number }.count { it.day!! >= entry.startDay!! - SLACK_DAYS }
        return if (count < 1 || (entry.episodes != null && count > entry.episodes)) null else entry to count
    }

    /** Null when the list already says as much. A title seen before is never set back. */
    fun change(now: AniListState?, episode: Int, episodes: Int?): AniListChange? {
        if (now?.status == "COMPLETED" || episode <= (now?.progress ?: 0)) return null
        val done = episodes != null && episode >= episodes
        return AniListChange(episode, if (now?.status == "REPEATING") "REPEATING" else if (done) "COMPLETED" else "CURRENT")
    }
}
