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
    fun smallExtrasComeLast() {
        val names = listOf("Kenshin Recap", "Samurai X: Reflection", "Samurai X DVD-BOX Special Ending", "Kenshin: New Kyoto Arc", "Kenshin")
        val items = titles(*names.toTypedArray())
        val known = items.associate { it.id to AnimeListEntry("tmdb:1", if (it.name == "Kenshin") 1 else 0) }
        assertEquals(listOf(listOf(4, 1, 3, 0, 2).map(names::get)), AnimeSeasons.group(items, known).names())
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

    @Test
    fun newSeasonsAndExtrasFindTheirShow() {
        fun entry(mal: Int, slug: String, type: String, rest: String = "") = """{"mal_id":$mal,"anime-planet_id":"$slug","type":"$type"$rest}"""
        val rows = CurioAnimeIds.parse(
            listOf(
                entry(45, "rurouni-kenshin", "TV", ""","tvdb_id":70863,"themoviedb_id":{"tv":28136}"""),
                entry(50613, "rurouni-kenshin-2023", "TV", ""","tvdb_id":413578,"themoviedb_id":{"tv":210879},"season":{"tvdb":1}"""),
                entry(57554, "rurouni-kenshin-kyoto-disturbance", "TV", ""","tvdb_id":413578,"themoviedb_id":{"tv":210879},"season":{"tvdb":2}"""),
                entry(61292, "rurouni-kenshin-season-3", "TV"),
                entry(11441, "rurouni-kenshin-new-kyoto-arc", "OVA", ""","tvdb_id":70863,"themoviedb_id":{"movie":[145675]},"season":{"tvdb":0}"""),
                entry(10334, "rurouni-kenshin-recap", "SPECIAL"),
                entry(1, "rurouni-kenshin-other-story", "OVA"),
                entry(2, "rurouni-kenshin-stage-play", "MOVIE"),
            ).joinToString(",", "[", "]"),
        )
        fun linkOf(mal: Int) = rows["mal:$mal"]?.let { it.show to it.season }
        assertEquals(210879 to 3, linkOf(61292))
        assertEquals(28136 to 0, linkOf(11441))
        assertEquals(28136 to 0, linkOf(10334))
        assertEquals(210879 to 2, linkOf(57554))
        assertEquals(null, linkOf(1))
        assertEquals(null, linkOf(2))
        // Curio only gets ids that are the title's own.
        assertEquals(null, rows["mal:11441"]?.tmdbTv)
    }

    @Test
    fun aYearIsAddedOnce() {
        assertEquals("Rurouni Kenshin (1996)", nameWithYear("Rurouni Kenshin", "1996"))
        assertEquals("Rurouni Kenshin (2023)", nameWithYear("Rurouni Kenshin (2023)", "2023"))
        assertEquals("Rurouni Kenshin", nameWithYear("Rurouni Kenshin", null))
    }
}
