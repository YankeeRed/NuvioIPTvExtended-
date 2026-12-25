package com.nuvio.app.core.network

import com.nuvio.vpn.android.VpnPlaybackProtection

internal actual fun vpnKeepsAppOffline(): Boolean = VpnPlaybackProtection.keepsAppOffline()

internal actual fun vpnOfflineReason(): String? = VpnPlaybackProtection.offlineReason()

internal actual fun retryVpnNow() = VpnPlaybackProtection.retryNow()

internal actual fun turnVpnOff() = VpnPlaybackProtection.turnOff()
