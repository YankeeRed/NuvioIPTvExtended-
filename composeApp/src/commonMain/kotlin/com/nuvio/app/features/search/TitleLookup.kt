package com.nuvio.app.features.search

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.cloud.isForeign
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.livetv.data.TitleMatchFixes
import com.nuvio.app.features.livetv.sports.SportsPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Finds films and shows by name, away from the Search page and what it has on screen. */
internal object TitleLookup {
    /** [answered]: somebody could be asked and replied, so an empty [titles] means there is no such title. */
    data class Result(val titles: List<MetaPreview>, val answered: Boolean)

    private const val CATALOGS_PER_KIND = 3
    private const val TIMEOUT_MS = 12_000L

    /** Shows only ([series] true), films only (false) or both (null): the add-ons' search, then TMDB. */
    suspend fun find(query: String, series: Boolean?): Result {
        val addons = addons(query, series)
        if (addons.titles.isNotEmpty()) return addons
        val tmdb = tmdb(query, series)
        return Result(tmdb, answered = addons.answered || tmdb.isNotEmpty())
    }

    /**
     * What [names] (the same title written in different ways) clearly is, and whether anybody answered.
     * [yearIsFirst]: the year of a show is the one it began in, not that of some season.
     */
    suspend fun identify(names: List<String>, series: Boolean, year: Int?, yearIsFirst: Boolean = false): Pair<MetaPreview?, Boolean> {
        var answered = false
        // "The Fantastic Four" is "The Fantastic 4" on some sites.
        val queries = names.flatMap { queries(it) + queries(withDigits(it)) }.distinct()
        for (askTmdb in listOf(false, true)) {
            for (query in queries) {
                val result = if (askTmdb) Result(tmdb(query, series), answered = false) else addons(query, series)
                answered = answered || result.answered || result.titles.isNotEmpty()
                names.firstNotNullOfOrNull { clearMatch(result.titles, it, year, series && !yearIsFirst) }?.let { return it to true }
            }
        }
        return null to answered
    }

    /**
     * For what [identify] doesn't know: an anime under its Japanese or Chinese name. AniList knows what it is called in
     * English. Whatever the search has on top is only believed when AniList says it has one of [names] too.
     */
    suspend fun identifyAnime(names: List<String>, series: Boolean, year: Int?): Pair<MetaPreview?, Boolean> {
        val (all, answered) = AnimeNames.of(names)
        if (!answered) return null to false
        if (all != null) {
            val english = readable(all)
            if (english.isNotEmpty()) identify(english, series, year).let { (match, _) -> if (match != null) return match to true }
        }
        for (name in names.take(2)) {
            val top = addons(name, series).titles.firstOrNull() ?: continue
            val called = AnimeNames.search(AnimeNames.withoutSeason(top.name)) ?: return null to false
            if (called.any { AnimeNames.isOneOf(name, it) && AnimeNames.isOneOf(top.name, it) }) return top to true
        }
        return null to true
    }

    /** The names an add-on could list an anime under, without the season. */
    private fun readable(names: List<String>): List<String> =
        names.filter { name -> name.none(::isForeign) }.map(AnimeNames::withoutSeason).distinctBy(::plain).take(3)

