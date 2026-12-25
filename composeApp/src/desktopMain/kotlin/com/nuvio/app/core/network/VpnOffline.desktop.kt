package com.nuvio.app.core.network

internal actual fun vpnKeepsAppOffline(): Boolean = false

internal actual fun vpnOfflineReason(): String? = null

internal actual fun retryVpnNow() = Unit

internal actual fun turnVpnOff() = Unit
