package com.nuvio.app.features.home

import com.nuvio.app.core.ui.contrast
import com.nuvio.app.core.ui.ticketPalette
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.ticket.HomePage
import com.nuvio.app.features.home.ticket.HomeSorter
import com.nuvio.app.features.home.ticket.animeIds
import com.nuvio.app.features.home.ticket.featuredFor
import com.nuvio.app.features.home.ticket.liveRowFits
import com.nuvio.app.features.home.ticket.numberedRow
import com.nuvio.app.features.home.ticket.sectionsFor
import com.nuvio.app.features.livetv.home.HomeLiveRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomePagesTest {
    private fun title(id: String, type: String, genres: List<String> = emptyList(), banner: String? = null) = MetaPreview(id, type, id, genres = genres, banner = banner)
    private fun row(key: String, title: String, vararg items: MetaPreview) =
        HomeCatalogSection(key, title, "", "add-on", CatalogTarget.Addon("https://example.com/manifest.json", "movie", key), items.toList())

    private val rows = listOf(
        row("mixed", "New", title("tt1", "movie", banner = "a"), title("tt2", "series", banner = "b"), title("kitsu:5", "series", banner = "c")),
        row("anime", "Top anime", title("tt3", "series"), title("tt4", "movie")),
        row("films", "Popular films", title("tt5", "movie")),
    )
    private val sorter = HomeSorter(animeIds(rows, setOf("tt9")))

    @Test fun everyTitleHasOnePage() {
        assertEquals(HomePage.Movies, sorter.pageOf("movie", "tt1"))
        assertEquals(HomePage.Series, sorter.pageOf("series", "tt2"))
        assertEquals(HomePage.Anime, sorter.pageOf("series", "kitsu:5"))
        // In a row called anime, or learned from its details.
        assertEquals(HomePage.Anime, sorter.pageOf("movie", "tt4"))
        assertEquals(HomePage.Anime, sorter.pageOf("series", "tt9"))
        assertTrue(sorter.fits(HomePage.All, "podcast", "x"))
    }

    @Test fun pagesKeepOnlyTheirOwnTitles() {
        assertEquals(rows.map { it.key }.toSet(), sectionsFor(HomePage.All, rows, sorter).keys)
        val movies = sectionsFor(HomePage.Movies, rows, sorter)
        assertEquals(setOf("mixed", "films"), movies.keys)
        assertEquals(listOf("tt1"), movies.getValue("mixed").items.map { it.id })
        assertEquals(setOf("mixed", "anime"), sectionsFor(HomePage.Anime, rows, sorter).keys)
        assertTrue(sectionsFor(HomePage.Live, rows, sorter).isEmpty())
    }

    @Test fun channelsOfAddonsAreLiveNotSeries() {
        val football = row("football", "American Football - TV", title("nfl-network", "tv"), title("game:1", "events"))
        // An add-on that calls its shows "tv" as well.
        val shows = row("shows", "Trending - TV", title("tmdb:1399", "tv"), title("tt0944947", "tv"))
        val all = rows + football + shows
        assertEquals(listOf("nfl-network", "game:1"), sectionsFor(HomePage.Live, all, sorter).getValue("football").items.map { it.id })
        assertEquals(setOf("football"), sectionsFor(HomePage.Live, all, sorter).keys)
        assertTrue("football" !in sectionsFor(HomePage.Series, all, sorter))
        assertEquals(2, sectionsFor(HomePage.Series, all, sorter).getValue("shows").items.size)
        assertTrue("football" in sectionsFor(HomePage.All, all, sorter))
    }

    @Test fun theBigTicketFillsUpFromThePagesRows() {
        val chosen = listOf(title("tt7", "movie", banner = "d"))
        assertEquals(chosen, featuredFor(HomePage.All, chosen, rows, sorter))
        val movies = sectionsFor(HomePage.Movies, rows, sorter).values.toList()
        assertEquals(listOf("tt7", "tt1"), featuredFor(HomePage.Movies, chosen, movies, sorter).map { it.id })
        assertTrue(featuredFor(HomePage.Live, chosen, rows, sorter).isEmpty())
    }

    @Test fun thePopularRowGetsTheNumbers() {
        val order = rows.map { HomeCatalogSettingsItem(it.key, it.title, "add-on") }
        assertEquals("anime", numberedRow(order, rows.associateBy { it.key }))
        assertEquals("mixed", numberedRow(order, mapOf("mixed" to rows[0])))
        assertEquals(null, numberedRow(order, emptyMap()))
    }

    @Test fun liveRowsGoToTheirPage() {
        fun on(row: HomeLiveRow) = HomePage.entries.filter { liveRowFits(it, row) }
        assertEquals(listOf(HomePage.All, HomePage.Live), on(HomeLiveRow.sports()))
        assertEquals(listOf(HomePage.All, HomePage.Live), on(HomeLiveRow.recordings()))
        assertEquals(listOf(HomePage.All), on(HomeLiveRow.downloads()))
        assertEquals(listOf(HomePage.All, HomePage.Movies), on(HomeLiveRow.vod(HomeLiveRow.VOD_RECENT_MOVIES)))
        assertEquals(listOf(HomePage.All, HomePage.Series), on(HomeLiveRow.vod(HomeLiveRow.VOD_RECENT_SERIES)))
    }

    @Test fun everyColorCanBeRead() {
        ((0 until 360 step 5).map { ticketPalette(it.toFloat()) } + TicketPalette.Amber + TicketPalette.Live).forEach { colors ->
            assertTrue(contrast(colors.accent, colors.card) >= 6f, "accent on the card of $colors")
            assertTrue(contrast(colors.accent, colors.onAccent) >= 6f, "letters on the accent of $colors")
            assertTrue(contrast(colors.text, colors.card) >= 10f, "text of $colors")
            assertTrue(contrast(colors.muted, colors.card) >= 4.5f, "quiet text of $colors")
        }
        // A grey picture says nothing about color.
        assertEquals(TicketPalette.Amber, ticketPalette(IntArray(64) { 0xFF777777.toInt() }))
    }
}
