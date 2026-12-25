package com.nuvio.app.features.p2p

import androidx.compose.runtime.Composable

internal actual fun p2pVpnCover(): P2pVpnCover = P2pVpnCover.COVERED

@Composable
internal actual fun rememberOpenVpnSettings(): (() -> Unit)? = null
