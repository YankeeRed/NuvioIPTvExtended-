package com.nuvio.vpn.android

import android.content.Context
import com.nuvio.vpn.core.VpnPreferences

/** Lets a test outside this package reach a local server with no VPN set up. */
internal fun useDirectNetworkForTest(context: Context) {
    VpnPlaybackProtection.initialize(context)
    VpnPlaybackProtection.setActiveUserProfile(1)
    AndroidVpnSettings(context).save(VpnPreferences.defaults())
}
