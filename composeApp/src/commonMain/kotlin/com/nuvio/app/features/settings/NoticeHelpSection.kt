package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nuvio.app.core.time.EpisodeReleaseDatePlatform
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.notifications.BackgroundNotices
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.UpdateCheck
import com.nuvio.app.features.notifications.UpdateCheckOutcome
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Why notifications may not come on this phone, what to do about it, and a way to try. */
@Composable
internal fun NoticeHelpSection(isTablet: Boolean) {
    val test = BackgroundNotices.test ?: return
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(true) }
    var free by remember { mutableStateOf(BackgroundNotices.runsFreely?.invoke() != false) }
    var check by remember { mutableStateOf(BackgroundNotices.lastUpdateCheck?.invoke()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Again after coming back from the phone's own settings.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            allowed = EpisodeReleaseNotificationPlatform.notificationsAuthorized()
            free = BackgroundNotices.runsFreely?.invoke() != false
            check = BackgroundNotices.lastUpdateCheck?.invoke()
        }
    }
    SettingsSection(title = stringResource(Res.string.notice_section), isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            if (!allowed) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.notice_allow),
                    description = stringResource(Res.string.notice_allow_desc),
                    isTablet = isTablet,
                    onClick = {
                        scope.launch {
                            allowed = EpisodeReleaseNotificationPlatform.requestAuthorization()
                            // After two refusals Android doesn't ask any more.
                            if (!allowed) BackgroundNotices.openPhoneSettings?.invoke()
                        }
                    },
                )
                SettingsGroupDivider(isTablet = isTablet)
            }
            SettingsNavigationRow(
                title = stringResource(Res.string.notice_battery),
                description = stringResource(if (free) Res.string.notice_battery_on else Res.string.notice_battery_off),
                isTablet = isTablet,
                onClick = { (if (free) BackgroundNotices.openPhoneSettings else BackgroundNotices.askToRunFreely)?.invoke() },
            )
            SettingsGroupDivider(isTablet = isTablet)
            SettingsNavigationRow(
                title = stringResource(Res.string.notice_phone),
                description = stringResource(Res.string.notice_phone_desc),
                isTablet = isTablet,
                onClick = { BackgroundNotices.openPhoneSettings?.invoke() },
            )
            SettingsGroupDivider(isTablet = isTablet)
            SettingsNavigationRow(
                title = stringResource(Res.string.notice_test),
                description = stringResource(Res.string.notice_test_desc, BackgroundNotices.TEST_MINUTES),
                isTablet = isTablet,
                onClick = {
                    scope.launch {
                        val sent = test()
                        allowed = sent
                        NuvioToastController.show(
                            if (sent) getString(Res.string.notice_test_sent, BackgroundNotices.TEST_MINUTES) else getString(Res.string.update_notice_not_allowed),
                        )
                    }
                },
            )
            if (BackgroundNotices.lastUpdateCheck != null) {
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.notice_check),
                    description = checkText(check),
                    enabled = false,
                    isTablet = isTablet,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
private fun checkText(check: UpdateCheck?): String {
    if (check == null) return stringResource(Res.string.notice_check_never)
    val minutes = ((EpisodeReleaseDatePlatform.nowEpochMs() - check.atMs) / 60_000L).coerceAtLeast(0L).toInt()
    val ago = if (minutes < 60) stringResource(Res.string.notice_minutes_ago, minutes) else stringResource(Res.string.notice_hours_ago, minutes / 60)
    return stringResource(
        when (check.outcome) {
            UpdateCheckOutcome.Announced -> Res.string.notice_check_new
            UpdateCheckOutcome.NothingNew -> Res.string.notice_check_none
            UpdateCheckOutcome.Failed -> Res.string.notice_check_failed
            UpdateCheckOutcome.WaitingForVpn -> Res.string.notice_check_vpn
            UpdateCheckOutcome.NotAllowed -> Res.string.notice_check_denied
        },
        ago,
    )
}
