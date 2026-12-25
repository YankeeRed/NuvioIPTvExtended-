package com.nuvio.app.core.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.vpn_offline_body
import nuvio.composeapp.generated.resources.vpn_offline_retry
import nuvio.composeapp.generated.resources.vpn_offline_title
import nuvio.composeapp.generated.resources.vpn_offline_turn_off
import org.jetbrains.compose.resources.stringResource

/** The VPN kill switch is keeping the app offline. */
internal expect fun vpnKeepsAppOffline(): Boolean

/** Why the VPN doesn't work, when it is known. */
internal expect fun vpnOfflineReason(): String?

internal expect fun retryVpnNow()

internal expect fun turnVpnOff()

/** Seconds in a row before the notice shows: a normal connection takes a few. */
private const val NoticeAfterSeconds = 8

/** Says why nothing loads while the kill switch holds the app offline. */
@Composable
internal fun VpnOfflineNotice(modifier: Modifier = Modifier) {
    var offline by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var seconds = 0
            while (true) {
                seconds = if (vpnKeepsAppOffline()) seconds + 1 else 0
                offline = seconds >= NoticeAfterSeconds
                delay(1_000)
            }
        }
    }
    if (!offline) return
    Column(
        modifier = modifier
            .padding(16.dp)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .background(MaterialTheme.nuvio.colors.surface, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.vpn_offline_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.nuvio.colors.textPrimary,
        )
        Text(
            text = vpnOfflineReason() ?: stringResource(Res.string.vpn_offline_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.nuvio.colors.textSecondary,
        )
        Row(modifier = Modifier.align(Alignment.End)) {
            TextButton(onClick = ::turnVpnOff) { Text(stringResource(Res.string.vpn_offline_turn_off)) }
            TextButton(onClick = ::retryVpnNow) { Text(stringResource(Res.string.vpn_offline_retry)) }
        }
    }
}
