package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watched.watchedItemKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SagaSpecialsTest {
    private fun special(episode: Int, title: String, released: String?) = MetaVideo(id = "s$episode", title = title, released = released, season = 0, episode = episode)

    private val specials = listOf(
        special(1, "Promo", "2015-12-01"),
        special(3, "God's Blessing on this Wonderful Choker!", "2016-06-24"),
        special(4, "God's Blessing on This Wonderful Work of Art!", "2017-07-24"),
    )
    private val show = parseSagaStop("KonoSuba: God's Blessing on This Wonderful World! (2016) show")

    @Test
    fun anOvaIsFoundAmongTheSpecials() {
        fun found(line: String) = specialFor(parseSagaStop(line), specials)?.episode
        // Gemini had the year wrong.
        assertEquals(3, found("God's Blessing on This Wonderful Choker! (2017)"))
        assertEquals(3, found("KonoSuba: God's Blessing on This Wonderful Choker! (2016)"))
        assertEquals(4, found("Gods Blessing on This Wonderful Work of the Art (2017)"))
        // As it is really listed, and as Gemini wrote it.
        val listed = specials.dropLast(1) + special(4, "God's Blessing on These Works of Art!", "2017-07-24")
        assertEquals(4, specialFor(parseSagaStop("God's Blessing on This Wonderful Works of Art! (2017)"), listed)?.episode)
        assertNull(found("God's Blessing on These Wonderful Miners! (2016)"))
        assertNull(found("God's Blessing on This Wonderful Choker! (2024)"))
        assertNull(specialFor(show, emptyList()))
        // What it plays on is the name of the show, so only the rest tells it apart.
        val works = specials.dropLast(1) + special(4, "God's Blessing on These Wonderful Works of Art!", "2017-07-24")
        assertEquals(4, specialFor(parseSagaStop("God's Blessing on This Wonderful Work of Art! (2017)"), works, show)?.episode)
        assertNull(specialFor(parseSagaStop("God's Blessing on These Wonderful Miners! (2016)"), works, show))
    }

    /** As the user's add-on lists KonoSuba. */
    private val listed = listOf(
        special(1, "Red Stream Explosion", "2016-06-24").copy(runtime = 24),
        special(2, "Watch Out for Impostors!", "2017-07-24").copy(runtime = 26),
        special(3, "Movie: Legend of Crimson", "2019-08-30").copy(runtime = 90),
        special(4, "Red Stream Explosion!", "2025-03-14").copy(runtime = 25),
        special(5, "Watch Out for Impostors!", "2025-04-25").copy(runtime = 27),
        special(6, "Series Recap", "2024-01-01").copy(runtime = 24),
        special(7, "Clip", "2023-01-01").copy(runtime = 3),
    )

    @Test
    fun anOvaUnderAnotherNameIsFoundByItsYear() {
        val choker = parseSagaStop("God's Blessing on This Wonderful Choker! (2016)")
        val art = parseSagaStop("God's Blessing on This Wonderful Work of Art! (2017)")
        val film = parseSagaStop("KonoSuba: God's Blessing on This Wonderful World! - Legend of Crimson (2019)")
        val line = listOf(show, choker, art, film)
        assertEquals(mapOf(choker.titleKey to 1, art.titleKey to 2), specialsByYear(listOf(choker, art), listed, show, line).mapValues { it.value.episode })
        fun none(vararg lost: String) = lost.map(::parseSagaStop).let { assertTrue(specialsByYear(it, listed, show, line + it).isEmpty()) }
        // Two of a year on either side, the film's own year, and a name that has nothing of the show.
        none("God's Blessing on This Wonderful Miners! (2016)", "God's Blessing on This Wonderful Choker! (2016)")
        none("God's Blessing on This Wonderful Bonus! (2025)")
        none("God's Blessing on This Wonderful Bonus! (2019)")
        // The listed name is that of a newer OVA, so the real one can be any.
        assertEquals(2, specialsByYear(listOf(parseSagaStop("Something Else (2017)")), listed, show, line - art).values.single().episode)
        assertTrue(specialsByYear(listOf(parseSagaStop("Something Else (2017)")), listed.filter { it.releaseYear != 2025 }, show, line - art).isEmpty())
        // One of the same name from years later doesn't take it.
        val relief = parseSagaStop("God's Blessing on This Wonderful Relief! (2017)")
        assertEquals(2, specialsByYear(listOf(relief), listed, show, line - art + relief + parseSagaStop("Watch Out for Impostors! (2025)"))[relief.titleKey]?.episode)
        // It is on the line under both names, so it is the same.
        assertEquals(2, specialsByYear(listOf(relief), listed, show, line - art + relief + parseSagaStop("Watch Out for Impostors! (2017)"))[relief.titleKey]?.episode)
    }

    @Test
    fun ovasOfTheSameNameAreToldApartByTheirYear() {
        fun found(line: String) = specialFor(parseSagaStop(line), listed, show)?.episode
        assertEquals(listOf(1, 4, 2, 5), listOf("Red Stream Explosion (2016)", "Red Stream Explosion! (2025)", "Watch Out for Impostors! (2017)", "Watch Out for Impostors! (2025)").map(::found))
        // What was mixed up before is looked up again.
        val stop = parseSagaStop("Red Stream Explosion! (2025)")
        fun answer(special: MetaVideo) = SagaAnswer(SagaTitle("tt1", "series", show.name).withSpecial(special, stop.name))
        assertTrue(answer(listed[0]).isOtherSpecial(stop.titleKey))
        assertTrue(!answer(listed[3]).isOtherSpecial(stop.titleKey))
        assertTrue(!SagaAnswer(SagaTitle("tt1", "series", show.name, year = "2016-2024")).isOtherSpecial(stop.titleKey))
    }

    @Test
    fun ovasOfTheSameNameSayWhatTheyComeAfter() {
        val line = listOf("KonoSuba (2016) show S1", "Red Stream (2016)", "KonoSuba (2016) show S2", "Impostors (2017)", "Crimson (2019)", "Megumin (2023) show", "KonoSuba (2016) show S3", "Impostors! (2025)").map(::parseSagaStop)
        fun after(at: Int) = comesAfter(line[at], line)?.line
        assertEquals("KonoSuba (2016) show S2", after(3))
        // Their names are their own, also that of the newest.
        assertEquals(listOf(null, null, null, null), listOf(0, 1, 4, 7).map(::after))
        assertNull(comesAfter(parseSagaStop("Impostors (2017)"), listOf("Impostors (2017)", "Impostors! (2025)").map(::parseSagaStop)))
    }

    @Test
    fun geminiIsToldAboutTheMainShowButNotItsFilms() {
        assertEquals("KonoSuba", mainNameOf("KonoSuba: An Explosion on This Wonderful World!"))
        assertNull(mainNameOf("KonoSuba"))
        val told = toldSpecials(listOf(show to listed), "2026-12-28")
        assertTrue(told.none { "Crimson" in it })
        assertEquals(listOf("Red Stream Explosion (2016), 24 minutes", "Watch Out for Impostors! (2017), 26 minutes"), told.filter { "wrong name" in it }.map { it.substringBefore(", wrong name") })
        assertTrue("write the real title" in sagaPrompt("KonoSuba", "", "2026-12-28", told))
    }

    @Test
    fun ovasTheAnswerLeftOutAreAdded() {
        val (one, two, three) = (1..3).map { "${show.line} S$it" }
        val choker = "God's Blessing on This Wonderful Choker! (2016)"
        val art = "God's Blessing on This Wonderful Work of Art! (2017)"
        val film = "KonoSuba: God's Blessing on This Wonderful World! - Legend of Crimson (2019)"
        fun episode(season: Int, day: String) = MetaVideo(id = "$season", title = "", released = day, season = season, episode = 1)
        val videos = listed + episode(1, "2016-01-14") + episode(2, "2017-01-12") + episode(3, "2024-04-10")
        fun added(vararg lines: String) = MySaga(id = "a", name = "KonoSuba", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("", lines.toList())))))
            .withOvasOf(show, videos, "2026-12-28").orders.single().parts.single().stops
        val new = listOf("Red Stream Explosion! (2025)", "Watch Out for Impostors! (2025)")
        assertEquals(listOf(one, choker, two, art, film, three) + new, added(one, choker, two, art, film, three))
        // Nothing is behind a season that came later.
        assertEquals(listOf(one, "Red Stream Explosion (2016)", two, art, film, three) + new, added(one, two, art, film, three))
        assertEquals(listOf(film), added(film).take(1))

        // Gemini was told the names of the two from 2025, so one title of that year doesn't stand for them.
        val told = ToldEpisodes(toldSpecials(listOf(show to listed), "2026-12-28"), shows = listOf(show to videos))
        fun completed(vararg lines: String) = MySaga(id = "a", name = "KonoSuba", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("", lines.toList())))))
            .withToldOvas(told, "2026-12-28").also { assertTrue(it.removed.isEmpty()) }.orders.single().parts.single().stops
        val all = listOf(one, choker, two, art, film, three) + new
        assertEquals(all, completed(one, choker, two, art, film, three))
        assertEquals(all, completed(one, choker, two, art, film, three, "KonoSuba 3: Bonus Stage (2025)"))
        assertEquals(all, completed(one, choker, two, art, film, three, new[0]))
        assertEquals(all, completed(*all.toTypedArray()))
        // Both are there, and the film that is nothing but the two.
        assertEquals(all, completed(*all.toTypedArray(), "Konosuba: God's Blessing on This Wonderful World! 3: Bonus Stage (2025)"))
        // With a single OVA of that year it could be anything.
        assertTrue("KonoSuba: Bonus (2017)" in completed(*all.toTypedArray(), "KonoSuba: Bonus (2017)"))
        // One film of that year may be a film.
        assertTrue("Another Film (2025)" in completed(one, three, "Another Film (2025)"))
        assertEquals(listOf("Something Else (2016) show"), completed("Something Else (2016) show"))
    }

    /** What the user got on 2026-12-29: the arc of season 2 as a film behind season 2. */
    @Test
    fun aFilmOfASeasonsFirstEpisodesIsLeftOut() {
        val clover = parseSagaStop("Black Clover (2017) show")
        val arc = "Black Clover: Spade Kingdom Raid Arc (2026)"
        val film = "Black Clover: Sword of the Wizard King (2023)"
        val videos = listOf(1 to "2017-10-03", 2 to "2026-10-03").map { (season, day) -> MetaVideo(id = "$season", title = "", released = day, season = season, episode = 1) }
        fun left(vararg lines: String) = MySaga(id = "a", name = "Black Clover", orders = listOf("Release order", "Story order").map { WrittenOrder(it, listOf(WrittenPart("", lines.toList()))) })
            .withoutDoubles(clover, videos).also { assertTrue(it.removed.isEmpty()) }.orders.map { it.parts.single().stops }.distinct().single()
        assertEquals(listOf("${clover.line} S1", film, "${clover.line} S2"), left("${clover.line} S1", film, "${clover.line} S2", arc))
        assertEquals(listOf(clover.line, film), left(clover.line, film, arc))
        // Without that season, from another year or of something else it is a film of its own.
        for (lines in listOf(listOf("${clover.line} S1", arc), listOf(clover.line, "Black Clover: Another Arc (2025)"), listOf(clover.line, "Chainsaw Man - The Movie: Reze Arc (2026)"))) {
            assertEquals(lines, left(*lines.toTypedArray()))
        }
    }

    /** What Gemini answered to "konosuba" without having been told anything. */
    @Test
    fun seasonsWrittenAsShowsArePutRight() {
        val name = "KonoSuba: God's Blessing on This Wonderful World!"
        val spinOff = "KonoSuba: An Explosion on This Wonderful World! (2023) show"
        val choker = "God's Blessing on This Wonderful Choker! (2016)"
        val art = "God's Blessing on These Wonderful Works of Art! (2017)"
        val film = "$name - Legend of Crimson (2019)"
        fun order(title: String, vararg parts: List<String>) = WrittenOrder(title, parts.map { WrittenPart("Part", it) })
        val answer = MySaga(
            id = "a", name = "KonoSuba",
            orders = listOf(
                order("Release order", listOf("$name (2016) show", choker, "$name (2017) show", art), listOf(film, spinOff, "$name 3 (2024) show")),
                order("Story order", listOf(spinOff, "$name (2016) show", choker), listOf("$name (2017) show", art, film, "$name 3 (2024) show")),
            ),
        ).tidied()
        fun episode(season: Int, day: String) = MetaVideo(id = "$season", title = "", released = day, season = season, episode = 1)
        val videos = listOf(
            special(3, "God's Blessings On This Wonderful Choker!", "2016-06-24").copy(runtime = 25),
            special(4, "God's Blessings on These Wonderful Works of Art!", "2017-07-24").copy(runtime = 30),
            special(5, "Movie: Legend of Crimson", "2019-08-30").copy(runtime = 90),
            special(6, "Red Stream Explosion!", "2025-04-25").copy(runtime = 25),
            special(7, "Watch Out for Impostors!", "2025-04-25").copy(runtime = 27),
            episode(1, "2016-01-14"), episode(2, "2017-01-12"), episode(3, "2024-04-10"),
        )
        val listedAs = SagaStop(listOf("KonoSuba \u2013 God\u2019s blessing on this wonderful world!!"), 2016, isShow = true)
        val (one, two, three) = (1..3).map { "$name (2016) show S$it" }
        val new = listOf("Red Stream Explosion! (2025)", "Watch Out for Impostors! (2025)")
        val right = answer.withToldOvas(ToldEpisodes(shows = listOf(listedAs to videos)), "2026-12-28")
        assertEquals(
            listOf(
                listOf(listOf(one, choker, two, art), listOf(film, spinOff, three) + new),
                listOf(listOf(spinOff, one, choker), listOf(two, art, film, three) + new),
            ),
            right.orders.map { its -> its.parts.map { it.stops } },
        )
        assertEquals(right, right.withSeasonsOf(listedAs, videos))
        // A remake isn't a season of the old show.
        val remake = MySaga(id = "a", name = "Kenshin", orders = listOf(order("Release order", listOf("Kenshin (1996) show", "Kenshin (2023) show"))))
        assertEquals(remake, remake.withSeasonsOf(parseSagaStop("Kenshin (1996) show"), listOf(episode(1, "1996-01-10"), episode(2, "1997-01-01"))))
    }

    @Test
    fun anOvaGoesBehindEverythingOlderInTheReleaseOrder() {
        val lines = listOf("KonoSuba (2016) show", "Crimson (2019)", "Megumin (2023) show")
        val saga = MySaga(id = "a", name = "KonoSuba", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("", lines))), WrittenOrder("Story order", listOf(WrittenPart("", lines.reversed())))))
        val ova = special(6, "Red Stream Explosion!", "2025-04-25").copy(runtime = 25)
        val added = saga.withOvasOf(parseSagaStop(lines[0]), listOf(ova, MetaVideo(id = "1", title = "", released = "2016-01-14", season = 1, episode = 1)), "2026-12-28")
        assertEquals(listOf(lines + "Red Stream Explosion! (2025)", lines.reversed() + "Red Stream Explosion! (2025)"), added.orders.map { it.parts.single().stops })
    }

    @Test
    fun anOvaOfTheReleaseOrderIsInTheStoryOrderToo() {
        fun episode(season: Int, number: Int, day: String) = MetaVideo(id = "$season:$number", title = "", released = day, season = season, episode = number)
        val hero = parseSagaStop("Hero School (2016) show")
        val videos = listOf(episode(1, 1, "2016-04-03"), episode(1, 2, "2016-04-10"), episode(2, 1, "2021-03-27"), episode(3, 1, "2025-10-04"),
            special(1, "Hero School: Baseball Night", "2022-06-16").copy(runtime = 23), special(2, "Hero School: More", "2026-05-02").copy(runtime = 24))
        val release = listOf("Hero School (2016) show", "Hero School: Baseball Night (2022)", "Hero School: More (2026)")
        val story = listOf("Hero School (2016) show E1-2", "First Film (2018)", "Hero School (2016) show E3", "Second Film (2021)", "Hero School (2016) show E4+", "Vigilantes (2025) show")
        val saga = MySaga(id = "a", name = "Hero School", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("", release))), WrittenOrder("Story order", listOf(WrittenPart("", story)))))
        val done = saga.withOvasOf(hero, videos, "2026-12-29").orders.map { it.parts.single().stops }
        assertEquals(release, done[0])
        assertEquals(story.take(4) + release[1] + story[4] + release[2] + story[5], done[1])
    }

    @Test
    fun aShortNameFindsEveryShowOfIt() {
        fun show(id: String, name: String, type: String = "series") = MetaPreview(id = id, type = type, name = name)
        val spinOff = show("tt2", "KonoSuba: An Explosion on This Wonderful World!")
        val main = show("tt1", "KonoSuba \u2013 God\u2019s blessing on this wonderful world!!")
        val found = listOf(show("tt3", "Something KonoSuba"), main, spinOff, show("kitsu:1", "KonoSuba 2"), show("tt4", "KonoSuba: Crimson", "movie"))
        assertEquals(listOf("tt2", "tt1"), showsOf("konosuba", spinOff, found).map { it.id })
        assertEquals(listOf("kitsu:1"), showsOf("konosuba", null, listOf(show("kitsu:1", "KonoSuba 2"))).map { it.id })
    }

    @Test
    fun geminiIsToldTheFilmsAndSpinOffsASearchFinds() {
        fun title(name: String, year: String?, type: String) = MetaPreview(id = name, type = type, name = name, releaseInfo = year)
        val told = toldTitles(
            "konosuba",
            listOf(
                title("KonoSuba: An Explosion on This Wonderful World!", "2023", "series"),
                title("KONOSUBA \u2013 Legend of Crimson", "2019", "movie"),
                title("KonoSuba", "2016-2024", "series"),
                title("Konosuba", "2016-2024", "series"),
                title("Without a year: KonoSuba", "2020", "movie"),
                title("KonoSuba Extra", null, "movie"),
            ),
        )
        assertEquals(listOf("KonoSuba (2016) show", "KONOSUBA \u2013 Legend of Crimson (2019)", "KonoSuba: An Explosion on This Wonderful World! (2023) show"), told)
        assertTrue("- ${told[1]}\n" in sagaPrompt("konosuba", "", "2026-12-28", titles = told))
        assertTrue("A search in" !in sagaPrompt("konosuba", "", "2026-12-28"))
    }

    @Test
    fun aSpecialIsWatchedByItself() {
        val stop = specials[1].asStop(show)
        assertEquals("God's Blessing on this Wonderful Choker! (2016)", stop.line)
        assertEquals("${show.name}: OVA 2", special(5, "OVA 2", null).asStop(show).name)
        val title = SagaTitle("tt1", "series", show.name).withSpecial(specials[1], stop.name)
        assertEquals("tt1#special3", title.ref)
        fun state(watched: Set<String>, thisYear: Int = 2026) =
            SagaKnowledge(mapOf(stop.titleKey to SagaAnswer(title)), emptyMap(), emptyList(), watched, emptySet(), thisYear).status(stop).state
        assertEquals(StopState.Ahead, state(emptySet()))
        assertEquals(StopState.Done, state(watchedItemKeys("series", "tt1", 0, 3)))
        // The show or another episode being watched says nothing about it.
        assertEquals(StopState.Ahead, state(watchedItemKeys("series", "tt1") + watchedItemKeys("series", "tt1", 1, 3)))
        assertEquals(StopState.NotOut, state(emptySet(), thisYear = 2015))
    }

    @Test
    fun aSpecialGoesBehindTheSeasonItWasAddedFrom() {
        val one = "KonoSuba (2016) show S1"
        val two = "KonoSuba (2016) show S2"
        val ova = parseSagaStop("Choker (2016)")
        val saga = MySaga(id = "a", name = "KonoSuba", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("", listOf(one)), WrittenPart("", listOf(two)))), WrittenOrder("Films", listOf(WrittenPart("", listOf("Film (2019)"))))))
        val added = saga.plusBehind(parseSagaStop(one), ova)
        assertEquals(listOf(listOf(one, "Choker (2016)"), listOf(two)), added.orders[0].parts.map { it.stops })
        assertEquals(listOf(listOf("Film (2019)", "Choker (2016)")), added.orders[1].parts.map { it.stops })
        assertEquals(added, added.plusBehind(parseSagaStop(two), ova))
    }

    @Test
    fun thePlaylistTellsASpecialFromItsShow() {
        val order = sagaOrder("Release", "# All\nKonoSuba (2016) show S1\nChoker (2016)\nKonoSuba (2016) show S2")
        fun ref(stop: SagaStop) = if (stop.isShow) "tt1" else specialRef("tt1", 3)
        fun follow(playing: SagaPlaying) = order.placeOf(playing, ::ref)?.let { order.after(playing, it) }?.map { it.line }
        assertEquals(listOf("Choker (2016)", "KonoSuba (2016) show S2"), follow(SagaPlaying("tt1", "KonoSuba", true, 1, 10, nextSeason = 2)))
        assertEquals(listOf("KonoSuba (2016) show S2"), follow(SagaPlaying(specialRef("tt1", 3), "Choker", false)))
        assertNull(follow(SagaPlaying(specialRef("tt1", 1), "Promo", false)))
    }

    @Test
    fun geminiIsAskedForRealOvas() {
        assertTrue("season 0" in sagaPrompt("KonoSuba", "", "2026-12-27"))
        assertTrue("app lists" !in sagaPrompt("KonoSuba", "", "2026-12-27"))
        val listed = specials + special(5, "OVA 2", "2025-03-14").copy(runtime = 24) + special(6, "Later", "2027-01-01") + special(7, "", "2016-01-01")
        val told = toldSpecials(listOf(show to listed), "2026-12-27")
        assertEquals(
            listOf("${show.name}: Promo (2015)", "God's Blessing on this Wonderful Choker! (2016)", "God's Blessing on This Wonderful Work of Art! (2017)", "${show.name}: OVA 2 (2025), 24 minutes"),
            told,
        )
        assertTrue("- ${told[1]}\n" in sagaPrompt("KonoSuba", "", "2026-12-27", told))
        // The year of the show isn't that of the special.
        assertEquals(listOf("Red Stream Explosion! (year not known)"), toldSpecials(listOf(show to listOf(special(8, "Red Stream Explosion!", null))), "2026-12-27"))
        fun episode(season: Int, number: Int, day: String?) = MetaVideo(id = "$season:$number", title = "", released = day, season = season, episode = number)
        val seasons = toldSeasons(show, specials + episode(3, 1, "2024-04-10T00:00:00Z") + episode(3, 2, "2024-04-17") + episode(1, 1, "2016-01-14") + episode(4, 1, null))
        assertEquals(listOf("${show.line} S1: 2016-01-14", "${show.line} S3: 2024-04-10"), seasons)
        assertTrue("- ${seasons.last()}\n" in sagaPrompt("KonoSuba", "", "2026-12-27", told, seasons))
        // What was told is found again.
        assertEquals(listOf(1, 3, 4, 5), told.map { specialFor(parseSagaStop(it.substringBefore(", 24")), listed, show)?.episode })
    }

    @Test
    fun aFilledInFilmKeepsTheReleaseOrder() {
        fun saga(name: String, vararg lines: String) = MySaga(id = "a", name = "KonoSuba", orders = listOf(WrittenOrder(name, listOf(WrittenPart("", lines.toList())))))
        val two = "KonoSuba (2016) show S2"
        val fresh = arrayOf(two, "Legend of Crimson (2019)", "Works of Art (2017)")
        fun filled(name: String) = saga(name, two, "Legend of Crimson (2019)").updatedWith(saga(name, *fresh)).orders.single().parts.single().stops
        assertEquals(listOf(two, "Works of Art (2017)", "Legend of Crimson (2019)"), filled("Release order"))
        assertEquals(fresh.toList(), filled("Story order"))
    }
}
