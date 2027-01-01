package com.nuvio.vpn.android;

import android.content.Context;
import com.nuvio.vpn.core.ProtectionMode;
import java.io.IOException;

/** The VPN test for the app's own health page. */
public final class VpnHealth {
    private VpnHealth() { }

    /** Off the main thread, and up to a minute: what the test on the VPN page says, without any address. */
    public static String check(Context context) {
        Context app = context.getApplicationContext();
        ProtectionMode mode = ProtectionMode.OFF;
        try { mode = new AndroidVpnSettings(app).read().getMode(); } catch (IOException unreadable) { /* as if off */ }
        return VpnIpCheck.run(app, mode, VpnIpCheck.NETWORK).verdict.name();
    }
}
