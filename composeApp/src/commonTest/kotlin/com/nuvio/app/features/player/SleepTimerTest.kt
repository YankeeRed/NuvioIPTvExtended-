package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private val minute = 60_000L

    private fun TestScope.stopsOf(timer: SleepTimerState): List<Long> {
        val stops = mutableListOf<Long>()
        backgroundScope.launch { timer.stops.collect { stops += currentTime } }
        runCurrent()
        return stops
    }

    @Test
    fun `it stops once after the time picked`() = runTest {
        val timer = SleepTimerState(backgroundScope, { currentTime })
        val stops = stopsOf(timer)
        timer.set(SleepTimerChoice.After(15))
        assertEquals(16, timer.minutesLeft())
        advanceTimeBy(15 * minute - 1)
        assertEquals(emptyList(), stops)
        advanceTimeBy(60 * minute)
        assertEquals(listOf(15 * minute), stops)
        assertNull(timer.choice)
    }

    @Test
    fun `turning it off or picking another time replaces it`() = runTest {
        val timer = SleepTimerState(backgroundScope, { currentTime })
        val stops = stopsOf(timer)
        timer.set(SleepTimerChoice.After(15))
        advanceTimeBy(10 * minute)
        timer.set(SleepTimerChoice.After(30))
        advanceTimeBy(29 * minute)
        assertEquals(emptyList(), stops)
        timer.set(null)
        advanceTimeBy(60 * minute)
        assertEquals(emptyList(), stops)
        assertNull(timer.minutesLeft())
    }

    @Test
    fun `a phone that slept past the end does not stop what plays later`() = runTest {
        var slept = 0L
        val timer = SleepTimerState(backgroundScope, { currentTime + slept })
        val stops = stopsOf(timer)
        timer.set(SleepTimerChoice.After(15))
        advanceTimeBy(minute)
        slept = 600 * minute
        advanceTimeBy(minute)
        assertEquals(emptyList(), stops)
        assertNull(timer.choice)
    }

    @Test
    fun `at the end of an episode the next one does not start`() = runTest {
        val timer = SleepTimerState(backgroundScope, { currentTime })
        assertFalse(timer.blocksNextEpisode("1"))
        timer.set(SleepTimerChoice.EpisodeEnd)
        assertTrue(timer.blocksNextEpisode("1"))
        timer.onEnded("1")
        assertNull(timer.choice)
        assertTrue(timer.blocksNextEpisode("1"))
        // Going on by hand is a new evening.
        assertFalse(timer.blocksNextEpisode("2"))
        timer.set(null)
        assertFalse(timer.blocksNextEpisode("1"))
    }
}
