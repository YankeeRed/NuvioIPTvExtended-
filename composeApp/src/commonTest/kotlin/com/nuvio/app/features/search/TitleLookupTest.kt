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

    @Test
    fun anAnimeIsKnownByAnyOfItsNames() {
        val bofuriNames = listOf(
            "BOFURI: I Don't Want to Get Hurt, so I'll Max Out My Defense. Season 2",
            "Itai no wa Iya nano de Bougyoryoku ni Kyokufuri Shitai to Omoimasu. 2", "因为太怕痛就全点防御力了。",
        )
        assertEquals(true, AnimeNames.isOneOf("Itai Bougyoryoku ni Kyokufuri Shitai to Omoimasu 2", bofuriNames))
        assertEquals(true, AnimeNames.isOneOf("因为太怕痛就全点防御力了", bofuriNames))
        val alya = listOf("Alya Sometimes Hides Her Feelings in Russian", "Tokidoki Bosotto Rossiya-go de Dereru Tonari no Alya-san")
        assertEquals(true, AnimeNames.isOneOf("Tokidoki Bosotto Russiago de Dereru Tonari no Alya-san", alya))
        assertEquals(true, AnimeNames.isOneOf("Tensei Shitara Ken Deshita II", listOf("Reincarnated as a Sword", "Tensei Shitara Ken Deshita")))
        assertEquals(false, AnimeNames.isOneOf("Tensei Shitara Ken Deshita", listOf("Tensei Shitara Slime Datta Ken")))
        assertEquals("BOFURI: I Don't Want to Get Hurt, so I'll Max Out My Defense.", AnimeNames.withoutSeason(bofuriNames[0]))
    }

    @Test
    fun aniListAnswersAreRead() {
        val body = """{"data":{"Page":{"media":[{"title":{"english":null,"romaji":"Tenken","native":"転剣"},"synonyms":["Sword"]}]}}}"""
        assertEquals(listOf(listOf("Tenken", "転剣", "Sword")), AnimeNames.parse(body))
        assertNull(AnimeNames.parse("busy"))
    }

    @Test
    fun theLikeliestTitleIsOnTop() {
        val found = listOf(title("1", "Selina's Gold", null), title("2", "Gold Rush Gang", null), title("3", "Vermeil in Gold", "2022"))
        assertEquals("3", TitleLookup.ranked(found, listOf("Vermeil in Gold", "Kinsou no Vermeil"), true, null).first().id)
        assertEquals("s", TitleLookup.clearMatch(listOf(title("s", "Sword Art Online Abridged", "2013"), title("o", "Sword Art Online", "2012")), "SAO Abridged", null)?.id)
        assertNull(TitleLookup.clearMatch(listOf(title("s", "Sword Art Online", "2012")), "SAO Abridged", null))
    }

    private val bofuri = title("b", "BOFURI: I Don\u2019t Want to Get Hurt, so I\u2019ll Max Out My Defense.", "2020-")

    @Test
    fun aLaterSeasonAndOtherSpellingsAreStillTheShow() {
        fun match(name: String, year: Int? = null, series: Boolean = true) = TitleLookup.clearMatch(listOf(bofuri) + titles, name, year, series)?.id
        assertEquals("b", match("BOFURI I Don't Want to Get Hurt So I'll Max Out My Defense", 2023))
        assertEquals("b", match("Bofuri"))
        assertEquals("b", match("Bofuri I Dont Want to Get Hurt so Ill Max Out My Defence"))
        assertNull(match("Bofuri", 2015))
        assertNull(match("I Want to Get Out"))
    }

    @Test
    fun aSharedBeginningIsNotEnough() {
        val trek = listOf(title("1", "Star Trek: Discovery", "2017"), title("2", "Star Trek: Picard", "2020"))
        assertNull(TitleLookup.clearMatch(trek, "Star Trek", null, series = true))
        val parts = listOf(title("1", "The Long Name of the Film Part 1", null))
        assertNull(TitleLookup.clearMatch(parts, "The Long Name of the Film Part 2", null))
    }

    @Test
    fun longNamesAreAlsoSearchedByTheirBeginning() {
        assertEquals(listOf("Bofuri I Don't Want", "Bofuri I Don't", "Bofuri"), TitleLookup.queries("Bofuri I Don\u2019t Want"))
        assertEquals(listOf("The Film"), TitleLookup.queries("The Film"))
    }

    @Test
    fun aNumberedFilmIsFoundWithoutItsNumber() {
        val films = listOf(
            title("1", "Rurouni Kenshin Part I: Origins", "2012"),
            title("2", "Rurouni Kenshin Part II: Kyoto Inferno", "2014"),
            title("3", "Rurouni Kenshin Part III: The Legend Ends", "2014"),
            title("arc", "Rurouni Kenshin: New Kyoto Arc: Cage of Flames", "2011"),
        )
        assertEquals("1", TitleLookup.clearMatch(films, "Rurouni Kenshin", 2012)?.id)
        assertEquals("2", TitleLookup.clearMatch(films, "Rurouni Kenshin: Kyoto Inferno", 2014)?.id)
        assertEquals("3", TitleLookup.clearMatch(films, "Rurouni Kenshin: The Legend Ends", 2014)?.id)
        assertNull(TitleLookup.clearMatch(films, "Rurouni Kenshin", 2014))
        assertEquals("o", TitleLookup.clearMatch(listOf(title("o", "Rurouni Kenshin: Origins", "2012")), "Rurouni Kenshin Part I: Origins", 2012)?.id)
    }

    @Test
    fun theFirstPartIsFoundWithoutItsNumber() {
        val films = listOf(
            title("castle", "Demon Slayer: Kimetsu no Yaiba Infinity Castle", "2025"),
            title("train", "Demon Slayer -Kimetsu no Yaiba- The Movie: Mugen Train", "2020"),
            title("hashira", "Demon Slayer: Kimetsu no Yaiba -To the Hashira Training-", "2024"),
        )
        val castle = "Demon Slayer: Kimetsu no Yaiba The Movie: Infinity Castle"
        assertEquals("castle", TitleLookup.clearMatch(films, "$castle Part 1", 2025)?.id)
        assertNull(TitleLookup.clearMatch(films, "$castle Part 2", 2027))
        assertNull(TitleLookup.clearMatch(films, "$castle Part 2", 2026))
        assertEquals("d", TitleLookup.clearMatch(listOf(title("d", "Dune", "2021"), title("two", "Dune: Part Two", "2024")), "Dune: Part One", 2021)?.id)
        val hallows = listOf(title("h1", "The Deathly Hallows: Part 1", "2010"), title("h2", "The Deathly Hallows: Part 2", "2011"))
        assertEquals("h1", TitleLookup.clearMatch(hallows, "The Deathly Hallows", 2010)?.id)
        assertEquals(listOf("Demon Slayer: Kimetsu no Yaiba", "Demon Slayer: Kimetsu", "Demon Slayer", "Demon"), TitleLookup.queries("Demon Slayer: Kimetsu no Yaiba"))
    }

    @Test
    fun aNumberCanBeAWordOrADigit() {
        val films = listOf(title("4", "The Fantastic 4: First Steps", "2025"), title("old", "Fantastic Four", "2015"))
        assertEquals("4", TitleLookup.clearMatch(films, "The Fantastic Four: First Steps", 2025)?.id)
        assertEquals("old", TitleLookup.clearMatch(films, "Fantastic 4", 2015)?.id)
        assertNull(TitleLookup.clearMatch(films, "The Fantastic Five: First Steps", 2025))
        assertEquals("Someone and 1 Piece", TitleLookup.withDigits("Someone and One Piece"))
        val more = listOf(title("2", "Ultimate Avengers 2: Rise of the Panther", "2006"), title("1", "Ultimate Avengers: The Movie", "2006"))
        assertEquals("2", TitleLookup.clearMatch(more, "Ultimate Avengers II", 2006)?.id)
        assertEquals("a", TitleLookup.clearMatch(listOf(title("a", "Marvel's Avengers Assemble", "2013")), "Avengers Assemble", 2013, series = true)?.id)
    }
}
