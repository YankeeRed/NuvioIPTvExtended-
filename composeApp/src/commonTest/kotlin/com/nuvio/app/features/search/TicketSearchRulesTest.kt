package com.nuvio.app.features.search

import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watchprogress.CountedEpisode
import com.nuvio.app.features.watchprogress.ShowProgress
import com.nuvio.app.features.watchprogress.showProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TicketSearchRulesTest {
    private fun section(vararg names: String) = HomeCatalogSection(
        "k${names.first()}", "Results", "", "Add-on", CatalogTarget.Library("", ""),
        names.map { MetaPreview(id = it, type = "series", name = it, poster = "p") },
    )

    private fun best(query: String, vararg sections: HomeCatalogSection) = bestMatch(query, sections.toList())?.name

    @Test
    fun `the exact name comes before names that go on`() {
        assertEquals("Black Clover", best("black clover", section("Black Clover: Sword of the Wizard King"), section("Black Clover")))
        assertEquals("Rurouni Kenshin (1996)", best("rurouni kenshin", section("Rurouni Kenshin: The Final", "Rurouni Kenshin (1996)")))
    }

    @Test
    fun `a name that starts with it comes before one that has it somewhere`() {
        assertEquals("Hunger Pangs", best("hunger", section("The Hunger Games", "Hunger Pangs")))
        assertEquals("The Hunger Games", best("hunger", section("Something else", "The Hunger Games")))
    }

    @Test
    fun `the add-on decides between equals`() = assertEquals("Hunger One", best("hunger", section("Hunger One", "Hunger Two")))

    @Test
    fun `no name has it`() {
        assertNull(best("naruto", section("Black Clover")))
        assertNull(best("-", section("Black Clover")))
        assertNull(bestMatch("black clover", listOf(section("Black Clover").let { it.copy(items = it.items.map { item -> item.copy(poster = null) }) })))
    }

    private val episodes = listOf(CountedEpisode(2, 1, 3L), CountedEpisode(1, 1, 1L), CountedEpisode(1, 2, 2L), CountedEpisode(2, 2, 4L), CountedEpisode(2, 3, 5_000L))

    private fun after(vararg watched: Pair<Int, Int>) = showProgress(episodes, 1_000L) { season, episode -> season to episode in watched }

    @Test
    fun `what comes next is counted over all seasons`() {
        assertEquals(ShowProgress(0, 4, null), after())
        assertEquals(ShowProgress(2, 4, 3), after(1 to 1, 1 to 2))
        assertEquals(ShowProgress(1, 4, 4), after(2 to 1))
    }

    @Test
    fun `after the newest one only the skipped ones are left`() {
        assertEquals(ShowProgress(3, 4, 2), after(1 to 1, 2 to 1, 2 to 2))
        assertEquals(ShowProgress(4, 4, null), after(1 to 1, 1 to 2, 2 to 1, 2 to 2))
        assertNull(showProgress(emptyList(), 1_000L) { _, _ -> true })
    }
}
