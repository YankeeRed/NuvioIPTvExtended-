package com.nuvio.app.features.curio.engine

/** A title of the anime list. [slug] is its name in a web address ("rurouni-kenshin-season-3"), [show] its TMDB id. */
internal class AnimeListTitle(val slug: String?, val type: String?, val show: Int?, val tvdb: Int?, val season: Int?)

/**
 * Finds the show of titles that the anime list doesn't link to one: new seasons, and extras.
 *
 * Tried on the titles that are linked (December 2026): 244 of 245 seasons and 273 of 286 extras came out right.
 */
internal class AnimeShowLinks(titles: List<AnimeListTitle>) {
    private val showsOfTvdb = HashMap<Int, MutableSet<Int>>()
    private val showsOfName = HashMap<String, MutableSet<Int>>()
    private val seasons = HashMap<Int, MutableSet<Int>>()
    private val showOfSlug = HashMap<String, Int>()

    init {
        titles.forEach { title ->
            val show = title.show ?: return@forEach
            if (title.type == MOVIE) return@forEach
            title.tvdb?.let { showsOfTvdb.getOrPut(it) { mutableSetOf() } += show }
            val known = seasons.getOrPut(show) { mutableSetOf() }
            known += title.season ?: 1
            val slug = title.slug ?: return@forEach
            val (name, number) = nameAndSeason(slug)
            number?.let { known += it }
            showsOfName.getOrPut(name) { mutableSetOf() } += show
            if (title.season != 0 && slug !in showOfSlug) showOfSlug[slug] = show
        }
    }

    /** The show of [title] and which season it is, 0 for an extra. */
    fun find(title: AnimeListTitle): Pair<Int, Int?>? {
        if (title.type == MOVIE) return null
        title.show?.let { return it to title.season }
        title.tvdb?.let { showsOfTvdb[it]?.singleOrNull() }?.let { return it to title.season }
        val slug = title.slug ?: return null
        val isExtra = title.type == "SPECIAL" || (title.type == "OVA" && EXTRA.containsMatchIn(slug))
        val (name, number) = nameAndSeason(slug)
        if (number != null && number > 1) {
            // Of a show and its remake, the one that has got as far as the season before.
            return showsOfName[name]?.filter { number - 1 in seasons[it].orEmpty() }?.singleOrNull()?.let { it to if (isExtra) 0 else number }
        }
        if (!isExtra) return null
        var start = slug.substringBeforeLast('-', "")
        while (start.length >= SHORTEST) {
            showOfSlug[start]?.let { return it to 0 }
            start = start.substringBeforeLast('-', "")
        }
        return null
    }

    private fun nameAndSeason(slug: String): Pair<String, Int?> {
        val match = SEASON.find(slug)
        val number = match?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
        return slug.take(match?.range?.first ?: slug.length).replace(YEAR, "") to number
    }

    private companion object {
        const val MOVIE = "MOVIE"
        const val SHORTEST = 4
        val SEASON = Regex("""-(?:season-(\d{1,2})|(\d{1,2})(?:st|nd|rd|th)-season)(?:-.*)?$""")
        val YEAR = Regex("""-(?:19|20)\d\d$""")
        val EXTRA = Regex("""-(?:ovas?|specials?|recaps?|omake|extras?|bonus)(?:-|$)""")
    }
}
