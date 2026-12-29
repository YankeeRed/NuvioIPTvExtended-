package com.nuvio.app.features.home.sagas

import com.nuvio.app.features.details.MetaVideo
import kotlin.test.Test
import kotlin.test.assertEquals

/** The My Hero Academia saga the user got on 2026-12-29. */
class SagaDatesTest {
    private val mha = "My Hero Academia (2016) show"
    private val vigilantes = "My Hero Academia: Vigilantes (2025) show"
    private val notebook = "My Hero Academia: Hero Notebook (2017)"
    private val dead = "Training of the Dead (2017)"
    private val rising = "My Hero Academia: Heroes Rising (2019)"
    private val survival = listOf("Make It! Do-or-Die Survival Training, Part 1 (2020)", "Make It! Do-or-Die Survival Training, Part 2 (2020)")
    private val mission = "My Hero Academia: World Heroes' Mission (2021)"
    private val next = "My Hero Academia: You're Next (2024)"
    private val memories = "Memories Episode 1 - Izuku Midoriya: Resolve (2024)"
    private val more = "My Hero Academia: More (2026)"

    private fun episode(season: Int, day: String) = MetaVideo(id = "$season", title = "", released = day, season = season, episode = 1)
    private fun special(episode: Int, line: String, day: String, runtime: Int) =
        MetaVideo(id = "0:$episode", title = line.substringBeforeLast(" ("), released = "${day}T00:00:00.000Z", season = 0, episode = episode, runtime = runtime)

    private val shows = listOf(
        parseSagaStop(mha) to listOf("2016-04-03", "2017-04-01", "2018-04-07", "2019-10-12", "2021-03-27", "2022-10-01", "2024-05-04", "2025-10-04").mapIndexed { i, day -> episode(i + 1, day) } +
            special(2, notebook, "2017-03-25", 24) + special(3, dead, "2017-06-02", 23) + special(7, rising, "2019-12-20", 104) +
            special(8, survival[0], "2020-08-16", 23) + special(9, survival[1], "2020-08-16", 23) + special(16, memories, "2024-04-06", 24) + special(23, more, "2026-05-02", 24),
        parseSagaStop(vigilantes) to listOf(episode(1, "2025-04-07"), episode(2, "2026-01-05")),
    )

    private fun order(name: String, vararg parts: List<String>) = WrittenOrder(name, parts.mapIndexed { i, its -> WrittenPart("Part $i", its) })
    private fun sorted(vararg orders: WrittenOrder, places: List<WrittenPlace> = emptyList()) =
        MySaga(id = "a", name = "My Hero Academia", orders = orders.toList(), places = places).withDates(shows).orders.map { order -> order.parts.map { it.stops } }

    @Test
    fun theReleaseOrderGoesByTheDaysOfTheAddOns() {
        val release = order(
            "Release order",
            listOf("$mha S1", "$mha S2", dead, notebook, "$mha S3"),
            listOf("$mha S4", rising, "$mha S5") + survival + mission,
            // The day of these two films isn't listed, only their year.
            listOf("$mha S6", "$mha S7", next, memories, "$mha S8", "$vigilantes S1", more, "$vigilantes S2"),
        )
        val right = listOf(
            listOf("$mha S1", notebook, "$mha S2", dead, "$mha S3"),
            listOf("$mha S4", rising) + survival + "$mha S5" + mission,
            listOf("$mha S6", memories, "$mha S7", next, "$vigilantes S1", "$mha S8", "$vigilantes S2", more),
        )
        assertEquals(right, sorted(release).single())
        assertEquals(right, sorted(order("Release order", *right.toTypedArray())).single())
    }

    @Test
    fun anOvaIsNotBehindALaterSeasonOfItsShow() {
        val release = order("Release order", listOf("$mha S1", "$mha S2"))
        val story = order("Story order", listOf("$vigilantes S1", "$mha S1", rising), listOf("$mha S5") + survival + mission)
        assertEquals(listOf(listOf("$vigilantes S1", "$mha S1", rising), survival + "$mha S5" + mission), sorted(release, story)[1])
        // A film can be set later than it came out, and an episode Gemini named counts.
        val film = order("Story order", listOf("$mha S1", "$mha S5", rising))
        assertEquals(film.parts.map { it.stops }, sorted(release, film)[1])
        assertEquals(story.parts.map { it.stops }, sorted(release, story, places = survival.map { WrittenPlace(it, mha, 90) })[1])
    }

    @Test
    fun whatNobodyKnowsTheDayOfStaysWhereTheYearsAllow() {
        val other = "Something Else (2018) show"
        val release = order("Release order", listOf("Old Film (2009)", "$mha S1", "$mha S2", other, "$other S2", "$mha S3", "New Film (2016)"))
        assertEquals(listOf(listOf("Old Film (2009)", "$mha S1", "New Film (2016)", "$mha S2", other, "$other S2", "$mha S3")), sorted(release).single())
        assertEquals(listOf(release), MySaga(orders = listOf(release)).withDates(emptyList()).orders)
    }
}
