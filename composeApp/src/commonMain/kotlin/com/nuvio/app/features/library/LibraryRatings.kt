package com.nuvio.app.features.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.poster.withCustomPosterUrl
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.mdblist.MdbListSettings
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import io.ktor.http.Url
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/** The ratings of saved titles, kept so they're there at once when the Library opens again. */
private val shownRatings = MutableStateFlow<Map<String, List<MetaExternalRating>>>(emptyMap())

/** How many titles one question to MDBList holds. */
private const val AskedAtOnce = 200

internal val LibraryItem.ratingsKey: String get() = "$type|$id"

/** The ratings to put on the posters of [items], the same ones the details page has. Empty while that's off. */
@Composable
internal fun rememberLibraryRatings(items: List<LibraryItem>): Map<String, List<MetaExternalRating>> {
    val settings by remember {
        MdbListSettingsRepository.ensureLoaded()
        MdbListSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val ratings by shownRatings.collectAsStateWithLifecycle()
    val on = settings.isActive && settings.showOnPosters
    val titles = remember(items) { items.distinctBy { it.ratingsKey } }
    LaunchedEffect(titles, settings) {
        if (on) loadRatings(titles, settings) { more -> shownRatings.value += more }
    }
    return if (on) ratings else emptyMap()
}

internal suspend fun loadRatings(items: List<LibraryItem>, settings: MdbListSettings, onRatings: (Map<String, List<MetaExternalRating>>) -> Unit) {
    items.chunked(AskedAtOnce).forEach { some ->
        val found = coroutineScope {
            some.map { item -> async { item.ratingsKey to MdbListMetadataService.ratingsFor(item, settings) } }.awaitAll()
        }.filter { it.second.isNotEmpty() }
        if (found.isNotEmpty()) onRatings(found.toMap())
    }
}

private suspend fun MdbListMetadataService.ratingsFor(item: LibraryItem, settings: MdbListSettings): List<MetaExternalRating> =
    ratingsFor(item.type, listOfNotNull(item.imdbId, item.id, item.tmdbId?.let { "tmdb:$it" }), settings).ifEmpty {
        // MDBList doesn't know it; the title may have been saved with its IMDb rating.
        item.imdbRating?.toDoubleOrNull()?.takeIf { it > 0.0 && settings.useImdb }
            ?.let { listOf(MetaExternalRating(MdbListMetadataService.PROVIDER_IMDB, it)) }.orEmpty()
    }

/**
 * What the Library shows for a saved title. With [ratings] of our own to draw, the picture is one without ratings:
 * some add-ons send posters that already have a few drawn on, each in its own way.
 */
internal fun LibraryItem.toLibraryPreview(posterPattern: String, ratings: List<MetaExternalRating>?): MetaPreview {
    val preview = toMetaPreview()
    if (!ratings.isNullOrEmpty()) {
        val plain = plainPosterUrl(rawPosterUrl ?: poster, imdbId ?: id)
        if (plain != null) return preview.copy(poster = plain, rawPosterUrl = poster?.takeIf { it != plain })
    }
    return if (posterPattern.isNotBlank()) preview.withCustomPosterUrl(posterPattern) else preview
}

/** Whether the ratings can be drawn on this title's picture without standing on top of others. */
internal fun LibraryItem.canShowRatings(): Boolean = plainPosterUrl(rawPosterUrl ?: poster, imdbId ?: id) != null

/** Where pictures come from as they were made, with nothing drawn on. */
private val PlainPosterHosts = listOf(
    "image.tmdb.org", "metahub.space", "thetvdb.com", "kitsu.app", "kitsu.io", "anilist.co", "myanimelist.net",
    "fanart.tv", "trakt.tv", "simkl.in", "simkl.com", "media-amazon.com", "tvmaze.com",
)

/** [url] itself when it is a plain picture, else the plain one it was made from, else the title's common poster. */
internal fun plainPosterUrl(url: String?, id: String): String? {
    if (!url.isNullOrBlank() && !url.startsWith("http")) return url // a file of the app's own
    val parsed = url?.let { runCatching { Url(it) }.getOrNull() }
    if (parsed != null && isPlain(parsed)) return url
    // Add-ons that draw on posters often say which picture to show when they can't.
    val original = parsed?.parameters?.get("fallback")?.takeIf { it.startsWith("http") }
    if (original != null && runCatching { isPlain(Url(original)) }.getOrDefault(false)) return original
    val imdb = id.takeIf { it.startsWith("tt") }?.substringBefore(':') ?: return null
    return "https://images.metahub.space/poster/medium/$imdb/img"
}

private fun isPlain(url: Url): Boolean = PlainPosterHosts.any { url.host == it || url.host.endsWith(".$it") }
