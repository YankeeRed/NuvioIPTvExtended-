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
    return specials.filter { special -> apart(special) <= 1 && stop.names.any { TitleLookup.nearlySame(it, special.title) } }.singleOrNull()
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

/** The specials of [shows] the way the user's add-ons list them, for Gemini to put in their place. */
internal fun toldSpecials(shows: List<Pair<SagaStop, List<MetaVideo>>>, today: String): List<String> = shows.flatMap { (show, specials) ->
    specials.filter { it.title.isNotBlank() && (it.released?.take(10) ?: "") <= today }.map { special ->
        val stop = special.asStop(show)
        val name = stop.name.filterNot { it == '\n' || it == '\r' }.take(TOLD_NAME)
        "$name (${stop.year})" + special.runtime?.takeIf { it > 0 }?.let { ", $it minutes" }.orEmpty()
    }
}.distinct().take(TOLD_SPECIALS)

/** Looks the specials up: of the shows on the [line], or of the one called [title] when there are none yet. */
internal suspend fun findToldSpecials(title: String, line: List<SagaStop>): List<String> = withTimeoutOrNull(LOOK_MS) {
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
        val details = coroutineScope { shows.take(TOLD_SHOWS).map { (stop, show) -> async { stop to showDetails(show)?.specials().orEmpty() } }.awaitAll() }
        toldSpecials(details, CurrentDateProvider.todayIsoDate())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }
}.orEmpty()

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
