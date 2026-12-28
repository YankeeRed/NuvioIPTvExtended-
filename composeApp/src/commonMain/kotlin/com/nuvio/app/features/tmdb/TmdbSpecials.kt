package com.nuvio.app.features.tmdb

import com.nuvio.app.features.details.MetaVideo
import kotlin.math.abs

/*
 * The specials (season 0) of a show have other numbers on TMDB than on TheTVDB, which most add-ons go by. By its number
 * alone, the KonoSuba OVA of 2016 got the name, picture and text of one from 2025.
 */

/** Days a release can be apart, for the time zones. */
private const val DAYS_APART = 2
private val DAY = Regex("""^(\d{4})-(\d{2})-(\d{2})""")

/** [episodes] as they fit [videos]: every special gets the entry TMDB has for that very one, if it has it. */
internal fun fittingEpisodes(
    videos: List<MetaVideo>,
    episodes: Map<Pair<Int, Int>, TmdbEpisodeEnrichment>,
): Map<Pair<Int, Int>, TmdbEpisodeEnrichment> {
    val listed = episodes.filterKeys { it.first == 0 }.map { (key, entry) -> key.second to entry }
    if (listed.isEmpty()) return episodes
    val specials = videos.filter { it.season == 0 && it.episode != null }.distinctBy { it.episode }
    // The poster is that of the season, whichever special it comes with.
    val poster = listed.firstNotNullOfOrNull { it.second.seasonPoster }
    val found = specials.associate { special ->
        val entry = entryOf(special, specials, listed)
        (0 to special.episode!!) to (entry ?: TmdbEpisodeEnrichment(null, null, null, poster, null, null))
    }
    return episodes.filterKeys { it.first != 0 } + found
}

private fun entryOf(special: MetaVideo, specials: List<MetaVideo>, listed: List<Pair<Int, TmdbEpisodeEnrichment>>): TmdbEpisodeEnrichment? {
    val day = dayOf(special.released)
    fun isThatDay(other: String?) = dayOf(other)?.let { its -> day?.let { abs(it - its) <= DAYS_APART } }
    val name = plain(special.title)
    // Names can come back years later, so the days must not speak against it.
    listed.filter { (_, entry) -> name.isNotEmpty() && plain(entry.title.orEmpty()) == name && isThatDay(entry.airDate) != false }
        .singleOrNull()?.let { return it.second }
    if (day == null) return listed.firstOrNull { it.first == special.episode }?.second?.takeIf { name.isEmpty() || GENERIC.matches(special.title.trim()) }
    // In another language only the day tells, when nothing else came out on it.
    if (specials.count { isThatDay(it.released) == true } > 1) return null
    return listed.filter { (_, entry) -> isThatDay(entry.airDate) == true }.singleOrNull()?.second
}

/** "Episode 3" is no name. */
private val GENERIC = Regex("""(episode|special|ova|s0*0?e)\s*#?\d+""", RegexOption.IGNORE_CASE)

private fun plain(name: String): String = name.lowercase().filter(Char::isLetterOrDigit)

/** A number that grows by one each day. */
private fun dayOf(date: String?): Int? {
    val (year, month, day) = DAY.find(date.orEmpty())?.destructured?.toList()?.map { it.toInt() } ?: return null
    val y = if (month > 2) year else year - 1
    val m = if (month > 2) month - 3 else month + 9
    return 365 * y + y / 4 - y / 100 + y / 400 + (153 * m + 2) / 5 + day
}
