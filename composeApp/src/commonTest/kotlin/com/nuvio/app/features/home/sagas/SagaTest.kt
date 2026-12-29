package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.insights.TitleFacts
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.watchedItemKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SagaTest {
    @Test
    fun readsStops() {
        assertEquals(SagaStop(listOf("Dune", "Dune: Part One"), 2021, false), parseSagaStop("Dune / Dune: Part One (2021)"))
        assertEquals(SagaStop(listOf("Fate/Zero"), 2011, true), parseSagaStop("Fate/Zero (2011) show"))
        assertEquals(1..2, parseSagaStop("The Mandalorian (2019) show S1-2").seasons)
        assertEquals(3..3, parseSagaStop("The Mandalorian (2019) show S3").seasons)
        assertTrue(parseSagaStop("A (2019) show S2+").openEnded)
        assertEquals("Evangelion: 1.0 You Are (Not) Alone", parseSagaStop("Evangelion: 1.0 You Are (Not) Alone (2007)").name)
    }

    @Test
    fun catalogIsSound() {
        val sagas = SagaCatalog.all
        assertEquals(41, sagas.size)
        assertEquals(sagas.size, sagas.map { it.id }.toSet().size)
        sagas.forEach { saga ->
            assertEquals(saga.orders.size, saga.orders.map { it.name }.toSet().size, saga.id)
            val released = saga.orders.first().stops.map { it.key }.toSet()
            saga.orders.forEach { order ->
                val where = "${saga.id}, ${order.name}"
                assertTrue(order.stops.size >= 3, where)
                assertTrue(order.parts.all { it.stops.isNotEmpty() }, where)
                assertEquals(order.stops.size, order.stops.map { it.key }.toSet().size, where)
                assertEquals(emptySet(), order.stops.map { it.key }.toSet() - released, where)
            }
        }
    }

    @Test
    fun aTitleKnowsItsSagas() {
        fun ids(name: String, isShow: Boolean, year: Int?, id: String = "x", answers: Map<String, SagaAnswer> = emptyMap()) =
            sagasWith(SagaCatalog.all, answers, id, name, isShow, year).map { it.id }
        assertEquals(listOf("fate"), ids("Fate/Zero", isShow = true, year = 2011))
        // Another title of the same name.
        assertEquals(emptyList(), ids("Fate/Zero", isShow = false, year = 2011))
        assertEquals(emptyList(), ids("Fate/Zero", isShow = true, year = 1999))
        assertEquals(emptyList(), ids("", isShow = true, year = 2011))
        val zero = parseSagaStop("Fate/Zero (2011) show")
        val answers = mapOf(zero.titleKey to SagaAnswer(SagaTitle("tt9", "series", "Fate Zero")))
        assertEquals(listOf("fate"), ids("Whatever it is called", isShow = true, year = null, id = "tt9", answers = answers))
        assertEquals("Fate/Zero (2011)" to true, sagaStopOf("Fate/Zero", "series", "2011-2012"))
        assertEquals("Dune" to false, sagaStopOf(" Dune ", "movie", null))
        assertNull(sagaStopOf("News", "channel", null))
    }

    @Test
    fun fateStartsWithoutSpoilers() {
        val fate = SagaCatalog.byId("fate")!!
        val names = fate.orders.first().stops.map { it.name }
        assertTrue(names.indexOf("Fate/Zero") > names.indexOf("Fate/stay night: Heaven's Feel III. Spring Song"))
        assertTrue(names.indexOf("Fate/Apocrypha") > names.indexOf("Fate/Zero"))
        assertEquals(names.toSet(), fate.orders[1].stops.map { it.name }.toSet())
        assertEquals(fate.orders[1].stops.map { it.year }, fate.orders[1].stops.map { it.year }.sorted())
    }

    private val order = sagaOrder("Release", "# One\nFirst (2001)\nShow (2005) show S1\nShow (2005) show S2\n# Two\nLast (2010)\nLater (2030)")
    private val show = SagaAnswer(SagaTitle("tt2", "series", "Show", year = "2005-2008"))

    private fun film(name: String, year: String) = WatchedItem(id = "x", type = "movie", name = name, releaseInfo = year, markedAtEpochMs = 1)

    private fun progress(
        answers: Map<String, SagaAnswer> = emptyMap(),
        facts: Map<String, TitleFacts> = emptyMap(),
        watched: List<WatchedItem> = emptyList(),
        keys: Set<String> = emptySet(),
        fully: Set<String> = emptySet(),
    ) = SagaKnowledge(answers, facts, watched, keys, fully, thisYear = 2026).progress(order)

    @Test
    fun startsAtTheFirstStop() {
        val progress = progress()
        assertEquals("First", progress.next?.name)
        assertEquals(0 to 4, progress.done to progress.total)
        assertFalse(progress.begun)
        assertEquals(StopState.NotOut, progress.of(order.stops.last()).state)
    }

    @Test
    fun watchedFilmsCountByNameAndYear() {
        assertEquals("Show", progress(watched = listOf(film("first", "2001"))).next?.name)
        assertEquals("First", progress(watched = listOf(film("First", "1980"))).next?.name)
    }

    @Test
    fun seasonsCountOnTheirOwn() {
        val answers = mapOf(order.stops[1].titleKey to show)
        val facts = mapOf("series:tt2" to TitleFacts(seasons = mapOf(1 to listOf(1, 2), 2 to listOf(1, 2))))
        val keys = setOf(1 to 1, 1 to 2, 2 to 1).map { (season, episode) -> watchedItemKey("series", "tt2", season, episode) }.toSet()
        val progress = progress(answers, facts, listOf(film("First", "2001")), keys)
        assertEquals(StopState.Done, progress.of(order.stops[1]).state)
        assertEquals(StopStatus(StopState.Started, 1, at = 2, until = 2), progress.of(order.stops[2]))
        assertEquals("2/2", progress.of(order.stops[1]).count)
        assertEquals(order.stops[2], progress.next)
        assertEquals(2 to 4, progress.done to progress.total)
        assertEquals(2 to 3, progress.countOf(order.parts.first()))
    }

    @Test
    fun aShowWatchedWholeCountsForEverySeason() {
        val progress = progress(mapOf(order.stops[1].titleKey to show), fully = setOf(watchedItemKey("series", "tt2")))
        assertEquals(2, progress.done)
    }

    @Test
    fun whatNobodyKnowsDoesNotCount() {
        val progress = progress(mapOf(order.stops[3].titleKey to SagaAnswer()))
        assertEquals(StopState.Unknown, progress.of(order.stops[3]).state)
        assertEquals(3, progress.total)
    }

    @Test
    fun endsWhenEverythingOutIsWatched() {
        val progress = progress(
            mapOf(order.stops[1].titleKey to show),
            watched = listOf(film("First", "2001"), film("Last", "2010")),
            fully = setOf(watchedItemKey("series", "tt2")),
        )
        assertNull(progress.next)
        assertTrue(progress.finished)
        assertEquals(1f, progress.fraction)
    }

    @Test
    fun begunSagasComeFirstAndFinishedOnesLast() {
        fun at(done: Int, next: Boolean) = SagaProgress(emptyMap(), done, 10, if (next) order.stops[0] else null)
        val sorted = sortedForHome(listOf("new" to at(0, true), "finished" to at(10, false), "begun" to at(2, true), "nearly" to at(9, true)))
        assertEquals(listOf("nearly", "begun", "new", "finished"), sorted.map { it.first })
    }

    @Test
    fun postersStartAtTheNextStop() {
        val unknown = mapOf(order.stops[3].titleKey to SagaAnswer())
        assertEquals(listOf("First", "Show", "Last"), coverStops(order, progress(), 3).map { it.name })
        // Two seasons are one poster, and a title nobody knows has none.
        assertEquals(listOf("Show", "First"), coverStops(order, progress(unknown, watched = listOf(film("First", "2001"))), 3).map { it.name })
    }

    @Test
    fun logosBelongToASaga() {
        assertEquals("Star Wars", SagaCatalog.byId("starwars")?.logoStop?.name)
        assertNull(SagaCatalog.byId("marvel")?.logoStop)
        SagaCatalog.logoTitles.keys.forEach { id -> assertTrue(SagaCatalog.byId(id)?.logoStop != null, id) }
    }

    @Test
    fun recommendsNothingFromTheSagaItself() {
        fun title(name: String, type: String = "movie") = MetaPreview(id = name, type = type, name = name)
        val saga = Saga("s", "S", "S", 0, listOf(order))
        val lists = listOf(listOf(title("X"), title("first"), title("Y")), listOf(title("Z"), title("X"), title("X", "series")))
        assertEquals(listOf("X", "Z", "Y", "X"), moreLikeSaga(saga, lists).map { it.name })
        assertEquals(emptyList(), moreLikeSaga(saga, emptyList()))
        assertEquals(listOf("First", "Last", "Later"), tasteStops(order) { true }.map { it.name })
        assertEquals(emptyList(), tasteStops(order) { false })
    }

    @Test
    fun aTitleFoundUnderAnotherNameSaysSo() {
        val stop = SagaStop(listOf("KonoSuba 3 OVA", "KonoSuba 3: Bonus Stage"), 2024, isShow = false)
        assertEquals("KonoSuba Bonus", foundAs(stop, SagaTitle("tt1", "movie", "KonoSuba Bonus")))
        assertEquals(null, foundAs(stop, SagaTitle("tt1", "movie", "Konosuba 3 - Bonus Stage")))
        assertEquals(null, foundAs(stop, SagaTitle("tt1", "movie", "")))
    }

    @Test
    fun longNamesStartWithWhatSetsThemApart() {
        val show = "KonoSuba: God's Blessing on This Wonderful World!"
        val film = "$show Legend of Crimson"
        val other = "KonoSuba: An Explosion on This Wonderful World!"
        val names = listOf(show, film, other)
        assertEquals("Legend of Crimson", distinctName(film, names))
        assertEquals("An Explosion on This Wonderful World!", distinctName(other, names))
        assertEquals(
            "The Movie: Mugen Train",
            distinctName("Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train", listOf("Demon Slayer: Kimetsu no Yaiba")),
        )
        // Short enough, no new part, or nothing shared: whole.
        assertEquals("Rocky Balboa", distinctName("Rocky Balboa", listOf("Rocky")))
        val strange = "Doctor Strange in the Multiverse of Madness and More"
        assertEquals(strange, distinctName(strange, listOf("Doctor Strange")))
        assertEquals(show, distinctName(show, listOf(show, "Another")))
        // "3 OVA" says nothing on its own.
        assertEquals("$show 3 OVA", distinctName("$show 3 OVA", names))
    }

    @Test
    fun episodesCountThroughAllSeasons() {
        val split = sagaOrder("Story", "# All\nShow (2005) show E1-3\nFilm (2006)\nShow (2005) show E4+\nShow (2005) show E6+")
        val facts = mapOf("series:tt2" to TitleFacts(seasons = mapOf(2 to listOf(1, 2, 3), 0 to listOf(1), 1 to listOf(1, 2))))
        val keys = setOf(1 to 1, 1 to 2, 2 to 1, 2 to 2).map { (season, episode) -> watchedItemKey("series", "tt2", season, episode) }.toSet()
        val progress = SagaKnowledge(mapOf(split.stops[0].titleKey to show), facts, emptyList(), keys, emptySet(), thisYear = 2026).progress(split)
        assertEquals(StopState.Done, progress.of(split.stops[0]).state)
        assertEquals("Film", progress.next?.name)
        assertEquals(StopStatus(StopState.Started, 1, at = 5, until = 5), progress.of(split.stops[2]))
        assertEquals(StopState.NotOut, progress.of(split.stops[3]).state)
    }

    @Test
    fun aStopSaysWhichEpisodeComesNext() {
        val split = sagaOrder("Story", "# All\nShow (2005) show E1-59\nShow (2005) show E60-157\nShow (2005) show E158+\nShow (2005) show S2")
        val facts = mapOf("series:tt2" to TitleFacts(seasons = mapOf(1 to (1..170).toList(), 2 to (1..12).toList())))
        fun counts(seen: Collection<Int>, fully: Set<String> = emptySet()) = SagaKnowledge(
            mapOf(split.stops[0].titleKey to show), facts, emptyList(), seen.map { watchedItemKey("series", "tt2", 1, it) }.toSet(), fully, thisYear = 2026,
        ).let { known -> split.stops.map { known.status(it).count } }
        assertEquals(listOf("1/59", "60/157", "158/182", "1/12"), counts(emptyList()))
        assertEquals(listOf("2/59", "60/157", "158/182", "1/12"), counts(listOf(1)))
        assertEquals(listOf("59/59", "61/157", "158/182", "1/12"), counts(1..60))
        // One that was skipped comes first.
        assertEquals("2/59", counts(listOf(1, 3, 4)).first())
        assertEquals(listOf("59/59", "157/157", "182/182", "12/12"), counts(emptyList(), setOf(watchedItemKey("series", "tt2"))))
        assertEquals(null, StopStatus(StopState.Ahead).count)
    }

    @Test
    fun anOvaListedAsASeriesIsDoneAfterItsEpisodes() {
        val ova = sagaOrder("Release", "# All\nLong Name Of Ova (2005)")
        val answers = mapOf(ova.stops[0].titleKey to SagaAnswer(SagaTitle("kitsu:1", "series", "Long Name Of Ova")))
        val facts = mapOf("series:kitsu:1" to TitleFacts(seasons = mapOf(1 to listOf(1, 2))))
        fun state(vararg seen: Int) = SagaKnowledge(
            answers, facts, emptyList(), seen.flatMap { listOf(watchedItemKey("series", "kitsu:1", 1, it)) }.toSet(), emptySet(), thisYear = 2026,
        ).status(ova.stops[0]).state
        assertEquals(listOf(StopState.Ahead, StopState.Started, StopState.Done), listOf(state(), state(1), state(1, 2)))
    }
}
