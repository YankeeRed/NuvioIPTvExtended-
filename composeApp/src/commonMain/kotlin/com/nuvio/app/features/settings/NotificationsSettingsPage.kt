package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.features.updater.AppUpdaterPlatform
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsUiState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_notifications_episode_release_alerts
import nuvio.composeapp.generated.resources.settings_notifications_episode_release_alerts_description
import nuvio.composeapp.generated.resources.settings_notifications_permission_disabled
import nuvio.composeapp.generated.resources.settings_notifications_section_alerts
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.notificationsSettingsContent(
    isTablet: Boolean,
    uiState: EpisodeReleaseNotificationsUiState,
) {
    item {
        SettingsSection(
            title = stringResource(Res.string.settings_notifications_section_alerts),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_notifications_episode_release_alerts),
                    description = stringResource(Res.string.settings_notifications_episode_release_alerts_description),
                    checked = uiState.isEnabled,
                    enabled = !uiState.isLoading,
                    isTablet = isTablet,
                    onCheckedChange = EpisodeReleaseNotificationsRepository::setEnabled,
                )
                if (AppFeaturePolicy.inAppUpdaterEnabled && AppUpdaterPlatform.isSupported) {
                    SettingsGroupDivider(isTablet = isTablet)
                    UpdateNoticesSettingsRow(isTablet = isTablet)
                }
            }
            NotificationWarnings(uiState = uiState)
        }
    }
    item { NoticeHelpSection(isTablet = isTablet) }
}

@Composable
private fun NotificationWarnings(uiState: EpisodeReleaseNotificationsUiState) {
    val permissionWarning = stringResource(Res.string.settings_notifications_permission_disabled)
    val warnings = listOfNotNull(
        uiState.errorMessage,
        permissionWarning.takeUnless { uiState.permissionGranted },
    ).distinct()
    if (warnings.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = NuvioTokens.Radius.card, top = 12.dp, end = NuvioTokens.Radius.card),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        warnings.forEach { warning ->
            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
