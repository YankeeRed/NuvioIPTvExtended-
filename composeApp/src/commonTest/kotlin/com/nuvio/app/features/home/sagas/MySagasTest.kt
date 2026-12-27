package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.addons.RawHttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class MySagasTest {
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
    }
}