    /** Titles to pick from for something called [names], the likeliest first. */
    suspend fun suggest(names: List<String>, series: Boolean?, year: Int?): List<MetaPreview> {
        suspend fun all(queries: List<String>): List<MetaPreview> = coroutineScope {
            val lists = queries.map { query -> async { find(query, series = null).titles } }.awaitAll()
            // The first of each, then the second of each: one search shouldn't push the others off the list.
            (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { place -> lists.mapNotNull { it.getOrNull(place) } }
        }
        val asked = names.take(4)
        // "中文名，很长" is found by its beginning.
        val beginnings = asked.filter { it.any(::isForeign) }.map { it.split('，', '。', '！', ',').first().trim() }.filter { it.length >= 4 && it !in asked }
        val found = all(asked + beginnings)
        if (found.any { title -> asked.any { likeness(title.name, it) >= 0.9 } }) return ranked(found, asked, series, year)
        val known = withTimeoutOrNull(ANIME_MS) { AnimeNames.of(asked).first }?.let(::readable).orEmpty()
        return ranked(if (known.isEmpty()) found else all(known) + found, known + asked, series, year)
    }

    internal fun ranked(titles: List<MetaPreview>, names: List<String>, series: Boolean?, year: Int?): List<MetaPreview> =
        titles.distinctBy { it.type to it.id }.map { title ->
            var score = names.maxOfOrNull { likeness(title.name, it) } ?: 0.0
            if (year != null && yearsApart(title, year) == 0) score += 0.3
            if (series != null && title.type.isEpisodicType() == series) score += 0.1
            title to score
        }.sortedByDescending { it.second }.map { it.first }

    /** From 0 to 1: how much of the two names is the same. A name in front of a colon counts as the whole. */
    private fun likeness(title: String, name: String): Double {
        fun shared(one: String, other: String): Double {
            if (plain(one) == plain(other)) return 1.0
            val (a, b) = wordsOf(one) to wordsOf(other)
            return if (a.isEmpty() || b.isEmpty()) 0.0 else 2.0 * a.intersect(b).size / (a.size + b.size)
        }
        return maxOf(shared(title, name), if (':' in title) 0.95 * shared(title.substringBefore(':'), name) else 0.0)
    }

    private const val ANIME_MS = 9_000L

    /** Many searches find nothing for a long name in full, so its beginning is tried as well. */
    internal fun queries(name: String): List<String> {
        val words = name.replace('\u2019', '\'').replace('`', '\'').split(' ').filter { word -> word.any(Char::isLetterOrDigit) }
        val full = words.joinToString(" ")
        if (words.size < 4) return listOf(full)
        val first = words.first().trim { !it.isLetterOrDigit() }
        val beforeColon = name.substringBefore(':', "").trim()
        return listOfNotNull(full, words.take(3).joinToString(" "), beforeColon.takeIf { it.length >= 5 }, first.takeIf { it.length >= 5 }).distinct()
    }

    private suspend fun addons(query: String, series: Boolean?): Result {
        AddonRepository.initialize()
        val catalogs = AddonRepository.uiState.value.addons.enabledAddons().flatMap { addon ->
            addon.manifest?.catalogs.orEmpty()
                .filter { it.supportsSearch() && (it.type == "movie" || it.type.isEpisodicType()) }
                .map { addon.manifest!!.transportUrl to it }
        }.filter { (_, catalog) -> series == null || catalog.type.isEpisodicType() == series }
            .groupBy { (_, catalog) -> catalog.type.isEpisodicType() }
            .values.flatMap { it.take(CATALOGS_PER_KIND) }
        val pages = coroutineScope {
            catalogs.map { (url, catalog) ->
                async {
                    try {
                        withTimeoutOrNull(TIMEOUT_MS) {
                            fetchCatalogPage(manifestUrl = url, type = catalog.type, catalogId = catalog.id, search = query).items
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll()
        }
        val found = pages.filterNotNull().flatten().distinctBy { it.type to it.id }
        return Result(found, answered = pages.any { it != null })
    }

    private suspend fun tmdb(query: String, series: Boolean?): List<MetaPreview> =
        TitleMatchFixes.search(query, series, null).map {
            MetaPreview(
                id = "tmdb:${it.tmdbId}",
                type = if (it.series) "series" else "movie",
                name = it.name,
                poster = it.poster,
                banner = it.backdrop,
                releaseInfo = it.year?.toString(),
            )
        }

    /**
     * The one of [titles] that [name] (and [year], when known) clearly is: the very name first, then the
     * name without its subtitle ("Bofuri" for "Bofuri: I Don't Want…"), then a long name spelled a little differently.
     */
    fun clearMatch(titles: List<MetaPreview>, name: String, year: Int?, series: Boolean = false): MetaPreview? {
        val wanted = plain(name).ifEmpty { return null }
        // A season's release carries that season's year, which can be long after the show began.
        fun fits(title: MetaPreview): Boolean {
            val began = YEAR.find(title.releaseInfo.orEmpty())?.value?.toInt()
            return year == null || began == null || (if (series) year >= began - 1 else kotlin.math.abs(began - year) <= 1)
        }
        val possible = titles.filter(::fits)
        val same = possible.filter { plain(it.name) == wanted }
        if (same.isNotEmpty()) return if (year == null) same.first() else same.minBy { yearsApart(it, year) ?: 1 }
        val part = partOf(name)
        // "Kenshin: Kyoto Inferno" is listed as "Kenshin Part II: Kyoto Inferno", and the first one is often just "Kenshin".
        val numbered = possible.mapNotNull { title -> partOf(title.name)?.let { title to it } }
        val withoutNumber = if (part != null) {
            possible.filter { plain(it.name) == plain(part.start + part.subtitle) }
        } else {
            numbered.filter { (_, its) -> plain(its.start + its.subtitle) == wanted }.ifEmpty {
                numbered.filter { (_, its) -> year != null && its.isFirst && plain(its.start) == wanted }
            }.map { it.first }
        }
        // Several titles sharing the beginning ("Star Trek: …") leave it open which one is meant.
        fun onlyOne(found: List<MetaPreview>) = found.firstOrNull()?.takeIf { found.distinctBy { title -> plain(title.name) }.size == 1 }
        onlyOne(withoutNumber)?.let { return it }
        // Until the second part is out, "Infinity Castle Part 1" is mostly listed as "Infinity Castle", or the other way round.
        if (year != null) {
            val whole = withoutFirstPart(name)
            val wholeWords = wordsOf(whole) - FILLERS
            val sameYear = possible.filter { yearsApart(it, year) == 0 && (whole != name || withoutFirstPart(it.name) != it.name) }
            onlyOne(sameYear.filter { plain(withoutFirstPart(it.name)) == plain(whole) })?.let { return it }
            if (wholeWords.size >= 5) onlyOne(sameYear.filter { alike(wholeWords, wordsOf(withoutFirstPart(it.name)) - FILLERS) })?.let { return it }
        }
        if (wanted.length >= 5) {
            onlyOne(possible.filter { ':' in it.name && plain(it.name.substringBefore(':')) == wanted })?.let { return it }
        }
        onlyOne(possible.filter { isShortFor(name, it.name) })?.let { return it }
        val words = wordsOf(name)
        if (words.size < 5) return null
        return onlyOne(possible.filter { alike(words, wordsOf(it.name)) })
    }

    /** "SAO Abridged" for "Sword Art Online Abridged". Only letters could be anything. */
    internal fun isShortFor(name: String, title: String): Boolean {
        val words = name.trim().split(' ')
        val letters = words.first()
        if (words.size < 2 || letters.length !in 3..6 || !letters.all { it in 'A'..'Z' }) return false
        val full = title.trim().split(' ')
        if (full.size <= letters.length) return false
        return full.take(letters.length).joinToString("") { it.take(1) }.equals(letters, ignoreCase = true) &&
            plain(full.drop(letters.length).joinToString(" ")) == plain(words.drop(1).joinToString(" "))
    }

    /** The same long name, spelled a little differently. */
    internal fun nearlySame(one: String, other: String): Boolean = wordsOf(one).let { it.size >= 5 && alike(it, wordsOf(other)) }

    internal fun wordsOf(name: String): Set<String> =
        name.replace("'", "").replace("\u2019", "").split(Regex("""[\s:;,.!?/_-]+""")).map(::plain).filter(String::isNotEmpty).toSet()

    private fun alike(one: Set<String>, other: Set<String>): Boolean {
        fun numbers(words: Set<String>) = words.filter { word -> word.all(Char::isDigit) }
        return numbers(one) == numbers(other) && 2.0 * one.intersect(other).size / (one.size + other.size) >= 0.8
    }

    private fun yearsApart(title: MetaPreview, year: Int): Int? =
        YEAR.find(title.releaseInfo.orEmpty())?.value?.toInt()?.let { kotlin.math.abs(it - year) }

    internal fun plain(name: String): String =
        SportsPlatform.foldAccents(withDigits(name.replace(STUDIO, "")).lowercase().replace("&", "and")).filter(Char::isLetterOrDigit)

    /** "Four" and "4" are the same in a name, and so are "II" and "2". */
    internal fun withDigits(name: String): String =
        name.replace(NUMBER) { (NUMBERS.indexOf(it.value.lowercase()) + 1).toString() }
            .replace(ROMAN) { (ROMANS.indexOf(it.value) + 2).toString() }

    private val NUMBERS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
    private val NUMBER = Regex(NUMBERS.joinToString("|", """\b(?:""", """)\b"""), RegexOption.IGNORE_CASE)

    /** From II on, and only in capitals. V and X are left out: they are often letters. */
    private val ROMANS = listOf("II", "III", "IV", "-", "VI", "VII", "VIII", "IX")
    private val ROMAN = Regex("""\b(?:II|III|IV|VI|VII|VIII|IX)\b""")

    /** "Marvel's Avengers Assemble" is just "Avengers Assemble" on some sites. */
    private val STUDIO = Regex("""^Marvel['\u2019]?s\s+""", RegexOption.IGNORE_CASE)

    private fun withoutFirstPart(name: String): String = name.trim().replace(FIRST_PART, "")

    private val FIRST_PART = Regex("""[\s,:–—-]+part\s+(?:1|i|one)$""", RegexOption.IGNORE_CASE)

    /** Words that are in the name of a film on one site and not on another. */
    private val FILLERS = setOf("the", "movie", "film")

    /** "Kenshin Part II: Kyoto Inferno" in its pieces. */
    private class Part(val start: String, val isFirst: Boolean, val subtitle: String)

    private fun partOf(name: String): Part? = PART.matchEntire(name.trim())?.let { match ->
        Part(match.groupValues[1], match.groupValues[2].lowercase() in setOf("1", "i", "one"), match.groupValues[3])
    }

    private val PART = Regex("""^(.*\S)[\s,:]+part\s+(\d{1,2}|[ivx]+|one|two|three|four|five)\s*[:–—-]\s*(\S.*)$""", RegexOption.IGNORE_CASE)
    private val YEAR = Regex("""(?:19|20)\d{2}""")
}
