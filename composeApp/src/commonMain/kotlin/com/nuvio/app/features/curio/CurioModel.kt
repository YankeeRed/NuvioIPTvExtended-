/*
 * Adapted from Nuvio One by zoga2o3-ops and contributors (GPLv3).
 * https://github.com/zoga2o3-ops/Nuvio-One-M
 */
package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioPick
import com.nuvio.app.features.curio.engine.CurioPicks
import com.nuvio.app.features.curio.engine.CurioTitleKind
import com.nuvio.app.features.curio.engine.CurioView
import com.nuvio.app.features.curio.engine.TitleKeys
import com.nuvio.app.features.curio.engine.TitleKind
import com.nuvio.app.features.curio.engine.curioOneDecimal
import com.nuvio.app.features.home.MetaPreview

/** The chips at the top of the page, and the kinds a Home row can have. Moods only sort films and series. */
internal enum class CurioType(val kind: CurioTitleKind?, val view: CurioView) {
    All(null, CurioView.General),
    Movies(CurioTitleKind.Movie, CurioView.General),
    Series(CurioTitleKind.Series, CurioView.General),
    Documentary(null, CurioView.Documentary),
    Anime(null, CurioView.Anime);

    val hasMoods: Boolean get() = view == CurioView.General
}

/** What the page and the Home rows show for a type and mood, best first. */
internal fun CurioPicks.picksFor(type: CurioType, mood: CurioMoodId): List<CurioPick> =
    shelves.firstOrNull { it.view == type.view && it.mood == if (type.hasMoods) mood else null }
        ?.picks.orEmpty()
        .filter { type.kind == null || it.kind == type.kind }

/** The kinds of Home rows; there is none for films and series mixed. */
internal val CurioHomeTypes = listOf(CurioType.Movies, CurioType.Series, CurioType.Anime, CurioType.Documentary)

internal fun curioHomeRowKey(type: CurioType, mood: CurioMoodId): String =
    if (type.hasMoods) "${type.name}:${mood.name}" else type.name

internal data class CurioHomeRow(val key: String, val type: CurioType, val mood: CurioMoodId, val picks: List<CurioPick>)

/** The rows for the switched-on [keys], always in the same order. A row with nothing in it is left out. */
internal fun CurioPicks.homeRows(keys: Collection<String>): List<CurioHomeRow> = CurioHomeTypes.flatMap { type ->
    (if (type.hasMoods) CurioMoodId.entries else listOf(CurioMoodId.ForYou)).mapNotNull { mood ->
        val key = curioHomeRowKey(type, mood)
        if (key !in keys) return@mapNotNull null
        picksFor(type, mood).take(HOME_ROW_SIZE).takeIf { it.isNotEmpty() }?.let { CurioHomeRow(key, type, mood, it) }
    }
}

private const val HOME_ROW_SIZE = 15

internal data class CurioMoodRow(val mood: CurioMoodId, val picks: List<CurioPick>)

/** The other moods as rows under the chosen one, each with only titles that aren't on the page yet. */
internal fun CurioPicks.moodRows(type: CurioType, chosen: CurioMoodId): List<CurioMoodRow> {
    if (!type.hasMoods) return emptyList()
    val seen = picksFor(type, chosen).mapTo(HashSet()) { it.key }
    return CurioMoodId.entries.filter { it != chosen }.mapNotNull { mood ->
        val picks = picksFor(type, mood).filter { it.key !in seen }.take(HOME_ROW_SIZE)
        if (picks.size < SMALLEST_MOOD_ROW) return@mapNotNull null
        picks.forEach { seen += it.key }
        CurioMoodRow(mood, picks)
    }
}

private const val SMALLEST_MOOD_ROW = 4

/** An engine pick as the rest of the app shows a title. */
internal fun CurioPick.toPreview(): MetaPreview = MetaPreview(
    id = metaId,
    type = metaType,
    name = title,
    poster = poster,
    banner = backdrop,
    logo = logo,
    landscapePoster = backdrop,
    description = overview,
    releaseInfo = year?.toString(),
    imdbRating = rating?.takeIf { it > 0f }?.let(::curioOneDecimal),
    genres = genres,
    runtime = runtimeText(),
    ageRating = certification,
)

private fun CurioPick.runtimeText(): String? =
    runtimeMinutes?.takeIf { it > 0 }?.let { if (it >= 60) "${it / 60}h ${it % 60}m" else "${it}m" }

/** Year, rating, length and genres in one line. */
internal fun CurioPick.facts(): String = listOfNotNull(
    year?.toString(),
    rating?.takeIf { it > 0f }?.let { "★ ${curioOneDecimal(it)}" },
    runtimeText(),
    genres.take(2).joinToString(", ").takeIf { it.isNotEmpty() },
).joinToString("  ·  ")

internal fun curioKindOf(type: String): TitleKind? = when (type.trim().lowercase()) {
    "movie", "film" -> TitleKind.Movie
    "series", "show", "tv", "tvshow", "anime" -> TitleKind.Series
    else -> null
}

/** The key a title is rated under, or null when Curio can't tell what it is: a channel, or an id only one add-on knows. */
internal fun curioKeyOf(type: String, id: String): String? {
    val kind = curioKindOf(type) ?: return null
    val known = TitleKeys.normalizeId(id).let { TitleKeys.isImdb(it) || it.startsWith("tmdb:") || it.startsWith("kitsu:") }
    return if (known) TitleKeys.key(kind, id) else null
}
