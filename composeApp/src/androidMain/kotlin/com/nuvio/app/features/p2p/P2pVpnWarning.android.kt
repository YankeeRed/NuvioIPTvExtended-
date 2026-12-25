package com.nuvio.app.features.p2p

import androidx.compose.runtime.Composable
import com.nuvio.app.features.settings.rememberOpenVpnProfiles
import com.nuvio.vpn.android.VpnPlaybackProtection
import com.nuvio.vpn.android.VpnPlaybackProtection.PeerCover

internal actual fun p2pVpnCover(): P2pVpnCover = when (VpnPlaybackProtection.peerCover()) {
    PeerCover.COVERED -> P2pVpnCover.COVERED
    PeerCover.OFF -> P2pVpnCover.OFF
    PeerCover.STREAMS_ONLY -> P2pVpnCover.STREAMS_ONLY
    PeerCover.NOT_CONNECTED -> P2pVpnCover.NOT_CONNECTED
}

@Composable
internal actual fun rememberOpenVpnSettings(): (() -> Unit)? = rememberOpenVpnProfiles()
