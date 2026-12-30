package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.TitleLookup
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/*
 * An OVA often has no page of its own and is only listed as a special (season 0) of its show. On a line it is a stop
 * like any film; what it was found to be is the show together with the number of the special.
 */

/**
 * Add-ons can give an old OVA the name, picture and text of a new one. For such a [stop] this is the season or part of a
 * show it comes after on the [line], to call it by. Null when the name is its own, as it is for the newest.
 */
internal fun comesAfter(stop: SagaStop, line: List<SagaStop>): SagaStop? {
    if (stop.isShow || line.none { !it.isShow && it.year > stop.year && plainTitle(it.name) == plainTitle(stop.name) }) return null
    return line.take(line.indexOfFirst { it.key == stop.key }.coerceAtLeast(0)).lastOrNull { it.isShow && (it.seasons != null || it.episodes != null) }
}

/** What tells a special from its show and from the other ones. */
internal fun specialRef(showId: String, episode: Int): String = "$showId#special$episode"

internal val SagaTitle.ref: String get() = special?.let { specialRef(id, it) } ?: id

internal fun MetaDetails.specials(): List<MetaVideo> = videos.filter { it.season == 0 && it.episode != null }.distinctBy { it.episode }

private val SagaVideoYear = Regex("""^(?:19|20)\d{2}""")

internal val MetaVideo.releaseYear: Int? get() = SagaVideoYear.find(released.orEmpty())?.value?.toInt()

/** The one of [specials] that [stop] is; null when none or several could be meant. */
internal fun specialFor(stop: SagaStop, specials: List<MetaVideo>, show: SagaStop? = null): MetaVideo? {
    fun apart(special: MetaVideo) = special.releaseYear?.let { kotlin.math.abs(it - stop.year) } ?: 0
    // "KonoSuba: OVA 2", as asStop writes it. Two of different years can have the same name.
    if (show != null) specials.filter { special -> apart(special) <= 2 && plainTitle(special.asStop(show).name).let { its -> stop.names.any { plainTitle(it) == its } } }
        .minByOrNull(::apart)?.let { return it }
    val same = specials.filter { special -> apart(special) <= 2 && plainTitle(special.title).isNotEmpty() && stop.names.any { sameName(it, special.title) } }
    if (same.isNotEmpty()) return same.minByOrNull(::apart)
    val near = specials.filter { special -> apart(special) <= 1 }
    return near.filter { special -> stop.names.any { TitleLookup.nearlySame(it, special.title) } }.singleOrNull()
        ?: show?.let { near.filter { special -> stop.names.any { name -> sameButForShow(name, special.title, it.name) } }.singleOrNull() }
}

/**
 * "God's Blessing on This Wonderful Work of Art!" is listed as "…These Wonderful Works of Art!". Both play on the name of
 * their show, so what they have besides it is compared: "work of art".
 */
private fun sameButForShow(one: String, other: String, show: String): Boolean {
    fun words(name: String) = TitleLookup.wordsOf(name).map { if (it == "these") "this" else if (it.length > 3) it.removeSuffix("s") else it }.map { if (it == "thi") "this" else it }.toSet()
    val (a, b, its) = listOf(one, other, show).map(::words)
    return (a - its).let { own -> own == b - its && own.any { it.length >= 4 } } && a.intersect(its).size >= 3 && b.intersect(its).size >= 3
}

internal const val OVA_MINUTES = 15
internal const val FILM_MINUTES = 60
private const val MOST_OVAS = 12
private const val ADD_MS = 20_000L
internal val NO_STORY = Regex("""\b(recap|summary|digest|compilation|making|interview|behind the scenes|preview|promo|trailer|commentary|concert|event)\b""", RegexOption.IGNORE_CASE)

/** As long as an episode, so not a clip. One without a length could be anything. */
internal val MetaVideo.isOva: Boolean get() = (runtime ?: 0) >= OVA_MINUTES && releaseYear != null && !NO_STORY.containsMatchIn(title)

/** Whether [stop] is this special by its name. */
private fun MetaVideo.isNamed(stop: SagaStop, show: SagaStop): Boolean = specialFor(stop, listOf(this), show) != null ||
    plainTitle(title.substringAfter(':')).let { its -> its.length >= 8 && kotlin.math.abs(stop.year - (releaseYear ?: stop.year)) <= 1 && stop.names.any { plainTitle(it).endsWith(its) } }

