package com.nuvio.app.features.search

import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.catalog.fetchCatalogPage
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
        if (found.isNotEmpty()) return Result(found, answered = true)
        val tmdb = TitleMatchFixes.search(query, series, null).map {
            MetaPreview(
                id = "tmdb:${it.tmdbId}",
                type = if (it.series) "series" else "movie",
                name = it.name,
                poster = it.poster,
                banner = it.backdrop,
                releaseInfo = it.year?.toString(),
            )
        }
        return Result(tmdb, answered = tmdb.isNotEmpty() || pages.any { it != null })
    }

    /** The one of [titles] that [name] (and [year], when known) clearly is. */
    fun clearMatch(titles: List<MetaPreview>, name: String, year: Int?): MetaPreview? {
        val wanted = plain(name).ifEmpty { return null }
        val same = titles.filter { plain(it.name) == wanted }
        if (year == null) return same.firstOrNull()
        return same.minByOrNull { yearsApart(it, year) ?: 1 }?.takeIf { (yearsApart(it, year) ?: 0) <= 1 }
    }

    private fun yearsApart(title: MetaPreview, year: Int): Int? =
        YEAR.find(title.releaseInfo.orEmpty())?.value?.toInt()?.let { kotlin.math.abs(it - year) }

    private fun plain(name: String): String =
        SportsPlatform.foldAccents(name.lowercase().replace("&", "and")).filter(Char::isLetterOrDigit)

    private val YEAR = Regex("""(?:19|20)\d{2}""")
}
