package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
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

/** What tells a special from its show and from the other ones. */
internal fun specialRef(showId: String, episode: Int): String = "$showId#special$episode"

internal val SagaTitle.ref: String get() = special?.let { specialRef(id, it) } ?: id

internal fun MetaDetails.specials(): List<MetaVideo> = videos.filter { it.season == 0 && it.episode != null }.distinctBy { it.episode }

private val SagaVideoYear = Regex("""^(?:19|20)\d{2}""")

internal val MetaVideo.releaseYear: Int? get() = SagaVideoYear.find(released.orEmpty())?.value?.toInt()

/** The one of [specials] that [stop] is; null when none or several could be meant. */
internal fun specialFor(stop: SagaStop, specials: List<MetaVideo>, show: SagaStop? = null): MetaVideo? {
    // "KonoSuba: OVA 2", as asStop writes it.
    if (show != null) specials.firstOrNull { special -> plainTitle(special.asStop(show).name).let { its -> stop.names.any { plainTitle(it) == its } } }?.let { return it }
    fun apart(special: MetaVideo) = special.releaseYear?.let { kotlin.math.abs(it - stop.year) } ?: 0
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
private const val LOOK_MS = 15_000L

/** What the user's add-ons list, for Gemini. */
internal data class ToldEpisodes(val specials: List<String> = emptyList(), val seasons: List<String> = emptyList())

/** When each season of [show] began, if it has several. */
internal fun toldSeasons(show: SagaStop, videos: List<MetaVideo>): List<String> {
    val began = videos.filter { (it.season ?: 0) > 0 }.groupBy { it.season!! }
        .mapNotNull { (season, episodes) -> episodes.mapNotNull { it.released?.take(10)?.takeIf(SagaVideoYear::containsMatchIn) }.minOrNull()?.let { season to it } }
        .sortedBy { it.first }
    if (began.size < 2 || show.year == 0) return emptyList()
    return began.map { (season, day) -> "${show.copy(seasons = season..season, episodes = null).line}: $day".filterNot { it == '\n' || it == '\r' } }
}

/** The specials of [shows] the way the user's add-ons list them, for Gemini to put in their place. */
internal fun toldSpecials(shows: List<Pair<SagaStop, List<MetaVideo>>>, today: String): List<String> = shows.flatMap { (show, specials) ->
    specials.filter { it.title.isNotBlank() && (it.released?.take(10) ?: "") <= today }.map { special ->
        val stop = special.asStop(show)
        val name = stop.name.filterNot { it == '\n' || it == '\r' }.take(TOLD_NAME)
        "$name (${special.releaseYear ?: "year not known"})" + special.runtime?.takeIf { it > 0 }?.let { ", $it minutes" }.orEmpty()
    }
}.distinct().take(TOLD_SPECIALS)

/** Looks the specials and seasons up: of the shows on the [line], or of the one called [title] when there are none yet. */
internal suspend fun findToldEpisodes(title: String, line: List<SagaStop>): ToldEpisodes = withTimeoutOrNull(LOOK_MS) {
    try {
        SagaTitles.load()
        val known = line.filter { it.isShow }.mapNotNull { stop -> SagaTitles.answers.value[stop.titleKey]?.title?.let { stop to it } }
            .filter { (_, show) -> show.special == null }.distinctBy { (_, show) -> show.id }
        val shows = known.ifEmpty {
            val year = Regex("""\((\d{4})\)\s*$""").find(title)
            val name = title.substring(0, year?.range?.first ?: title.length).trim()
            val found = TitleLookup.identify(listOf(name), series = true, year = year?.groupValues?.get(1)?.toInt()).first
            listOfNotNull(found?.let { SagaStop(listOf(it.name), releaseYearOf(it.releaseInfo) ?: 0, isShow = true) to SagaTitle(it.id, it.type, it.name) })
        }
        val details = coroutineScope { shows.take(TOLD_SHOWS).map { (stop, show) -> async { stop to showDetails(show) } }.awaitAll() }
        ToldEpisodes(
            specials = toldSpecials(details.map { (stop, meta) -> stop to meta?.specials().orEmpty() }, CurrentDateProvider.todayIsoDate()),
            seasons = details.flatMap { (stop, meta) -> toldSeasons(stop, meta?.videos.orEmpty()) }.distinct().take(TOLD_SPECIALS),
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        ToldEpisodes()
    }
} ?: ToldEpisodes()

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