/** An add-on can give an old OVA the name of a new one by mistake. */
private fun MetaVideo.hasNameOfNewer(specials: List<MetaVideo>): Boolean {
    val year = releaseYear ?: return false
    return plainTitle(title).isNotEmpty() && specials.any { (it.releaseYear ?: 0) > year && plainTitle(it.title) == plainTitle(title) }
}

/** So it is on a list from when the app itself mixed them up. */
private fun SagaStop.hasNameOfNewer(specials: List<MetaVideo>): Boolean = specials.any { (it.releaseYear ?: 0) > year && plainTitle(it.title) == plainTitle(name) }

/**
 * Add-ons can list an OVA under a name that has nothing to do with its own. When [show] has a single OVA of a year and
 * [lost] a single film of it whose name plays on that of the show, they are the same. So they are when the OVA has the
 * name of a newer one. By [SagaStop.titleKey].
 */
internal fun specialsByYear(lost: List<SagaStop>, specials: List<MetaVideo>, show: SagaStop, line: List<SagaStop>): Map<String, MetaVideo> {
    val its = TitleLookup.wordsOf(show.name).toSet()
    val films = line.filterNot { it.isShow }
    fun MetaVideo.isListed() = films.any { isNamed(it, show) }
    // The only OVA of its year can also be on the line under its listed name: then it is there twice.
    fun ovaOf(year: Int) = specials.filter { it.isOva && it.releaseYear == year }
        .let { ovas -> ovas.filterNot { it.isListed() }.ifEmpty { ovas.filter { (it.runtime ?: 0) < FILM_MINUTES } }.singleOrNull() }
    return lost.filter { stop -> !stop.isShow && (ovaOf(stop.year)?.let { it.hasNameOfNewer(specials) } == true || stop.hasNameOfNewer(specials) || TitleLookup.wordsOf(stop.name).toSet().intersect(its).size >= 3) }.distinctBy { it.titleKey }.groupBy { it.year }
        .mapNotNull { (year, stops) -> ovaOf(year)?.let { special -> stops.singleOrNull()?.let { it.titleKey to special } } }.toMap()
}

/**
 * Adds the OVAs of [show] that aren't on this list. One that Gemini was [told] with its own name is missing when that name
 * is. Any other could be on it under another name, so it is only added from a year this list has no film of. One that is
 * in some of the orders only goes into the others, too.
 */
internal fun MySaga.withOvasOf(show: SagaStop, videos: List<MetaVideo>, today: String, told: List<String> = emptyList()): MySaga {
    val films = stops.filterNot { it.isShow }
    val episodes = videos.filter { (it.season ?: 0) > 0 && !it.released.isNullOrBlank() }
    val specials = videos.filter { it.season == 0 && it.episode != null }.distinctBy { it.episode }
    fun MetaVideo.wasTold() = !hasNameOfNewer(specials) && !FILM.containsMatchIn(title) && (runtime ?: 0) < FILM_MINUTES &&
        asStop(show).let { stop -> told.any { it.startsWith("${stop.name} (${stop.year})") } }
    // One of 2016 with the name of one from 2025 is found by its year only, which doesn't make it the newer one.
    val new = specials.filter { special ->
        special.isOva && special.released.orEmpty().take(10) <= today && films.none { film ->
            special.isNamed(film, show) || (film.year == special.releaseYear && !special.wasTold())
        }
    }.sortedBy { it.released }.take(MOST_OVAS)
    // One that is only in the release order would never come up for somebody who follows the story.
    val half = specials.filter { it.isOva && (it.runtime ?: 0) < FILM_MINUTES && !it.hasNameOfNewer(specials) && it.released.orEmpty().take(10) <= today }
        .mapNotNull { special ->
            films.singleOrNull { it.year == special.releaseYear && special.isNamed(it, show) }
                ?.takeIf { film -> orders.any { order -> order.parts.none { part -> part.stops.any { sagaStopOrNull(it)?.isSameTitleAs(film) == true } } } }
                ?.let { special to it }
        }
    return (new.map { it to it.asStop(show) } + half).sortedBy { it.first.released }.fold(this) { saga, (special, stop) ->
        val before = episodes.filter { it.released!!.take(10) <= special.released!!.take(10) }
        saga.withOva(show, stop, before.maxOfOrNull { it.season!! } ?: 1, before.size)
    }.withoutDoubles(show, videos)
}

private val TOGETHER = Regex("""\b(ovas?|oads?|specials|bonus)\b""", RegexOption.IGNORE_CASE)
private val ARC = Regex("""\barc$""", RegexOption.IGNORE_CASE)

