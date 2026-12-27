package com.nuvio.app.features.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.requiredExtraNames
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** More Like This without an account: what the add-ons' catalogs have in the same genres. */
internal object SimilarTitles {
    private const val GENRES = 4
    private const val CATALOGS_PER_GENRE = 2
    private const val TIMEOUT_MS = 12_000L

    /** Empty when it was switched off, the genres aren't known or no add-on sorts by genre. */
    suspend fun find(meta: MetaDetails): List<MetaPreview> = withContext(Dispatchers.Default) {
        val tmdb = TmdbSettingsRepository.snapshot()
        if (tmdb.enabled && !tmdb.useMoreLikeThis) return@withContext emptyList()
        AddonRepository.initialize()
        val catalogs = AddonRepository.uiState.value.addons.enabledAddons().mapNotNull { it.manifest }
            .flatMap { manifest -> manifest.catalogs.map { manifest.transportUrl to it } }
            .filter { (_, catalog) -> catalog.type.isEpisodicType() == meta.type.isEpisodicType() }
        val requests = telling(meta.genres).take(GENRES).flatMap { genre ->
            catalogs.mapNotNull { (url, catalog) -> genreOption(catalog, genre)?.let { Triple(url, catalog, it) } }.take(CATALOGS_PER_GENRE)
        }
        val pages = coroutineScope {
            requests.map { (url, catalog, option) ->
                async {
                    try {
                        withTimeoutOrNull(TIMEOUT_MS) {
                            fetchCatalogPage(manifestUrl = url, type = catalog.type, catalogId = catalog.id, genre = option).items
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll()
        }
        rank(meta, pages.filterNotNull())
    }

    /** The genres that say the most first: nearly everything is also a drama. */
    fun telling(genres: List<String>): List<String> =
        genres.distinctBy(::plain).sortedBy { BROAD.indexOf(plain(it)) }

    /** How [catalog] writes [genre], when it can be asked for just that. */
    fun genreOption(catalog: AddonCatalog, genre: String): String? {
        if (catalog.requiredExtraNames().any { !it.equals("genre", ignoreCase = true) }) return null
        return catalog.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
            ?.options?.firstOrNull { plain(it) == plain(genre) }
    }

    /** The titles sharing the most genres with [meta], then those from around its time, then the popular ones. */
    fun rank(meta: MetaDetails, pages: List<List<MetaPreview>>, count: Int = 20): List<MetaPreview> {
        val wanted = meta.genres.map(::plain).toSet()
        val year = year(meta.releaseInfo)
        val place = mutableMapOf<Pair<String, String>, Int>()
        val lists = mutableMapOf<Pair<String, String>, Int>()
        pages.forEach { page ->
            page.distinctBy { it.type to it.id }.forEachIndexed { i, title ->
                val key = title.type to title.id
                place[key] = minOf(i, place[key] ?: i)
                lists[key] = (lists[key] ?: 0) + 1
            }
        }
        fun score(title: MetaPreview): Double {
            val key = title.type to title.id
            val genres = title.genres.map(::plain).toSet()
            // Without genres, in how many of the lists it is says something similar.
            val alike = if (genres.isEmpty()) 0.15 * lists.getValue(key) else wanted.intersect(genres).size.toDouble() / wanted.union(genres).size
            // Animation and live action are seldom alike, whatever else they share.
            val otherKind = genres.isNotEmpty() && (ANIMATION in genres) != (ANIMATION in wanted)
            val apart = year(title.releaseInfo)?.let { other -> year?.let { abs(it - other) } } ?: 10
            return 100 * alike - (if (otherKind) 50 else 0) - 0.5 * apart.coerceAtMost(40) - 0.2 * place.getValue(key)
        }
        return pages.flatten().distinctBy { it.type to it.id }
            .filter { it.id != meta.id && it.id != meta.imdbId && plain(it.name) != plain(meta.name) && !it.poster.isNullOrBlank() }
            .sortedByDescending(::score)
            .distinctBy { plain(it.name) }
            .take(count)
    }

    private fun year(text: String?): Int? = YEAR.find(text.orEmpty())?.value?.toInt()

    private fun plain(text: String): String =
        text.lowercase().filter(Char::isLetterOrDigit).let { if (it == "sciencefiction") "scifi" else it }

    private const val ANIMATION = "animation"
    private val BROAD = listOf("action", "comedy", "drama")
    private val YEAR = Regex("""(?:19|20)\d{2}""")
}

/** [meta], and a moment later with similar titles when it came without any. The page doesn't wait for them. */
@Composable
internal fun rememberWithSimilarTitles(meta: MetaDetails, isLoading: Boolean): MetaDetails {
    val missing = !isLoading && meta.moreLikeThis.isEmpty()
    val similar by produceState(emptyList<MetaPreview>(), meta.type, meta.id, meta.genres, missing) {
        value = if (missing) SimilarTitles.find(meta) else emptyList()
    }
    return remember(meta, similar) {
        if (similar.isEmpty() || meta.moreLikeThis.isNotEmpty()) meta else meta.copy(moreLikeThis = similar, moreLikeThisSource = null)
    }
}
