package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SagaPlacesTest {
    private val show = "Black Clover (2017) show"
    private val film = "Black Clover: Sword of the Wizard King (2023)"
    private val pilot = "Black Clover: Jump Festa 2016 Special (2016)"
    private val festa = "The All Magic Knights Thanksgiving Festa (2018)"

    private fun video(season: Int, episode: Int, day: String, title: String = "") = MetaVideo(id = "$season:$episode", title = title, released = day, season = season, episode = episode)

    /** The way the user's add-on lists it: one season of 170 episodes, then the new one. */
    private val videos = (1..50).map { video(1, it, "2017-10-03") } + (51..170).map { video(1, it, "2019-01-01") } + (1..12).map { video(2, it, "2026-10-01") } +
        video(0, 2, "2018-11-25", "The All Magic Knights Thanksgiving Festa")
    private val shows = listOf(parseSagaStop(show) to videos)

    private fun order(name: String, vararg parts: List<String>) = WrittenOrder(name, parts.mapIndexed { i, its -> WrittenPart("Part $i", its) })
    private fun saga(vararg orders: WrittenOrder, after: Int? = 157) = MySaga(id = "a", name = "Black Clover", orders = orders.toList(), places = listOf(WrittenPlace(film, show, after)))
    private fun WrittenOrder.lines() = parts.map { it.stops }

    private val release = order("Release order", listOf(pilot, "$show S1", festa), listOf(film, "$show S2"))

    @Test
    fun aMissingStoryOrderIsMadeWithTheFilmInTheMiddle() {
        val split = saga(release).withPlaces(shows)
        assertEquals(listOf("Release order", "Story order"), split.orders.map { it.name })
        assertEquals(release, split.orders[0])
        assertEquals(listOf(listOf(pilot, "$show E1-50", festa, "$show E51-157"), listOf(film, "$show E158+")), split.orders[1].lines())
        assertTrue(split.places.isEmpty())
        // Every one of them can be read again.
        assertTrue(split.orders[1].parts.flatMap { it.stops }.all { sagaStopOrNull(it) != null })
    }

    @Test
    fun aStoryOrderThatIsThereIsSplit() {
        val story = order("Story order", listOf(show), listOf("Another (2020) show"), listOf(film))
        assertEquals(listOf(listOf("$show E1-157", film, "$show E158+"), listOf("Another (2020) show")), saga(release, story).withPlaces(shows).orders[1].lines())
        // Without anything from an add-on, too.
        assertEquals(listOf(listOf("$show E1-157", film, "$show E158+"), listOf("Another (2020) show")), saga(release, story).withPlaces(emptyList()).orders[1].lines())
    }

    /** What the user got on 2026-12-29: the special was next behind episode 157, before the film. */
    @Test
    fun anOvaBehindTheSamePartGoesWhereItCameOut() {
        val story = order("Story order", listOf(pilot, "$show E1-157", festa), listOf(film, "$show E158-170", "$show S2"))
        val split = saga(release, story).withPlaces(shows)
        assertEquals(release, split.orders[0])
        assertEquals(listOf(listOf(pilot, "$show E1-50", festa, "$show E51-157"), listOf(film, "$show E158+")), split.orders[1].lines())
        // Put between two parts on purpose it stays there, and a show that goes on in the next part does, too.
        val own = order("Story order", listOf("$show E1-60", festa), listOf("$show E61-100"), listOf("$show E101-157", film, "$show E158+"))
        assertEquals(own, saga(release, own).withPlaces(shows).orders[1])
        val mixed = order("Story order", listOf("$show E158+", "$show E1-157", film))
        assertEquals(mixed, saga(release, mixed).withPlaces(shows).orders[1])
    }

    @Test
    fun whatIsRightStaysAsItIs() {
        val own = order("Story order", listOf("$show E1-150", film, "$show E151+"))
        assertEquals(own, saga(release, own).withPlaces(shows).orders[1])
        // Between two seasons, behind all of it, or without a number there is nothing to split.
        for (after in listOf(170, 182, 500, 0, null)) assertEquals(listOf(release), saga(release, after = after).withPlaces(shows).orders)
        // Nobody knows how many episodes come before the other show.
        val unclear = order("Story order", listOf("$show S1", "Another (2020) show", "$show S2", film))
        assertEquals(unclear, saga(release, unclear).withPlaces(emptyList()).orders[1])
        assertEquals(listOf(release), saga(release).copy(places = listOf(WrittenPlace("Nothing", "of use", 3), WrittenPlace(film, "Other (2017) show", 3))).withPlaces(shows).orders)
    }

    @Test
    fun placesAreReadFromTheAnswer() {
        fun read(between: String) = SagaAi.readAnswer(
            "data: " + kotlinx.serialization.json.buildJsonObject {
                put("candidates", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.buildJsonObject {
                    put("content", kotlinx.serialization.json.buildJsonObject {
                        put("parts", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.buildJsonObject {
                            put("text", kotlinx.serialization.json.JsonPrimitive("""{"name":"Black Clover","between":$between,"orders":[{"name":"Release order","parts":[{"name":"All","stops":["$show","$film"]}]}]}"""))
                        })))
                    })
                })))
            },
        )
        val answer = read("""[{"title":"$film","show":"$show","after":157}]""")
        assertEquals(listOf(WrittenPlace(film, show, 157)), answer.places)
        assertEquals(listOf(listOf("$show E1-157", film, "$show E158+")), answer.withPlaces(emptyList()).orders.last().lines())
        // A mistake there doesn't cost the list.
        assertEquals(emptyList(), read(""""none"""").places)
        assertEquals(1, read(""""none"""").orders.size)
        assertTrue("\"between\"" in sagaPrompt("Black Clover", "", "2026-12-28"))
    }
}
