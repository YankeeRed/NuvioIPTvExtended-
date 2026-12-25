package com.nuvio.app.features.p2p

import androidx.compose.runtime.Composable
import com.nuvio.app.features.settings.rememberOpenVpnProfiles
import com.nuvio.vpn.android.VpnPlaybackProtection
import com.nuvio.vpn.android.VpnPlaybackProtection.PeerCover

internal actual fun p2pVpnCover(): P2pVpnCover = VpnPlaybackProtection.beforeTorrentCover().shared()

internal actual fun fileVpnCover(): P2pVpnCover? = com.nuvio.vpn.android.VpnSafety.beforeFileCover().shared()

private fun PeerCover.shared(): P2pVpnCover = when (this) {
    PeerCover.COVERED -> P2pVpnCover.COVERED
    PeerCover.OFF -> P2pVpnCover.OFF
    PeerCover.STREAMS_ONLY -> P2pVpnCover.STREAMS_ONLY
    PeerCover.NOT_CONNECTED -> P2pVpnCover.NOT_CONNECTED
    PeerCover.REPLACES_OTHER_VPN -> P2pVpnCover.REPLACES_OTHER_VPN
    PeerCover.BLOCKED -> P2pVpnCover.BLOCKED
}

@Composable
internal actual fun rememberOpenVpnSettings(): (() -> Unit)? = rememberOpenVpnProfiles()
