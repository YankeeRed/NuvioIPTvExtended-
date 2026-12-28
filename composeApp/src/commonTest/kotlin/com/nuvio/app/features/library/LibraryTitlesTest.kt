package com.nuvio.app.features.library

import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryTitlesTest {
    private fun saved(id: String, name: String, year: String?, type: String = "series", tmdbId: Int? = null) =
        LibraryItem(id = id, type = type, name = name, releaseInfo = year, tmdbId = tmdbId, savedAtEpochMs = 0)

    private fun recommended(name: String, year: String?, type: String = "series", id: String = "tmdb:7") =
        MetaPreview(id = id, type = type, name = name, releaseInfo = year)

    private val titles = LibraryTitles(
        listOf(
            saved("tt1", "Spirit Circle", "2026-"),
            saved("mal:2", "Overgeared", "2026", type = "anime"),
            saved("tt3", "Heat", "1995", type = "movie", tmdbId = 949),
            saved("tt4", "No Year", null),
        ),
    )

    @Test
    fun aRecommendationIsFoundUnderItsOtherId() {
        assertEquals("tt1", titles.find(recommended("Spirit Circle!", "2026"))?.id)
        assertEquals("mal:2", titles.find(recommended("Overgeared", "2026"))?.id)
        assertEquals("tt3", titles.find(recommended("Heat (Director's Cut)", "1995", "movie", "tmdb:949"))?.id)
        assertEquals("tt1", titles.find(recommended("スピリットサークル", "2026"), imdbId = "tt1")?.id)
        assertEquals("tt4", titles.find(recommended("No Year", null, id = "tt4"))?.id)
    }

    @Test
    fun aRemakeOrTheFilmOfAShowIsNotTheSame() {
        assertNull(titles.find(recommended("Heat", "2027", "movie")))
        assertNull(titles.find(recommended("Spirit Circle", "2026", "movie")))
        assertNull(titles.find(recommended("No Year", null)))
        assertNull(titles.find(recommended("Spirit Circle", null)))
        // TMDB counts films and shows apart.
        assertNull(titles.find(recommended("Other", "1995", "series", "tmdb:949")))
    }
}