/**
 * Leaves out films that only show in cinemas what is on this list already: "KonoSuba 3: Bonus Stage (2025)" is the two
 * OVAs of that year, and "Black Clover: Spade Kingdom Raid Arc (2026)" the start of the season that began in it.
 */
internal fun MySaga.withoutDoubles(show: SagaStop, videos: List<MetaVideo>): MySaga {
    val films = stops.filterNot { it.isShow }
    val specials = videos.filter { it.season == 0 && it.episode != null }.distinctBy { it.episode }
    val listed = specials.filter { special -> special.isOva && films.any { special.isNamed(it, show) } }
    val names = show.names.map { plainTitle(mainNameOf(it) ?: it) }.filter { it.isNotEmpty() }
    val began = videos.filter { (it.season ?: 0) > 1 && it.releaseYear != null }.groupBy { it.season!! }.mapValues { (_, its) -> its.minOf { it.releaseYear!! } }
    fun hasSeasonOf(year: Int) = began.any { (season, its) ->
        its == year && stops.any { it.isShow && sameShow(it, show) && (it.seasons == null || season in it.seasons) }
    }
    val doubles = films.filter { film ->
        specials.none { it.isNamed(film, show) } && (
            (TOGETHER.containsMatchIn(film.name) && listed.count { it.releaseYear == film.year } > 1) ||
                (ARC.containsMatchIn(film.name) && names.any { plainTitle(film.name).startsWith(it) } && hasSeasonOf(film.year))
            )
    }
    return if (doubles.isEmpty()) this else without(doubles).copy(removed = removed).withoutSameTitles()
}

/**
 * Puts [ova] behind [season] of [show], or behind the part with its [episode]th episode, and behind older films that
 * follow. In a release order it goes behind everything older.
 */
private fun MySaga.withOva(show: SagaStop, ova: SagaStop, season: Int, episode: Int): MySaga = copy(orders = orders.map { order ->
    fun isBefore(line: String) = sagaStopOrNull(line)?.takeIf { it.titleKey == show.titleKey }
        ?.let { stop -> stop.episodes?.let { it.first <= episode } ?: stop.seasons?.let { it.first <= season } ?: true } == true
    if (order.parts.none { it.stops.any(::isBefore) }) return@map order
    val byRelease = order.name.startsWith("release", ignoreCase = true)
    // A later season only has the year of its show, which says nothing about its own.
    fun isOlder(line: String) = isBefore(line) || (byRelease && sagaStopOrNull(line)?.let { it.isStart && it.titleKey != show.titleKey && it.year <= ova.year } == true)
    val part = order.parts.indexOfLast { it.stops.any(::isOlder) }
    if ( order.parts.any { its -> its.stops.any { sagaStopOrNull(it)?.key == ova.key } }) return@map order
    val stops = order.parts[part].stops
    var at = stops.indexOfLast(::isOlder) + 1
    while (at < stops.size && sagaStopOrNull(stops[at])?.let { !it.isShow && it.year <= ova.year } == true) at++
    order.copy(parts = order.parts.mapIndexed { i, its -> if (i == part) its.copy(stops = stops.take(at) + ova.line + stops.drop(at)) else its })
}).plus(ova)

/** [saga] with the OVAs of the shows Gemini was [told] about, which needs nobody to answer again. */
internal fun MySaga.withToldOvas(told: ToldEpisodes, today: String): MySaga = told.shows.fold(this) { saga, (show, videos) ->
    saga.withShow(show, videos, today, told.specials)
}

/** Puts the seasons of [show] right first, because its OVAs go behind them. */
private fun MySaga.withShow(show: SagaStop, videos: List<MetaVideo>, today: String, told: List<String>): MySaga {
    val saga = withSeasonsOf(show, videos)
    val shows = saga.stops.filter { it.isShow }
    val here = shows.firstOrNull { it.titleKey == show.titleKey } ?: shows.firstOrNull { it.isSameTitleAs(show) } ?: return saga
    return saga.withOvasOf(here, videos, today, told)
}

/** [answer] with the OVAs the user's add-ons list for its shows, as far as they answer in time. */
internal suspend fun withListedOvas(answer: MySaga, told: ToldEpisodes): MySaga {
    val today = CurrentDateProvider.todayIsoDate()
    val saga = answer.withToldOvas(told, today)
    return withTimeoutOrNull(ADD_MS) { withFoundOvas(saga, told, today) } ?: saga
}

