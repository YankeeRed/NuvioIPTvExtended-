package com.nuvio.app.features.p2p

import androidx.compose.runtime.Composable

internal actual fun p2pVpnCover(): P2pVpnCover = P2pVpnCover.COVERED

internal actual fun fileVpnCover(): P2pVpnCover? = null

@Composable
internal actual fun rememberOpenVpnSettings(): (() -> Unit)? = null
