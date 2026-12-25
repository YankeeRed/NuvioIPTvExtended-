package com.nuvio.app.features.updater

import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.core.ui.NuvioToastController
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.updates_verified_failed
import nuvio.composeapp.generated.resources.updates_verified_installed
import org.jetbrains.compose.resources.getString

internal enum class UpdateOutcome { None, Updated, NotInstalled }

/**
 * What happened since the app last ran. [lastRunCode] is the build that ran then (null when unknown)
 * and [installStarted] says an update from inside the app was handed to Android's installer.
 */
internal fun updateOutcome(lastRunCode: Int?, currentCode: Int, installStarted: Boolean): UpdateOutcome = when {
    lastRunCode == null || currentCode <= 0 -> UpdateOutcome.None
    currentCode > lastRunCode -> UpdateOutcome.Updated
    currentCode == lastRunCode && installStarted -> UpdateOutcome.NotInstalled
    else -> UpdateOutcome.None
}

/** On the first start after an update, says which version is really installed, or that it didn't install. */
internal object UpdateVerification {
    private var checked = false

    suspend fun check() {
        if (checked || !AppUpdaterPlatform.isSupported) return
        checked = true
        val current = AppUpdaterPlatform.installedCode
        val outcome = updateOutcome(AppUpdaterPlatform.lastRunCode(), current, AppUpdaterPlatform.installStarted())
        AppUpdaterPlatform.saveRun(current)
        when (outcome) {
            UpdateOutcome.Updated ->
                NuvioToastController.show(getString(Res.string.updates_verified_installed, AppVersionConfig.VERSION_NAME, current))
            UpdateOutcome.NotInstalled ->
                NuvioToastController.show(getString(Res.string.updates_verified_failed, AppVersionConfig.VERSION_NAME))
            UpdateOutcome.None -> Unit
        }
    }
}
