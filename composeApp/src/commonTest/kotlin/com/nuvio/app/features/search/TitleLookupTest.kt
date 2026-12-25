package com.nuvio.app.features.search

import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleLookupTest {
    private fun title(id: String, name: String, year: String?) = MetaPreview(id = id, type = "movie", name = name, releaseInfo = year)
    private val titles = listOf(title("new", "Halloween", "2018"), title("old", "Halloween", "1978"), title("kills", "Halloween Kills", "2021"))

    @Test
    fun onlyTheVeryNameInTheRightYearMatches() {
        assertEquals("old", TitleLookup.clearMatch(titles, "halloween", 1978)?.id)
        assertEquals("new", TitleLookup.clearMatch(titles, "Halloween", null)?.id)
        assertNull(TitleLookup.clearMatch(titles, "Halloween", 2007))
        assertNull(TitleLookup.clearMatch(titles, "Hallo", null))
        assertEquals("p", TitleLookup.clearMatch(listOf(title("p", "Pokémon & Friends", null)), "Pokemon and Friends", 2020)?.id)
    }
}
