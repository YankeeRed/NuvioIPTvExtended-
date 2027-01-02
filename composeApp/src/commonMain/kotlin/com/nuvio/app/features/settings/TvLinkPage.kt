package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.tv.TvMode
import com.nuvio.app.tv.link.TvLinkHost
import com.nuvio.app.tv.link.TvLinkPhone
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Pairing the phone with the TV, from either side. */
internal fun LazyListScope.tvLinkContent(isTablet: Boolean) {
    item {
        val host by TvLinkHost.state.collectAsStateWithLifecycle()
        val colors = MaterialTheme.nuvio.colors
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SettingsGroup(isTablet = isTablet) {
                if (TvMode.on) {
                    LinkRow(stringResource(Res.string.tvlink_show_code), stringResource(Res.string.tvlink_show_code_text), isTablet) { TvLinkHost.showCode() }
                    SettingsGroupDivider(isTablet = isTablet)
                    LinkRow(stringResource(Res.string.tvlink_setup_row), stringResource(Res.string.tvlink_setup_row_text), isTablet) { TvLinkPhone.open() }
                } else {
                    LinkRow(stringResource(Res.string.tvlink_remote_row), stringResource(Res.string.tvlink_remote_row_text), isTablet) { TvLinkPhone.open() }
                    SettingsGroupDivider(isTablet = isTablet)
                    LinkRow(stringResource(Res.string.tvlink_setup_row), stringResource(Res.string.tvlink_setup_row_text), isTablet) { TvLinkPhone.open() }
                }
            }
            if (TvMode.on && host.friends.isNotEmpty()) SettingsSection(title = stringResource(Res.string.tvlink_phones), isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    host.friends.forEachIndexed { i, phone ->
                        if (i > 0) SettingsGroupDivider(isTablet = isTablet)
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(phone.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                Text(
                                    stringResource(if (phone.id in host.connected) Res.string.tvlink_phone_on else Res.string.tvlink_phone_off),
                                    style = MaterialTheme.typography.bodySmall, color = colors.textMuted,
                                )
                            }
                            TextButton(onClick = { TvLinkHost.forget(phone.id) }) { Text(stringResource(Res.string.tvlink_forget)) }
                        }
                    }
                }
            }
            Text(stringResource(Res.string.tvlink_page_note), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
    }
}

@Composable
private fun LinkRow(title: String, text: String, isTablet: Boolean, onClick: () -> Unit) =
    SettingsNavigationRow(title = title, description = text, isTablet = isTablet, onClick = onClick)
