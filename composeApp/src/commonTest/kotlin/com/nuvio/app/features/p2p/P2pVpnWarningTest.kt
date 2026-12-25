package com.nuvio.app.features.p2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class P2pVpnWarningTest {
    @Test
    fun aPickedTorrentWarnsUnlessCovered() {
        assertNull(P2pVpnWarning.reason(isAutoPlay = false, P2pVpnCover.COVERED))
        for (cover in listOf(P2pVpnCover.OFF, P2pVpnCover.STREAMS_ONLY, P2pVpnCover.NOT_CONNECTED)) {
            P2pVpnWarning.continued(cover)
            assertEquals(cover, P2pVpnWarning.reason(isAutoPlay = false, cover))
        }
    }

    @Test
    fun theNextEpisodeOnlyAsksAgainWhenTheVpnChanged() {
        P2pVpnWarning.continued(P2pVpnCover.OFF)
        assertNull(P2pVpnWarning.reason(isAutoPlay = true, P2pVpnCover.OFF))
        assertEquals(P2pVpnCover.NOT_CONNECTED, P2pVpnWarning.reason(isAutoPlay = true, P2pVpnCover.NOT_CONNECTED))
        P2pVpnWarning.reason(isAutoPlay = true, P2pVpnCover.COVERED)
        assertEquals(P2pVpnCover.OFF, P2pVpnWarning.reason(isAutoPlay = true, P2pVpnCover.OFF))
    }
}
