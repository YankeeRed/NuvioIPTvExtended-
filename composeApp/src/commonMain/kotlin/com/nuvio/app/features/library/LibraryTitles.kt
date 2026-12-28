package com.nuvio.app.features.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.media.isEpisodicType
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.sagas.plainTitle
import com.nuvio.app.features.tmdb.TmdbService

/** Finds what is in the library under another id: recommendations come with those of TMDB, most add-ons use IMDb's. */
internal class LibraryTitles(items: List<LibraryItem>) {
    private val byId = mutableMapOf<Pair<Boolean, String>, LibraryItem>()
    private val byName = mutableMapOf<Triple<Boolean, String, String>, LibraryItem>()

    init {
        items.forEach { item ->
            val episodic = item.type.isEpisodicType()
            listOfNotNull(item.id, item.imdbId, item.tmdbId?.let { "$TMDB$it" }).forEach { byId.getOrPut(episodic to it) { item } }
            nameKey(episodic, item.name, item.releaseInfo)?.let { byName.getOrPut(it) { item } }
        }
    }

    val isEmpty = items.isEmpty()

    /** The saved title that [item] is, by either id or else by its name and first year. */
    fun find(item: MetaPreview, imdbId: String? = null): LibraryItem? {
        val episodic = item.type.isEpisodicType()
        return byId[episodic to item.id] ?: imdbId?.let { byId[episodic to it] }
            ?: nameKey(episodic, item.name, item.releaseInfo)?.let(byName::get)
    }

    private fun nameKey(episodic: Boolean, name: String, releaseInfo: String?): Triple<Boolean, String, String>? {
        val plain = plainTitle(name).ifEmpty { return null }
        // Without a year it could be a remake.
        return Triple(episodic, plain, YEAR.find(releaseInfo.orEmpty())?.value ?: return null)
    }

    companion object {
        const val TMDB = "tmdb:"
        private val YEAR = Regex("""(?:19|20)\d{2}""")
    }
}

@Composable
internal fun rememberLibraryTitles(): LibraryTitles {
    val library by remember {
        LibraryRepository.ensureLoaded()
        LibraryRepository.uiState
    }.collectAsStateWithLifecycle()
    return remember(library.items) { LibraryTitles(library.items) }
}

/** What [item] is saved as. When name and year don't say it, TMDB is asked for its IMDb id. */
@Composable
internal fun rememberSavedAs(item: MetaPreview, titles: LibraryTitles): LibraryItem? {
    var imdbId by remember(item.id, item.type) { mutableStateOf<String?>(null) }
    val saved = remember(item, titles, imdbId) { titles.find(item, imdbId) }
    val unsure = saved == null && !titles.isEmpty
    LaunchedEffect(item.id, item.type, unsure) {
        val tmdbId = item.id.takeIf { it.startsWith(LibraryTitles.TMDB) }?.removePrefix(LibraryTitles.TMDB)?.toIntOrNull()
        if (unsure && imdbId == null && tmdbId != null) imdbId = TmdbService.tmdbToImdb(tmdbId, item.type)
    }
    return saved
}
