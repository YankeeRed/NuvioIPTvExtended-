package com.nuvio.app.features.livetv.media

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.nuvio.app.R
import com.nuvio.app.features.downloads.ActiveDownloadsRow
import com.nuvio.app.features.downloads.DownloadRules
import com.nuvio.app.features.downloads.MediaDownloads
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsSwitchRow

/** Settings › Downloads › When: Only on Wi-Fi, Keep going with the app closed (every kind of download). */
internal fun installDownloadRows(app: Context) {
    com.nuvio.app.features.downloads.installSmartDownloadRules(app)
    com.nuvio.app.features.streams.quality.ConnectionQuality.onMobileData = com.nuvio.app.features.datause.DataUsePlatform::onMobile
    com.nuvio.app.features.health.HealthChecks.vpn = { com.nuvio.vpn.android.VpnHealth.check(app) }
    com.nuvio.app.features.downloads.SmartDownloadWorker.followSettings(app)
    com.nuvio.app.features.torrentsearch.TorboxReadyWorker.install(app)
    com.nuvio.app.features.home.SagaAskingWorker.install(app)
    MediaDownloads.whenRows = { isTablet ->
        val wifi by DownloadRules.wifiOnly.collectAsState()
        val keep by DownloadRules.keepGoing.collectAsState()
        val activeLimit by DownloadRules.activeLimit.collectAsState()
        ActiveDownloadsRow(limit = activeLimit, isTablet = isTablet, onChange = { DownloadRules.setActiveLimit(app, it) })
        SettingsGroupDivider(isTablet = isTablet)
        SettingsSwitchRow(
            title = stringResource(R.string.dl_wifi),
            description = stringResource(R.string.dl_wifi_desc),
            checked = wifi,
            isTablet = isTablet,
            onCheckedChange = { DownloadRules.setWifiOnly(app, it) },
        )
        SettingsGroupDivider(isTablet = isTablet)
        SettingsSwitchRow(
            title = stringResource(R.string.dl_keep),
            description = stringResource(R.string.dl_keep_desc),
            checked = keep,
            isTablet = isTablet,
            onCheckedChange = { DownloadRules.setKeepGoing(app, it) },
        )
    }
}
