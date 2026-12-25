package com.nuvio.app.features.p2p

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.p2p_consent_cancel
import nuvio.composeapp.generated.resources.p2p_vpn_blocked
import nuvio.composeapp.generated.resources.p2p_vpn_connecting
import nuvio.composeapp.generated.resources.p2p_vpn_continue
import nuvio.composeapp.generated.resources.p2p_vpn_continue_replacing
import nuvio.composeapp.generated.resources.p2p_vpn_off
import nuvio.composeapp.generated.resources.p2p_vpn_replaces_other
import nuvio.composeapp.generated.resources.p2p_vpn_replaces_title
import nuvio.composeapp.generated.resources.p2p_vpn_settings
import nuvio.composeapp.generated.resources.p2p_vpn_streams_only
import nuvio.composeapp.generated.resources.p2p_vpn_title
import org.jetbrains.compose.resources.stringResource

/** What a VPN does for torrent traffic right now. */
internal enum class P2pVpnCover { COVERED, OFF, STREAMS_ONLY, NOT_CONNECTED, REPLACES_OTHER_VPN, BLOCKED }

/** [P2pVpnCover.COVERED] where the app has no VPN of its own to turn on. */
internal expect fun p2pVpnCover(): P2pVpnCover

/** The same for a file about to download, which puts the whole app on the VPN; null without a VPN in the app. */
internal expect fun fileVpnCover(): P2pVpnCover?

@Composable
internal expect fun rememberOpenVpnSettings(): (() -> Unit)?

internal object P2pVpnWarning {
    private var continuedWith: P2pVpnCover? = null

    /**
     * Why to warn before a torrent starts, or null. A picked source always warns; one that starts by
     * itself (the next episode) doesn't ask again after "Continue anyway" while nothing changed.
     */
    fun reason(isAutoPlay: Boolean, cover: P2pVpnCover = p2pVpnCover()): P2pVpnCover? = when {
        cover == P2pVpnCover.COVERED -> {
            continuedWith = null
            null
        }
        isAutoPlay && continuedWith == cover -> null
        else -> cover
    }

    fun continued(cover: P2pVpnCover) {
        continuedWith = cover.takeIf { it != P2pVpnCover.COVERED }
    }
}

/** Continues by itself once a VPN covers torrents. */
@Composable
internal fun P2pVpnWarningDialog(reason: P2pVpnCover, onContinue: () -> Unit, onDismiss: () -> Unit) {
    var cover by remember { mutableStateOf(reason) }
    val proceed by rememberUpdatedState(onContinue)
    val openSettings = rememberOpenVpnSettings()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (cover != P2pVpnCover.COVERED) {
                delay(1_000)
                cover = withContext(Dispatchers.Default) { p2pVpnCover() }
            }
        }
    }
    LaunchedEffect(cover) {
        if (cover == P2pVpnCover.COVERED) proceed()
    }
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(
            if (cover == P2pVpnCover.REPLACES_OTHER_VPN) Res.string.p2p_vpn_replaces_title else Res.string.p2p_vpn_title,
        )) {
        Text(
            text = stringResource(
                when (cover) {
                    P2pVpnCover.STREAMS_ONLY -> Res.string.p2p_vpn_streams_only
                    P2pVpnCover.NOT_CONNECTED, P2pVpnCover.COVERED -> Res.string.p2p_vpn_connecting
                    P2pVpnCover.OFF -> Res.string.p2p_vpn_off
                    P2pVpnCover.REPLACES_OTHER_VPN -> Res.string.p2p_vpn_replaces_other
                    P2pVpnCover.BLOCKED -> Res.string.p2p_vpn_blocked
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.nuvio.colors.textSecondary,
        )
        DialogButtons {
            DialogButton(text = stringResource(Res.string.p2p_consent_cancel), onClick = onDismiss)
            if (cover != P2pVpnCover.BLOCKED) {
                DialogButton(
                    text = stringResource(
                        if (cover == P2pVpnCover.REPLACES_OTHER_VPN) Res.string.p2p_vpn_continue_replacing
                        else Res.string.p2p_vpn_continue,
                    ),
                    onClick = {
                        P2pVpnWarning.continued(cover)
                        onContinue()
                    },
                )
            }
            if (openSettings != null) {
                DialogButton(
                    text = stringResource(Res.string.p2p_vpn_settings),
                    onClick = openSettings,
                    style = DialogButtonStyle.Primary,
                )
            }
        }
    }
}
