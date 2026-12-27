package com.nuvio.app.features.details

import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonExtraProperty
import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SimilarTitlesTest {
    private val meta = MetaDetails(
        id = "tt1", type = "series", name = "KonoSuba", releaseInfo = "2016-", genres = listOf("Animation", "Comedy", "Fantasy"),
    )

    private fun title(name: String, vararg genres: String, year: String = "2018", poster: String? = "p") =
        MetaPreview(id = name, type = "series", name = name, poster = poster, releaseInfo = year, genres = genres.toList())

    @Test
    fun sharedGenresComeFirst() {
        val live = title("Live", "Comedy", "Fantasy")
        val close = title("Close", "Animation", "Comedy", "Fantasy")
        val far = title("Far", "Animation", "Crime", "Drama")
        assertEquals(listOf("Close", "Live", "Far").toSet(), SimilarTitles.rank(meta, listOf(listOf(live, far), listOf(close))).map { it.name }.toSet())
        assertEquals("Close", SimilarTitles.rank(meta, listOf(listOf(live, far), listOf(close))).first().name)
        val old = title("Old", "Animation", "Comedy", "Fantasy", year = "1980")
        assertEquals(listOf("Close", "Old"), SimilarTitles.rank(meta, listOf(listOf(old, close))).map { it.name })
    }

    @Test
    fun leavesOutTheTitleItselfAndBlankCards() {
        val pages = listOf(listOf(title("tt1"), title("Konosuba"), title("Bare", poster = null), title("Kept"), title("Kept")))
        assertEquals(listOf("Kept"), SimilarTitles.rank(meta, pages).map { it.name })
        assertEquals(emptyList(), SimilarTitles.rank(meta, emptyList()))
    }

    @Test
    fun asksOnlyCatalogsWithTheGenre() {
        val genre = AddonExtraProperty(name = "genre", options = listOf("Sci-Fi", "Drama"))
        val catalog = AddonCatalog(type = "series", id = "top", name = "Popular", extra = listOf(genre))
        assertEquals("Sci-Fi", SimilarTitles.genreOption(catalog, "Science Fiction"))
        assertNull(SimilarTitles.genreOption(catalog, "Western"))
        assertNull(SimilarTitles.genreOption(catalog.copy(extraRequired = listOf("search")), "Drama"))
        assertEquals(listOf("Fantasy", "Comedy", "Drama"), SimilarTitles.telling(listOf("Drama", "Comedy", "Fantasy")))
    }
}
