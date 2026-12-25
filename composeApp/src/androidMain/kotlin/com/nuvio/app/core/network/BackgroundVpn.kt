package com.nuvio.app.core.network

import android.content.Context
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.vpn.android.VpnHomeBypass
import com.nuvio.vpn.android.VpnPlaybackProtection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Whether work done while the app is closed has to wait: with the whole app on its VPN, nothing goes
 * out before the VPN is connected. The streams modes only cover playback, so lookups go ahead.
 */
internal suspend fun backgroundWorkWaitsForVpn(context: Context): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        VpnPlaybackProtection.initializeActiveUserProfile(ProfileStorage.savedActiveProfileForBackground(context))
        VpnHomeBypass.fullAppOn(context) &&
            VpnPlaybackProtection.peerCover() != VpnPlaybackProtection.PeerCover.COVERED
    }.getOrDefault(true)
}
