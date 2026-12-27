package com.nuvio.app.features.tracking

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrivateViewingTest {
    @Test
    fun isPerProfileAndOffAtFirst() {
        assertFalse(PrivateViewing.isOn(41))
        PrivateViewing.set(true, 41)
        assertTrue(PrivateViewing.isOn(41))
        assertFalse(PrivateViewing.isOn(42))
        PrivateViewing.removeProfile(41)
        assertFalse(PrivateViewing.isOn(41))
    }
}
