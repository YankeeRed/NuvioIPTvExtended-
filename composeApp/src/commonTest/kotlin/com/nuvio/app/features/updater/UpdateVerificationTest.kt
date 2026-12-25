package com.nuvio.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateVerificationTest {
    @Test
    fun `a newer build than last time is a finished update`() {
        assertEquals(UpdateOutcome.Updated, updateOutcome(10, 11, installStarted = true))
        assertEquals(UpdateOutcome.Updated, updateOutcome(10, 11, installStarted = false))
    }

    @Test
    fun `the same build after starting an installation did not update`() {
        assertEquals(UpdateOutcome.NotInstalled, updateOutcome(10, 10, installStarted = true))
    }

    @Test
    fun `an ordinary start and a new install say nothing`() {
        assertEquals(UpdateOutcome.None, updateOutcome(10, 10, installStarted = false))
        assertEquals(UpdateOutcome.None, updateOutcome(null, 10, installStarted = false))
        assertEquals(UpdateOutcome.None, updateOutcome(11, 10, installStarted = false))
    }
}
