package com.nuvio.app.features.home.sagas

import com.nuvio.app.core.sync.AppVisibility
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import com.nuvio.app.features.addons.RawHttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class MySagasTest {
    @Test
    fun theLogShowsBothSidesWithoutTheKey() {
        val saga = MySaga(id = "a", name = "Test", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("P", listOf("Show (2016) show S1", "Lost (2017)"))))))
        val show = saga.stops.first()
        val entry = SagaLogEntry(1, 0, "Test", "the question", listOf(SagaLogTry("flash", 4, "403 Consumer AIzaKey is suspended"), SagaLogTry("lite", 9, "the answer")), saga)
        val tidy = with(SagaLog) { entry.tidied("AIzaKey") }
        val text = tidy.asText("today", mapOf(show.titleKey to SagaAnswer(SagaTitle("tt1", "series", "The Show", year = "2016"))))
        assertTrue("AIzaKey" !in text)
        listOf("the question", "403 Consumer [key] is suspended", "the answer", "- Show (2016) show S1", "-> The Show (2016), series tt1", "- Lost (2017) -> not looked up")
            .forEach { assertTrue(it in text, it) }
        assertTrue("Result: Limit: 429" in entry.copy(saga = null, problem = "Limit: 429").asText("today", emptyMap()))
    }

    private fun saga(vararg orders: Pair<String, List<List<String>>>) =
        MySaga(id = "a", name = "Test", orders = orders.map { (name, parts) -> WrittenOrder(name, parts.map { WrittenPart("P", it) }) })

    private fun MySaga.lines(order: Int = 0) = orders[order].parts.map { it.stops }

    private fun sse(vararg texts: String, thought: Boolean = false) = texts.joinToString("\r\n\r\n") {
        """data: {"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(it)}${if (thought) ",\"thought\":true" else ""}}]}}]}"""
    }

    @Test
    fun stopsAreWrittenTheWayTheyAreRead() {
        SagaCatalog.all.flatMap { it.orders }.flatMap { it.stops }.forEach { assertEquals(it, parseSagaStop(it.line)) }
    }

    @Test
    fun readsAStreamedAnswer() {
        val body = sse("I think…", thought = true) + "\n\n" + sse(
            """{"name":"Dune","short":"DUNE","orders":[{"name":"Release order","parts":[{"name":"Arra""",
            """kis","stops":["Dune / Dune: Part One (2021)","nonsense","Dune: Part Two (2024)","Dune: Part Two (2024)"]}]},""",
            """{"name":"Story order","parts":[{"name":"All","stops":["Dune / Dune: Part One (2021)","Dune: Part Two (2024)"]}]}]}""",
        )
        val saga = SagaAi.readAnswer(body)
        assertEquals("Dune", saga.name)
        // The story order is the same, so there is only one.
        assertEquals(listOf(listOf("Dune / Dune: Part One (2021)", "Dune: Part Two (2024)")), saga.lines())
        assertEquals(1, saga.orders.size)
        assertEquals("Arrakis", saga.orders.first().parts.first().name)
    }

    @Test
    fun saysWhatWentWrong() {
        fun problem(body: String) = assertFailsWith<SagaAiException> { SagaAi.readAnswer(body) }.problem
        assertEquals(SagaAiProblem.NoSuchSaga, problem(sse("""{"name":"","short":"","orders":[]}""")))
        assertEquals(SagaAiProblem.Answer, problem(sse("Sorry")))
        assertEquals(SagaAiProblem.Answer, problem(""))
        fun of(status: Int, body: String = "") = SagaAi.problemOf(RawHttpResponse(status, "", "", body, emptyMap()))
        assertEquals(SagaAiProblem.Key, of(400, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(SagaAiProblem.Limit, of(429))
        assertEquals(SagaAiProblem.Busy, of(503))
    }

    @Test
    fun saysWhatGoogleSaid() {
        fun of(body: String) = SagaAi.detailOf(RawHttpResponse(503, "", "", body, emptyMap()))
        assertEquals("503 Overloaded", of("""{"error":{"message":"Overloaded"}}"""))
        assertEquals("503 Overloaded", of("""[{"error":{"message":"Overloaded"}}]"""))
        assertEquals("503", of("<html>"))
    }

    @Test
    fun aCopiedKeyLosesWhatDoesNotBelong() {
        assertEquals("AIza-b_c.1", SagaAi.cleanKey("\u200bAIza-b\n_c.1\u00a0 "))
    }

    @Test
    fun findsTheNewestModel() {
        fun model(name: String) = """{"name":"models/$name","supportedGenerationMethods":["generateContent"]}"""
        val body = """{"models":[${listOf("gemini-9.5-flash", "gemini-8-flash", "gemini-9.9-flash-image", "gemini-9.9-pro").joinToString(",", transform = ::model)}]}"""
        assertEquals("gemini-9.5-flash", SagaAi.flashModelOf(body))
        assertNull(SagaAi.flashModelOf("no"))
    }

    @Test
    fun movesWithinAndBetweenParts() {
        val start = saga("Release order" to listOf(listOf("A (2001)", "B (2002)"), listOf("C (2003)")))
        assertEquals(listOf(listOf("B (2002)", "A (2001)"), listOf("C (2003)")), start.moved(0, 0, 0, 1).lines())
        assertEquals(listOf(listOf("A (2001)"), listOf("B (2002)", "C (2003)")), start.moved(0, 0, 1, 1).lines())
        assertEquals(listOf(listOf("A (2001)", "B (2002)", "C (2003)"), emptyList()), start.moved(0, 1, 0, -1).lines())
        assertEquals(start, start.moved(0, 0, 0, -1))
        assertEquals(start, start.moved(0, 1, 0, 1))
    }

    @Test
    fun updatesKeepWhatWasChangedByHand() {
        val mine = saga(
            "Release order" to listOf(listOf("A (2001)", "B (2002)", "C (2003)")),
            "Story order" to listOf(listOf("C (2003)", "A (2001)", "B (2002)")),
        ).without(listOf(parseSagaStop("B (2002)")))
        val fresh = saga(
            "Release order" to listOf(listOf("A (2001)", "B (2002)", "C (2004)", "D (2005)")),
            "Story order" to listOf(listOf("D (2005)", "A (2001)", "B (2002)", "C (2004)")),
        )
        val updated = mine.updatedWith(fresh)
        assertEquals(listOf("A (2001)", "C (2003)", "D (2005)"), updated.lines(0).flatten())
        assertEquals(listOf("D (2005)", "C (2003)", "A (2001)"), updated.lines(1).flatten())
    }

    @Test
    fun buildsByHand() {
        assertNull(MySaga(id = "a", name = "Mine").toSaga())
        val mine = MySaga(id = "a", name = "Universal Century").plus(parseSagaStop("A (2001)")).plus(parseSagaStop("B (2002) show")).plus(parseSagaStop("A (2001)"))
        val saga = mine.toSaga()!!
        assertEquals("UC", saga.short)
        assertEquals(listOf("A", "B"), saga.orders.single().stops.map { it.name })
        assertEquals("Universal Century", saga.orders.single().parts.single().name)
        assertEquals("MON", shortName("Monogatari"))
    }

    @Test
    fun askingSendsOnlyWhatWasTyped() {
        val prompt = sagaPrompt(" Gundam ", "no OVAs", "2026-12-27")
        assertTrue("Franchise: Gundam\n" in prompt && "no OVAs" in prompt && "2026-12-27" in prompt)
        assertTrue("wishes" !in sagaPrompt("Gundam", "", "2026-12-27"))
        assertTrue("that whole universe" in prompt)
    }

    @Test
    fun sagasTakenOffHomeAreLeftOutAndTheRestKeepsItsOrder() {
        val row = SagaCatalog.all.take(3).map { it to Unit }
        val ids = row.map { it.first.id }
        assertEquals(listOf(ids[0], ids[2]), shownSagas(row, setOf(ids[1], "gone")).map { it.first.id })
        assertEquals(ids, shownSagas(row, emptySet()).map { it.first.id })
        // Everything is hidden by its id, so two sagas with one id would go together.
        assertEquals(SagaCatalog.all.size, SagaCatalog.all.map { it.id }.toSet().size)
    }

    @Test
    fun aNumberAfterTheNameIsASeasonWhenTheShowIsThereToo() {
        val konosuba = saga(
            "Story order" to listOf(
                listOf("An Explosion on This Wonderful World! (2023) show"),
                listOf(
                    "KonoSuba: God's blessing on this wonderful world! (2016) show S1",
                    "KonoSuba: God's blessing on this wonderful world! (2016) show S2",
                    "KonoSuba: God's Blessing on This Wonderful World! 3 (2024) show",
                ),
            ),
        ).withSeasonsSorted()
        assertEquals("KonoSuba: God's blessing on this wonderful world! (2016) show S3", konosuba.lines(0).flatten().last())
        val overlord = saga("Release order" to listOf(listOf("Overlord (2015) show", "Overlord II (2018) show", "Overlord III (2018) show"))).withSeasonsSorted()
        assertEquals(listOf("Overlord (2015) show S1", "Overlord (2015) show S2", "Overlord (2015) show S3"), overlord.lines(0).flatten())
        // Without the show itself the number is part of the name.
        val mob = saga("Release order" to listOf(listOf("Mob Psycho 100 (2016) show", "Zone 7 (2020) show")))
        assertEquals(mob, mob.withSeasonsSorted())
        assertNull(numberInName("Malcolm X 1"))
    }

    @Test
    fun aSeasonInTheNameBecomesASeasonOfItsShow() {
        val konosuba = saga(
            "Release order" to listOf(
                listOf("God's blessing on this wonderful world! (2016) show"),
                listOf(
                    "Legend of Crimson (2019)",
                    "An Explosion on This Wonderful World! (2023) show",
                    "KonoSuba: God's blessing on this wonderful world! S3 (2024) show",
                ),
            ),
        )
        val sorted = konosuba.tidied()
        assertEquals(
            listOf(
                listOf("God's blessing on this wonderful world! (2016) show S1-2"),
                listOf("Legend of Crimson (2019)", "An Explosion on This Wonderful World! (2023) show", "God's blessing on this wonderful world! (2016) show S3"),
            ),
            sorted.lines(0),
        )
        // The seasons are looked up as one show.
        assertEquals(3, sorted.stops.map { it.titleKey }.toSet().size)
        assertEquals(sorted, sorted.withSeasonsSorted())
    }

    @Test
    fun otherShowsAndWholeShowsStayAsTheyAre() {
        val mine = saga("Release order" to listOf(listOf("Naruto (2002) show", "Naruto Shippuden (2007) show S1-5", "Boruto (2017) show S1", "Room 3 (2018)")))
        assertEquals(mine, mine.withSeasonsSorted())
        assertEquals("Overlord" to 4, seasonInName("Overlord Season 4"))
        assertEquals("Overlord" to 2, seasonInName("Overlord: 2nd Season"))
        assertNull(seasonInName("Class of 09"))
        assertNull(seasonInName("Season 3"))
        // The year of a later season is replaced by the show's first.
        val dated = saga("Release order" to listOf(listOf("Overlord (2015) show S1", "A Film (2017)", "Overlord (2018) show S2-3"))).withSeasonsSorted()
        assertEquals("Overlord (2015) show S2-3", dated.lines(0).flatten().last())
    }

    @Test
    fun aQuestionCutOffBehindAnotherAppIsAskedAgain() = runTest {
        val visibility = MutableStateFlow(AppVisibility.Foreground)
        var asked = 0
        val answer = async {
            askAgainAfterLeaving(visibility) {
                asked++
                delay(10_000)
                if (asked == 1) throw SagaAiException(SagaAiProblem.Unreachable)
                "saga"
            }
        }
        delay(5_000)
        visibility.value = AppVisibility.Background
        delay(20_000)
        // Not while the app is still away.
        assertEquals(1, asked)
        visibility.value = AppVisibility.Foreground
        assertEquals("saga", answer.await())
        assertEquals(2, asked)
    }

    @Test
    fun otherProblemsAreShownRightAway() = runTest {
        var asked = 0
        val problem = assertFailsWith<SagaAiException> {
            askAgainAfterLeaving(MutableStateFlow(AppVisibility.Foreground)) { asked++; throw SagaAiException(SagaAiProblem.Unreachable) }
        }
        assertEquals(SagaAiProblem.Unreachable, problem.problem)
        assertEquals(1, asked)
    }

    @Test
    fun theSeasonsOfARemakeStayWithIt() {
        fun sorted(vararg stops: String) =
            MySaga(name = "Kenshin", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("All", stops.toList()))))).tidied().orders.single().parts.single().stops
        val right = listOf("Rurouni Kenshin (1996) show", "Rurouni Kenshin (2023) show S1", "Rurouni Kenshin (2023) show S2")
        assertEquals(right, sorted(*right.toTypedArray()))
        // Dated by its own season.
        assertEquals(right, sorted("Rurouni Kenshin (1996) show", "Rurouni Kenshin (2023) show S1", "Rurouni Kenshin (2024) show S2"))
    }

    private val clover = saga("Release order" to listOf(listOf("Black Clover (2017) show"), listOf("Sword (2023)")))

    @Test
    fun aSeriesIsSplitByEpisodes() {
        val split = clover.withEpisodes(clover.stops.first(), 1..157)
        assertEquals(listOf(listOf("Black Clover (2017) show E1-157", "Black Clover (2017) show E158+"), listOf("Sword (2023)")), split.lines())
        val again = split.withEpisodes(split.stops[1], 158..170)
        // Every episode stays somewhere.
        assertEquals(listOf("E1-157", "E158-170", "E171+").map { "Black Clover (2017) show $it" }, again.lines().first())
        assertEquals(listOf("E1-160", "E161-170", "E171+").map { "Black Clover (2017) show $it" }, again.withEpisodes(again.stops[0], 1..160).lines().first())
        assertEquals(listOf("E1-180", "E181+").map { "Black Clover (2017) show $it" }, again.withEpisodes(again.stops[0], 1..180).lines().first())
        val moved = split.withEpisodes(split.stops[0], 1..150)
        assertEquals(listOf("Black Clover (2017) show E1-150", "Black Clover (2017) show E151+"), moved.lines().first())
        assertEquals(clover.lines(), split.withEpisodes(split.stops[1], null).lines())
        // Gemini listing it as a whole again changes nothing.
        assertEquals(split.lines(), split.updatedWith(clover).lines())
        assertEquals(listOf("Black Clover (2017) show E1-9", "Black Clover (2017) show E10-20", "Black Clover (2017) show E21+"), clover.withEpisodes(clover.stops.first(), 10..20).lines().first())
        assertEquals(split.lines(), split.tidied().lines())
        assertEquals(emptyList(), split.additions(SagaNews(seasons = mapOf(clover.stops.first().titleKey to 7))))
    }

    @Test
    fun episodesTypedWrongAreRefused() {
        assertEquals(1..157, episodeRange(" 1", "157 "))
        assertEquals(158..SagaStop.LAST_EPISODE, episodeRange("158", ""))
        listOf("" to "", "0" to "5", "9" to "3", "a" to "", "1" to "b").forEach { (from, to) -> assertNull(episodeRange(from, to)) }
        assertNull(sagaStopOrNull("Show (2017) show E9-3"))
        assertEquals("Show (2017) show E5", sagaStopOrNull("Show (2017) show E5")?.line)
    }

    @Test
    fun deletedBuiltInSagasAreGoneEverywhere() {
        val left = builtInSagas(setOf("fate", "mine_1"))
        assertEquals(SagaCatalog.all.size - 1, left.size)
        assertEquals(emptyList(), sagasWith(left, emptyMap(), "x", "Fate/Zero", isShow = true, year = 2011))
        assertEquals(SagaCatalog.all, builtInSagas(emptySet()))
    }

    @Test
    fun anUnsavedSagaIsGoneOnWith() {
        val draft = SagaDraft("KonoSuba (2016)", saga("Release order" to listOf(listOf("A (2001)"))).copy(id = "mine_1"))
        assertEquals(draft.saga, draft.goesOnFor("KonoSuba (2016)"))
        assertEquals(draft.saga, draft.goesOnFor(""))
        assertNull(draft.goesOnFor("Gundam (1979)"))
        assertNull(null.goesOnFor(""))
        assertNull(SagaDraft().goesOnFor(""))
    }

    @Test
    fun aTitleUnderTwoNamesIsListedOnce() {
        val short = "An Explosion on This Wonderful World! (2023) show"
        val long = "KonoSuba: $short"
        val mine = saga("Release order" to listOf(listOf("KonoSuba (2016) show S1", "Legend of Crimson (2019)"), listOf(long, "KonoSuba (2016) show S3")))
        val once = listOf("KonoSuba (2016) show S1", "Legend of Crimson (2019)", long, "KonoSuba (2016) show S3")
        val fresh = saga("Release order" to listOf(listOf("KonoSuba (2016) show S1", "Legend of Crimson (2019)", short, "KonoSuba (2016) show S3")))
        assertEquals(once, mine.updatedWith(fresh).lines().flatten())
        assertEquals(once, saga("Release order" to listOf(once + short)).tidied().lines().flatten())
        // Names that have nothing in common, but were found to be the same; not when the year or the season differs.
        val other = saga("Release order" to listOf(listOf("Megumin (2023) show", "Bakuen (2023) show", "Bakuen (2024) show", "Bakuen (2023) show S2")))
        assertEquals(listOf("Megumin (2023) show", "Bakuen (2024) show", "Bakuen (2023) show S2"), other.withoutSameTitles { SagaTitle("tt1", "series", "Bakuen") }.lines().flatten())
        assertEquals(other.lines(), other.withoutSameTitles().lines())
    }

    @Test
    fun anOvaWrittenWithTwoYearsIsListedOnce() {
        val mine = saga("Release order" to listOf(
            listOf("KonoSuba (2016) show S1", "Choker (2016)", "Red Stream Explosion (2016)", "Impostors! (2017)"),
            listOf("KonoSuba (2016) show S3", "Red Stream Explosion! (2025)", "Impostors! (2025)"),
        ))
        fun once(year: String?) = mine.withoutSameTitles { stop ->
            if (stop.isShow) SagaTitle("tt1", "series", "KonoSuba") else SagaTitle("tt1", "series", stop.name, year = year, special = stop.name.length)
        }.lines()
        assertEquals("Impostors! (2025)", once(null).flatten().last())
        assertEquals(1, once(null).flatten().count { "Impostors" in it })
        assertEquals(1, once("2017").flatten().count { "Impostors! (2017)" in it })
        assertEquals(0, once("2017").flatten().count { "Impostors! (2025)" in it })
    }

    @Test
    fun fillingInFindsItsPlaceInAShowSplitByEpisodes() {
        val show = "KonoSuba (2016) show"
        val film = "KonoSuba: Legend of Crimson (2019)"
        val mine = saga("Story order" to listOf(listOf("Megumin (2023) show"), listOf("$show E1-10", "$show E11-20", film, "$show E21+")))
        val fresh = saga(
            "Release order" to listOf(listOf("$show S1-2", "Megumin (2023) show", "$show S3")),
            "Story order" to listOf(listOf("Megumin (2023) show"), listOf("$show S1", "Red Stream (2016)", "$show S2", "Impostors (2017)", "Movie: Legend of Crimson (2019)", "$show S3", "Red Stream! (2025)")),
        )
        val right = listOf("$show E1-10", "Red Stream (2016)", "$show E11-20", "Impostors (2017)", film, "$show E21+", "Red Stream! (2025)")
        assertEquals(listOf(listOf("Megumin (2023) show"), right), mine.updatedWith(fresh).lines())
        // A list that has the film under both names keeps its own.
        assertEquals(listOf(show, film), saga("Release order" to listOf(listOf(show, "Movie: Legend of Crimson (2019)", film))).withoutSameTitles().lines().flatten())
    }

    @Test
    fun geminisOrderReplacesAMixedUpOne() {
        val show = "KonoSuba (2016) show"
        val film = "KonoSuba: Legend of Crimson (2019)"
        val mixed = saga(
            "Release order" to listOf(listOf(show, film, "Mine (2020)", "Taken out (2021)")),
            "Story order" to listOf(listOf("Megumin (2023) show", "Red Stream (2016)", "Impostors (2017)"), listOf("$show E1-10", "$show E11-20", film, "Mine (2020)", "$show E21+", "Taken out (2021)")),
        ).without(listOf(parseSagaStop("Taken out (2021)")))
        val main = listOf("$show S1", "Red Stream (2016)", "$show S2", "Impostors (2017)", film)
        val fresh = saga(
            "Release order" to listOf(main + "Taken out (2021)" + "Megumin (2023) show" + "$show S3"),
            "Story order" to listOf(listOf("Megumin (2023) show"), main + "$show S3" + "Taken out (2021)"),
        )
        val sorted = mixed.orderedLike(fresh)
        assertEquals(listOf(main + "Mine (2020)" + "Megumin (2023) show" + "$show S3"), sorted.lines(0))
        assertEquals(listOf(listOf("Megumin (2023) show"), main + "Mine (2020)" + "$show S3"), sorted.lines(1))
        assertEquals(sorted.lines(), sorted.orderedLike(fresh).lines())
        // A list by hand gets Gemini's orders, and a show split by hand stays split.
        val hand = MySaga(name = "KonoSuba").plus(parseSagaStop(film)).plus(parseSagaStop("Mine (2020)"))
        assertTrue(!hand.isOrdered && sorted.isOrdered)
        assertEquals(listOf("Release order", "Story order"), hand.orderedLike(fresh).orders.map { it.name })
        assertTrue("Mine (2020)" in hand.orderedLike(fresh).lines(1).flatten())
        val split = clover.withEpisodes(clover.stops.first(), 1..157)
        assertEquals(split.lines(), split.orderedLike(clover).lines())
    }

    @Test
    fun allSpecialsOfAShowAreNoStop() {
        val answer = saga("Release order" to listOf(listOf("KonoSuba (2016) show S1", "KonoSuba (2016) show S0", "KonoSuba! 3 (2024) show S0 (2024)", "Crimson (2019)")))
        assertEquals(listOf("KonoSuba (2016) show S1", "Crimson (2019)"), answer.tidied().lines().flatten())
    }

    @Test
    fun geminiSplitsAShowThatWasWhole() {
        val show = "Black Clover (2017) show"
        val fresh = saga(
            "Release order" to listOf(listOf(show, "Sword (2023)")),
            "Story order" to listOf(listOf("$show E1-157", "Sword (2023)", "$show E158-170")),
        )
        // The order with the film in the middle is new; the release order stays.
        val added = clover.splitLike(fresh).updatedWith(fresh)
        assertEquals(clover.lines(), added.lines())
        assertEquals("Story order", added.orders[1].name)
        // One that was there is split in place, with the film between its parts.
        val story = saga("Story order" to listOf(listOf("Extra (2016)", show, "Mini (2019) show"), listOf("Sword (2023)")))
        val split = story.splitLike(fresh)
        assertEquals(listOf(listOf("Extra (2016)", "$show E1-157", "Mini (2019) show"), listOf("Sword (2023)", "$show E158+")), split.lines())
        // Numbers somebody typed themselves aren't changed.
        val mine = story.withEpisodes(sagaStopOrNull(show)!!, 1..150)
        assertEquals(mine.lines(), mine.splitLike(fresh).lines())
        // Episodes that don't add up are left alone.
        val wrong = saga("Story order" to listOf(listOf("$show E1-157", "Sword (2023)", "$show E160+")))
        assertEquals(story.lines(), story.splitLike(wrong).lines())
        // A film that was taken out doesn't come back with a new order.
        val without = clover.without(listOf(sagaStopOrNull("Sword (2023)")!!)).splitLike(fresh)
        assertEquals(listOf(listOf("$show E1-157", "$show E158-170")), without.lines(1))
    }

    @Test
    fun newerEpisodesAreNotLeftOut() {
        val answer = saga("Story order" to listOf(listOf("Show (2017) show E1-157", "Film (2023)", "Show (2017) show E158-170", "Other (2019) show")))
        assertEquals(listOf("Show (2017) show E1-157", "Film (2023)", "Show (2017) show E158+", "Other (2019) show"), answer.withOpenEnds().lines().flatten())
    }

    @Test
    fun anOvaCanBeListedAsASeries() {
        val special = sagaStopOrNull("Black Clover: Jump Festa 2016 Special (2016)")!!
        assertTrue(special.isEpisodic("Black Clover: Jump Festa 2016 Special", null))
        assertTrue(!special.isEpisodic("Black Clover", null))
        // The film of that name isn't the show of that name.
        assertTrue(!sagaStopOrNull("Rurouni Kenshin (2012)")!!.isEpisodic("Rurouni Kenshin", null))
        assertTrue(sagaStopOrNull("Short OVA (2012)")!!.isEpisodic("Short OVA", "2012"))
    }
}
