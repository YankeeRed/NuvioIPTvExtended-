package com.nuvio.app.features.library

import com.nuvio.app.features.details.MetaExternalRating
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class LibraryRatingsTest {
    private val tmdb = "https://image.tmdb.org/t/p/w500/abc.jpg"
    private val drawnOn = "https://posters.example.org/poster/series/tt1234567"
    private val ratings = listOf(MetaExternalRating("imdb", 7.4))

    private fun saved(poster: String?, id: String = "tt1234567", imdbId: String? = null) =
        LibraryItem(id = id, type = "series", name = "Show", poster = poster, imdbId = imdbId, savedAtEpochMs = 0)

    @Test fun plainPicturesStayAndOthersAreReplaced() {
        assertEquals(tmdb, plainPosterUrl(tmdb, "tt1234567"))
        assertEquals("https://artworks.thetvdb.com/a.jpg", plainPosterUrl("https://artworks.thetvdb.com/a.jpg", "tvdb:1"))
        assertEquals(tmdb, plainPosterUrl("$drawnOn?fallback=https%3A%2F%2Fimage.tmdb.org%2Ft%2Fp%2Fw500%2Fabc.jpg&lang=en", "tt1234567"))
        assertEquals("https://images.metahub.space/poster/medium/tt1234567/img", plainPosterUrl(drawnOn, "tt1234567"))
        assertNull(plainPosterUrl(drawnOn, "kitsu:12"))
    }

    @Test fun aPosterWithItsOwnRatingsIsSwappedOnlyWhenTheAppHasRatings() {
        val item = saved(drawnOn)
        assertEquals(drawnOn, item.toLibraryPreview("", null).poster)
        assertEquals(drawnOn, item.toLibraryPreview("", emptyList()).poster)
        val preview = item.toLibraryPreview("", ratings)
        assertEquals("https://images.metahub.space/poster/medium/tt1234567/img", preview.poster)
        // Shown when there is no such poster.
        assertEquals(drawnOn, preview.rawPosterUrl)
        assertNull(saved(tmdb).toLibraryPreview("", ratings).rawPosterUrl)
    }

    @Test fun withoutAPlainPictureTheRatingsStayAway() {
        assertFalse(saved(drawnOn, id = "kitsu:12").canShowRatings())
        assertEquals(drawnOn, saved(drawnOn, id = "kitsu:12").toLibraryPreview("", ratings).poster)
    }
}
