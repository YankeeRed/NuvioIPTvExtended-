package com.nuvio.app.features.anilist

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class AniListTest {
    private fun entry(id: Int, start: Long?, episodes: Int?, format: String = "TV", vararg names: String) =
        AniListEntry(id, format, episodes, start, 2020, names.toList())

    /** Weekly from [start]. */
    private fun weekly(season: Int, numbers: IntRange, start: Long) = numbers.mapIndexed { i, number -> AiredEpisode(season, number, start + i * 7) }

    @Test
    fun halvesOfASeasonAreTheirOwnEntries() {
        val seasons = listOf(entry(1, 1000, 12), entry(2, 2000, 12), entry(3, 1500, 1, "MOVIE"))
        val aired = weekly(1, 1..12, 1000) + weekly(1, 13..24, 2001) + AiredEpisode(0, 1, 1990)
        assertEquals(1 to 12, AniListMatching.place(seasons, aired, 1, 12)?.let { it.first.id to it.second })
        assertEquals(2 to 1, AniListMatching.place(seasons, aired, 1, 13)?.let { it.first.id to it.second })
        assertEquals(2 to 12, AniListMatching.place(seasons, aired, 1, 24)?.let { it.first.id to it.second })
    }

    @Test
    fun oneEntryCanSpanSeasons() {
        val aired = weekly(1, 1..50, 1000) + weekly(2, 1..50, 1400)
        assertEquals(1 to 53, AniListMatching.place(listOf(entry(1, 1000, null)), aired, 2, 3)?.let { it.first.id to it.second })
    }

    @Test
    fun whatDoesNotAddUpIsLeftAlone() {
        val seasons = listOf(entry(1, 1000, 12))
        // A later season AniList's links didn't lead to.
        assertNull(AniListMatching.place(seasons, weekly(1, 1..12, 1000) + weekly(2, 1..12, 2000), 2, 1))
        assertNull(AniListMatching.place(seasons, weekly(1, 1..12, 1000), 1, 13))
        assertNull(AniListMatching.place(seasons, listOf(AiredEpisode(1, 1, null), AiredEpisode(1, 2, 1007)), 1, 2))
        assertNull(AniListMatching.place(listOf(entry(1, 5000, 12)), weekly(1, 1..3, 1000), 1, 1))
    }

    @Test
    fun theFirstSeasonNeedsTheNameOrTheDay() {
        val show = entry(1, 1000, 12, "TV", "KonoSuba: God's Blessing", "KonoSuba")
        val other = entry(2, 1030, 12, "TV", "Another")
        assertEquals(1, AniListMatching.firstSeason(listOf(other, show), "Konosuba", 1020)?.id)
        assertEquals(2, AniListMatching.firstSeason(listOf(show, other), "Unknown", 1029)?.id)
        assertNull(AniListMatching.firstSeason(listOf(show, other), "Unknown", 1015))
        assertNull(AniListMatching.film(listOf(show), "KonoSuba", 2020))
        assertEquals(3, AniListMatching.film(listOf(entry(3, 1, 1, "MOVIE", "Your Name.")), "Your Name", 2021)?.id)
    }

    @Test
    fun theListOnlyMovesForward() {
        assertEquals(AniListChange(1, "CURRENT"), AniListMatching.change(null, 1, 12))
        assertEquals(AniListChange(12, "COMPLETED"), AniListMatching.change(AniListState("CURRENT", 11), 12, 12))
        assertEquals(AniListChange(5, "CURRENT"), AniListMatching.change(AniListState("PAUSED", 4), 5, null))
        assertEquals(AniListChange(12, "REPEATING"), AniListMatching.change(AniListState("REPEATING", 3), 12, 12))
        assertNull(AniListMatching.change(AniListState("CURRENT", 7), 7, 12))
        assertNull(AniListMatching.change(AniListState("COMPLETED", 0), 3, 12))
    }

    @Test
    fun readsTheSignIn() {
        assertEquals(AniListAccounts.Answer("abc.d-e_f", 60), AniListAccounts.parseAnswer("nuvioiptv://auth/anilist#access_token=abc.d-e_f&token_type=Bearer&expires_in=60"))
        assertEquals("", AniListAccounts.parseAnswer("nuvioiptv://auth/anilist?error=access_denied")?.token)
        assertNull(AniListAccounts.parseAnswer("nuvioiptv://auth/simkl#access_token=abc"))
        assertNull(AniListAccounts.parseAnswer("nuvioiptv://auth/anilistic#access_token=abc"))
    }

    @Test
    fun readsAnEntry() {
        val text = """{"id":21202,"format":"TV","episodes":null,"startDate":{"year":2016,"month":1,"day":14},
            "title":{"romaji":"Kono Subarashii","english":null},"synonyms":["KonoSuba"],
            "relations":{"edges":[{"relationType":"SEQUEL","node":{"id":5,"type":"ANIME"}},{"relationType":"ADAPTATION","node":{"id":6,"type":"MANGA"}}]}}"""
        val entry = AniListProgress.parseEntry(Json.parseToJsonElement(text))!!
        assertEquals(listOf("Kono Subarashii", "KonoSuba"), entry.names)
        assertEquals(listOf(5), entry.sequels)
        assertEquals(16_814L, entry.startDay)
        assertNull(entry.episodes)
        assertNull(AniListProgress.parseEntry(null))
    }

    @Test
    fun watchedAtTheCreditsOrNearTheEnd() {
        assertTrue(AniListProgress.isWatched(80.0, null))
        assertTrue(AniListProgress.isWatched(75.0, 74.0))
        assertFalse(AniListProgress.isWatched(75.0, null))
    }
}
