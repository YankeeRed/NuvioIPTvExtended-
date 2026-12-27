package com.nuvio.app.features.home.sagas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SagaNewsTest {
    private val day = 24 * 3_600_000L
    private val now = 1_000 * day

    private fun saga(vararg lines: String) = MySaga(id = "a", name = "Test", orders = listOf(WrittenOrder("Release order", listOf(WrittenPart("P", lines.toList())))))
    private fun MySaga.lines() = orders.single().parts.single().stops
    private fun List<SagaStop>.lines() = map { it.line }

    @Test
    fun everySagaGetsItsTurnOnceAWeek() {
        val ids = List(16) { "s$it" }
        var state = SagaNewsState()
        val asked = mutableListOf<String>()
        repeat(14) { i ->
            val time = now + i * day
            val due = state.due(ids, time)
            assertTrue(due.size <= 3)
            // Opening the app again the same day asks nothing more.
            state = state.copy(ranAt = time, sagas = state.sagas + due.associateWith { SagaNews(checkedAt = time) })
            assertEquals(emptyList(), state.due(ids, time + day / 2))
            asked += due
            if (i == 6) assertEquals(ids.toSet(), asked.toSet())
        }
        assertTrue(asked.groupingBy { it }.eachCount().values.all { it == 2 })
        // Three days without the app: their turns come together.
        assertEquals(9, state.due(ids, now + 16 * day).size)
        assertEquals(emptyList(), state.copy(on = false).due(ids, now + 90 * day))
        assertEquals(emptyList(), SagaNewsState().due(emptyList(), now))
    }

    @Test
    fun aSeasonIsNewsOnlyWhenItCameOutSinceTheLastLook() {
        val stops = listOf(parseSagaStop("Show (2016) show"))
        val key = stops.single().titleKey
        val first = SagaNews().withSeasons(stops, mapOf(key to 3))
        assertEquals(emptyList(), first.items(null))
        // Nobody answered: nothing is forgotten.
        assertEquals(first, first.withSeasons(stops, emptyMap()))
        val later = first.withSeasons(stops, mapOf(key to 4))
        assertEquals(listOf("Show (2016) show S4"), later.items(null).lines())
        assertEquals(later, later.withSeasons(stops, mapOf(key to 4)))
    }

    @Test
    fun aNewSeasonGoesBehindTheOneBefore() {
        val own = saga("Show (2016) show S1-2", "Film (2019)", "Show (2016) show S3", "Spin-off (2023) show")
        val key = parseSagaStop("Show (2016) show").titleKey
        val news = SagaNews(seasons = mapOf(key to 4, parseSagaStop("Spin-off (2023) show").titleKey to 2))
        assertEquals(listOf("Show (2016) show S4"), own.additions(news).lines())
        assertEquals(listOf("Show (2016) show S1-2", "Film (2019)", "Show (2016) show S3", "Show (2016) show S4", "Spin-off (2023) show"), own.withNews(news).lines())
        assertEquals(emptyList(), own.withNews(news).items(news))
        // Already listed before it came out: nothing to add, but worth telling.
        val listed = own.withNews(news)
        assertEquals(listOf("Show (2016) show S4"), news.copy(out = listOf("Show (2016) show S4")).items(listed).lines())
    }

    private fun MySaga.items(news: SagaNews) = news.items(this)

    @Test
    fun ignoredTitlesDontComeBack() {
        val own = saga("Film (2019)", "Show (2016) show S1")
        val news = SagaNews(
            seasons = mapOf(parseSagaStop("Show (2016) show").titleKey to 2),
            fresh = saga("Film (2019)", "Film Two (2026)", "Show (2016) show S1"),
        )
        assertEquals(setOf("Film Two (2026)", "Show (2016) show S2"), own.additions(news).lines().toSet())
        val ignored = own.without(own.additions(news))
        assertEquals(own.lines(), ignored.lines())
        assertEquals(emptyList(), news.items(ignored))
    }
}
