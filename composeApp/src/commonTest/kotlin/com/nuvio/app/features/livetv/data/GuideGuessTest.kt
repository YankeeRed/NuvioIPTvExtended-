package com.nuvio.app.features.livetv.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GuideGuessTest {
    private fun loose(name: String) = GuideGuess.loose(LiveTvRepository.plainName(name))
    private fun station(vararg names: String) = GuideGuess.station(names.map { LiveTvRepository.plainName(it) })

    @Test fun namesThatMeanTheSameChannel() {
        listOf("Bloomberg" to "Bloomberg TV HD", "Bloomberg Television" to "Bloomberg Business Television", "C-SPAN 1" to "C-Span", "The Weather Channel" to "Weather Channel",
            "Fox News" to "US: Fox News Channel", "History" to "History Channel HD", "CNN USA" to "CNN", "HBO East" to "HBO")
            .forEach { (a, b) -> assertEquals(assertNotNull(loose(a), a), loose(b), "$a / $b") }
    }

    @Test fun otherChannelsStayApart() {
        listOf("HBO" to "HBO West", "HBO" to "HBO 2", "BBC News" to "BBC One", "Fox" to "Fox News", "C-SPAN 1" to "C-SPAN 2", "ESPN" to "ESPN2")
            .forEach { (a, b) -> assertEquals(false, loose(a) == loose(b), "$a / $b") }
        assertNull(loose("News TV"))
        assertNull(loose("The Movie Channel"))
    }

    @Test fun networksTakeOneOfTheirStations() {
        assertEquals("abc" to 0, station("ABC (WABC) New York, NY"))
        assertEquals("nbc" to 0, station("NBC East Stream", "9110 NBC East Stream", "9110"))
        assertEquals("abc" to 1, station("US - ABC 7 Detroit", "7.1 US - ABC 7 Detroit", "7.1"))
        assertEquals("fox" to 1, station("US - FOX News Detroit"))
        assertEquals("cw" to 2, station("KTLA", "The CW Television Network"))
        assertEquals("cbs" to 3, station("CBS Omaha"))
        assertEquals("fox" to 4, station("Fox Seattle"))
        listOf("Fox News Channel", "NBC Sports Boston", "ABC Localish", "UK - ABC", "PBS Kids", "Fox Business", "BBC News", "CBS Sports Network").forEach { assertNull(station(it), it) }
        assertEquals("cw", GuideGuess.network(LiveTvRepository.plainName("The CW")))
        assertEquals("abc", GuideGuess.network(LiveTvRepository.plainName("US| ABC HD")))
        assertNull(GuideGuess.network(LiveTvRepository.plainName("ABC 7 Detroit")))
    }
}