private suspend fun withFoundOvas(saga: MySaga, told: ToldEpisodes, today: String): MySaga =
    try {
        val shows = saga.stops.filter { it.isShow }.distinctBy { it.titleKey }.take(TOLD_SHOWS)
        SagaTitles.find(shows, episodes = false)
        val known = shows.mapNotNull { stop -> SagaTitles.answers.value[stop.titleKey]?.title?.let { stop to it } }
            .filter { (_, show) -> show.special == null }.distinctBy { (_, show) -> show.id }
        val details = coroutineScope { known.map { (stop, show) -> async { stop to showDetails(show) } }.awaitAll() }
        details.fold(saga) { it, (stop, meta) -> it.withShow(stop, meta?.videos.orEmpty(), today, told.specials) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        saga
    }

/** A special of [show] as a stop: under its own name, or with the show's in front when that says too little ("OVA 2"). */
internal fun MetaVideo.asStop(show: SagaStop): SagaStop {
    val own = title.replace(" / ", " - ").trim()
    val name = if (own.split(' ').count { word -> word.any(Char::isLetterOrDigit) } >= 3) own else "${show.name}: ${own.ifEmpty { "Special $episode" }}"
    return SagaStop(listOf(name), releaseYear ?: show.year, isShow = false)
}

internal fun SagaTitle.withSpecial(special: MetaVideo, name: String): SagaTitle =
    copy(name = name, special = special.episode, banner = special.thumbnail ?: banner, year = special.releaseYear?.toString(), logo = null)

private const val TOLD_SHOWS = 8
private const val TOLD_SPECIALS = 60
private const val TOLD_NAME = 150
private const val LOOK_MS = 30_000L
private const val DETAILS_MS = 12_000L
private const val SHORT_NAME = 4

/** What the user's add-ons list, for Gemini. */
internal data class ToldEpisodes(
    val specials: List<String> = emptyList(),
    val seasons: List<String> = emptyList(),
    val shows: List<Pair<SagaStop, List<MetaVideo>>> = emptyList(),
    /** Films, shows and spin-offs whose names begin like that of the franchise. */
    val titles: List<String> = emptyList(),
)

/** When each season of [show] began, if it has several. */
internal fun toldSeasons(show: SagaStop, videos: List<MetaVideo>): List<String> {
    val began = videos.filter { (it.season ?: 0) > 0 }.groupBy { it.season!! }
        .mapNotNull { (season, episodes) -> episodes.mapNotNull { it.released?.take(10)?.takeIf(SagaVideoYear::containsMatchIn) }.minOrNull()?.let { season to it } }
        .sortedBy { it.first }
    if (began.size < 2 || show.year == 0) return emptyList()
    return began.map { (season, day) -> "${show.copy(seasons = season..season, episodes = null).line}: $day".filterNot { it == '\n' || it == '\r' } }
}

/** "Movie: Legend of Crimson" is how a show lists its film. */
internal val FILM = Regex("""^(movie|film)\s*\d*\s*[:\-–]""", RegexOption.IGNORE_CASE)

private const val WRONG_NAME = ", wrong name: this one is older than the other with that name, and not the same"

/** The specials of [shows] the way the user's add-ons list them, for Gemini to put in their place. */
internal fun toldSpecials(shows: List<Pair<SagaStop, List<MetaVideo>>>, today: String): List<String> = shows.flatMap { (show, specials) ->
    // Gemini knows the films, and by the name they have a page of their own under.
    specials.filter { it.title.isNotBlank() && !FILM.containsMatchIn(it.title) && (it.released?.take(10) ?: "") <= today }.map { special ->
        val stop = special.asStop(show)
        val name = stop.name.filterNot { it == '\n' || it == '\r' }.take(TOLD_NAME)
        "$name (${special.releaseYear ?: "year not known"})" + special.runtime?.takeIf { it > 0 }?.let { ", $it minutes" }.orEmpty() + if (special.hasNameOfNewer(specials)) WRONG_NAME else ""
    }
}.distinct().take(TOLD_SPECIALS)

/** Looks the specials and seasons up: of the shows on the [line], or of the one called [title] when there are none yet. */
internal suspend fun findToldEpisodes(title: String, line: List<SagaStop>): ToldEpisodes = withTimeoutOrNull(LOOK_MS) {
    try {
        SagaTitles.load()
        val known = line.filter { it.isShow }.mapNotNull { stop -> SagaTitles.answers.value[stop.titleKey]?.title?.let { stop to it } }
            .filter { (_, show) -> show.special == null }.distinctBy { (_, show) -> show.id }
        val year = Regex("""\((\d{4})\)\s*$""").find(title)
        val name = title.substring(0, year?.range?.first ?: title.length).trim()
        // "KonoSuba: An Explosion on This Wonderful World!" is a spin-off, and the OVAs are those of KonoSuba.
        val franchise = mainNameOf(name) ?: name
        val (all, asked) = coroutineScope {
            val all = async { if (plainTitle(franchise).length < SHORT_NAME) emptyList() else searched(franchise) }
            val asked = async { if (known.isNotEmpty()) null else TitleLookup.identify(listOf(name), series = true, year = year?.groupValues?.get(1)?.toInt()).first }
            all.await() to asked.await()
        }
        val shows = known.ifEmpty {
            showsOf(franchise, asked, all).map { SagaStop(listOf(it.name), releaseYearOf(it.releaseInfo) ?: 0, isShow = true) to SagaTitle(it.id, it.type, it.name) }
        }
        val details = coroutineScope { shows.take(TOLD_SHOWS).map { (stop, show) -> async { stop to withTimeoutOrNull(DETAILS_MS) { showDetails(show) } } }.awaitAll() }
        ToldEpisodes(
            specials = toldSpecials(details.map { (stop, meta) -> stop to meta?.specials().orEmpty() }, CurrentDateProvider.todayIsoDate()),
            seasons = details.flatMap { (stop, meta) -> toldSeasons(stop, meta?.videos.orEmpty()) }.distinct().take(TOLD_SPECIALS),
            shows = details.mapNotNull { (stop, meta) -> meta?.let { stop to it.videos } },
            titles = toldTitles(franchise, all),
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        ToldEpisodes()
    }
} ?: ToldEpisodes()

private suspend fun searched(franchise: String): List<MetaPreview> = try {
    TitleLookup.find(franchise, series = null).titles
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    emptyList()
}

private const val TOLD_TITLES = 60

/** The films and shows of [franchise] among [titles], for Gemini to pick from: something else can have that name, too. */
internal fun toldTitles(franchise: String, titles: List<MetaPreview>): List<String> {
    val wanted = plainTitle(franchise).ifEmpty { return emptyList() }
    return titles.filter { plainTitle(it.name).startsWith(wanted) }.mapNotNull { title ->
        val year = releaseYearOf(title.releaseInfo) ?: return@mapNotNull null
        SagaStop(listOf(title.name.replace(" / ", " - ").filterNot { it == '\n' || it == '\r' }.trim().take(TOLD_NAME)), year, title.type.isEpisodicType())
    }.distinctBy { it.titleKey }.sortedBy { it.year }.take(TOLD_TITLES).map { it.line }
}

/**
 * Every show of [franchise] among [titles]: "konosuba" alone is the name of none, and could be the show or its spin-off.
 * Anime add-ons list each season as a show, so theirs only count when there are no others. [asked]: what the name clearly is.
 */
internal fun showsOf(franchise: String, asked: MetaPreview?, titles: List<MetaPreview>): List<MetaPreview> {
    val wanted = plainTitle(franchise)
    val named = (listOfNotNull(asked) + titles.filter { it.type.isEpisodicType() && plainTitle(it.name).startsWith(wanted) }).distinctBy { it.id }
    return named.filter { it.id.startsWith("tt") || it.id.startsWith("tmdb:") }.ifEmpty { named }
}

/** What stands before the colon of [title]. */
internal fun mainNameOf(title: String): String? = title.substringBefore(':', "").trim().takeIf { plainTitle(it).length >= 4 }

private fun releaseYearOf(releaseInfo: String?): Int? = Regex("""(?:19|20)\d{2}""").find(releaseInfo.orEmpty())?.value?.toInt()

/** The details of a show, or null when nobody answered. */
internal suspend fun showDetails(show: SagaTitle): MetaDetails? = try {
    MetaDetailsRepository.fetch(type = show.type, id = show.id, cacheResult = false)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

/** Puts [stop] behind [show] in every order, or at the end where the show isn't. */
internal fun MySaga.plusBehind(show: SagaStop, stop: SagaStop): MySaga = copy(orders = orders.map { order ->
    if (order.parts.any { part -> part.stops.any { sagaStopOrNull(it)?.key == stop.key } }) return@map order
    var placed = false
    order.copy(parts = order.parts.map { part ->
        val at = if (placed) -1 else part.stops.indexOfFirst { sagaStopOrNull(it)?.key == show.key }
        if (at < 0) part else {
            placed = true
            part.copy(stops = part.stops.take(at + 1) + stop.line + part.stops.drop(at + 1))
        }
    })
}).plus(stop)
