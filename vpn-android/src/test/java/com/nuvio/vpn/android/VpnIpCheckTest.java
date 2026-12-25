package com.nuvio.vpn.android;

import static org.junit.Assert.*;

import com.nuvio.vpn.core.ProtectionMode;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class VpnIpCheckTest {
    private static final VpnIpCheck.Seen HOME = VpnIpCheck.parse("203.0.113.7");
    private static final VpnIpCheck.Seen AWAY = VpnIpCheck.parse("fl=1\nip=198.51.100.9\nts=1\nloc=NL\n");

    @Test public void onlyAFullAppOrOtherVpnCoversTorrents() {
        VpnConnectionService.Snapshot idle = new VpnConnectionService.Snapshot(VpnConnectionService.Phase.IDLE, 0, 0);
        assertEquals(VpnPlaybackProtection.PeerCover.OFF, VpnPlaybackProtection.peerCover(ProtectionMode.OFF, false, idle, false));
        assertEquals(VpnPlaybackProtection.PeerCover.STREAMS_ONLY, VpnPlaybackProtection.peerCover(ProtectionMode.HTTP_HTTPS, true, idle, false));
        assertEquals(VpnPlaybackProtection.PeerCover.NOT_CONNECTED, VpnPlaybackProtection.peerCover(ProtectionMode.APP_WIDE, false, idle, false));
        assertEquals(VpnPlaybackProtection.PeerCover.COVERED, VpnPlaybackProtection.peerCover(ProtectionMode.OFF, false, idle, true));
    }

    @Test public void readsBothKindsOfAnswer() {
        assertEquals("203.0.113.7", HOME.ip.getHostAddress());
        assertNull(HOME.country);
        assertEquals("198.51.100.9", AWAY.ip.getHostAddress());
        assertEquals("NL", AWAY.country);
        assertNull(VpnIpCheck.parse("ip=198.51.100.9\nloc=XX").country);
        assertNull(VpnIpCheck.parse("<html>sign in to this network</html>"));
        assertNull(VpnIpCheck.parse(""));
    }

    @Test public void onlyADifferentAddressCountsAsProtected() {
        assertEquals(VpnIpCheck.Verdict.PROTECTED, VpnIpCheck.verdict(ProtectionMode.APP_WIDE, HOME, AWAY, true));
        assertEquals(VpnIpCheck.Verdict.SAME_ADDRESS, VpnIpCheck.verdict(ProtectionMode.APP_WIDE, HOME, HOME, true));
        assertEquals(VpnIpCheck.Verdict.NO_CONNECTION, VpnIpCheck.verdict(ProtectionMode.HTTP_ONLY, HOME, null, false));
        assertEquals(VpnIpCheck.Verdict.OFF, VpnIpCheck.verdict(ProtectionMode.OFF, HOME, null, false));
    }

    @Test public void addressesThatCannotBeComparedProveNothing() {
        assertEquals(VpnIpCheck.Verdict.NOT_COMPARED, VpnIpCheck.verdict(ProtectionMode.APP_WIDE, HOME, null, true));
        assertEquals(VpnIpCheck.Verdict.NOT_COMPARED, VpnIpCheck.verdict(ProtectionMode.HTTP_HTTPS, null, AWAY, true));
        assertEquals(VpnIpCheck.Verdict.NOT_COMPARED, VpnIpCheck.verdict(ProtectionMode.HTTP_HTTPS,
                VpnIpCheck.parse("ip=2001:db8::7\nloc=US"), AWAY, true));
    }
}
