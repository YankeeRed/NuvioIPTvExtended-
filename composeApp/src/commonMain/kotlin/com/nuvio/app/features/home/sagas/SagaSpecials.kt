package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.search.TitleLookup
import kotlinx.coroutines.CancellationException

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
internal fun specialFor(stop: SagaStop, specials: List<MetaVideo>): MetaVideo? {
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
