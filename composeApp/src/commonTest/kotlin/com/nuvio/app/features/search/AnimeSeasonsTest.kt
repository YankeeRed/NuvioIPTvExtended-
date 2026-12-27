package com.nuvio.app.features.search

import com.nuvio.app.features.curio.engine.CurioAnimeIds
import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals

class AnimeSeasonsTest {
    private fun titles(vararg names: String) =
        names.mapIndexed { index, name -> MetaPreview(id = "mal:${index + 1}", type = "series", name = name) }

    private fun List<AnimeShow>.names() = map { show -> show.seasons.map { it.item.name } }

    @Test
    fun seasonsAreCombinedByName() {
        val shows = AnimeSeasons.group(
            titles("100 Girlfriends 3rd Season", "Other", "100 Girlfriends", "100 Girlfriends Season 2 Part 2", "100 Girlfriends Season 2"),
        )
        assertEquals(
            listOf(
                listOf("100 Girlfriends", "100 Girlfriends Season 2", "100 Girlfriends Season 2 Part 2", "100 Girlfriends 3rd Season"),
                listOf("Other"),
            ),
            shows.names(),
        )
        assertEquals(listOf(null, 2, 2, 3), shows.first().seasons.map { it.season })
    }

    @Test
    fun aNumberInATitleIsOnlyASeasonNextToItsShow() {
        assertEquals(
            listOf(listOf("Kaiju No. 8", "Kaiju No. 8 Season 2"), listOf("Mob Psycho 100", "Mob Psycho 100 II"), listOf("KonoSuba", "KonoSuba 2")),
            AnimeSeasons.group(titles("Kaiju No. 8", "Kaiju No. 8 Season 2", "Mob Psycho 100 II", "Mob Psycho 100", "KonoSuba 2", "KonoSuba")).names(),
        )
    }

    @Test
    fun theListDecidesWhenItKnowsATitle() {
        val items = titles("Fruits Basket", "Fruits Basket", "Slayer: Village Arc", "Slayer", "Slayer OVA", "Fruits Basket 2nd Season")
        val known = mapOf(
            "mal:1" to AnimeListEntry("tmdb:1", 1),
            "mal:2" to AnimeListEntry("tmdb:2", 1),
            "mal:3" to AnimeListEntry("tmdb:3", 4),
            "mal:4" to AnimeListEntry("tmdb:3", 1),
            "mal:5" to AnimeListEntry("tmdb:3", 0),
        )
        val shows = AnimeSeasons.group(items, known)
        assertEquals(
            listOf(listOf("Fruits Basket"), listOf("Fruits Basket", "Fruits Basket 2nd Season"), listOf("Slayer", "Slayer: Village Arc", "Slayer OVA")),
            shows.names(),
        )
        assertEquals(listOf("mal:2", "mal:6"), shows[1].seasons.map { it.item.id })
    }

    @Test
    fun otherTitlesStayAsTheyAre() {
        val items = listOf(
            MetaPreview(id = "tt1", type = "series", name = "Show"),
            MetaPreview(id = "tt2", type = "series", name = "Show Season 2"),
            MetaPreview(id = "kitsu:1", type = "movie", name = "Film"),
            MetaPreview(id = "kitsu:2", type = "movie", name = "Film Part 2"),
        )
        assertEquals(items, AnimeSeasons.group(items).map { it.first })
    }

    @Test
    fun theAnimeListKeepsTheSeasonForEverySite() {
        val rows = CurioAnimeIds.parse(
            """[{"kitsu_id":48348,"mal_id":57616,"anilist_id":170000,"imdb_id":["tt28919914"],"themoviedb_id":{"tv":223564},"season":{"tvdb":2,"tmdb":1}},
                {"mal_id":5}]""",
        )
        assertEquals(setOf("48348", "mal:57616", "anilist:170000"), rows.keys)
        val kept = CurioAnimeIds.decode(CurioAnimeIds.encode(rows))
        assertEquals(listOf(223564, 223564, 223564), kept.values.map { it.tmdbTv })
        assertEquals(setOf<Int?>(2), kept.values.map { it.season }.toSet())
        assertEquals("tt28919914", kept["48348"]?.imdb)
    }
}
