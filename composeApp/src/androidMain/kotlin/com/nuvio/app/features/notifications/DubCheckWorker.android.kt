package com.nuvio.app.features.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.vpn.android.VpnPlaybackProtection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Looks for new English dubs while the app is closed. */
class DubCheckWorker(appContext: Context, workerParameters: WorkerParameters) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        EpisodeReleaseNotificationPlatform.initialize(applicationContext)
        if (!EpisodeReleaseNotificationPlatform.notificationsAuthorized()) return Result.success()
        val profile = ProfileStorage.savedActiveProfileForBackground(applicationContext)
        // With a VPN chosen, nothing asks for sources until the app is open and has connected it.
        val vpn = withContext(Dispatchers.IO) {
            runCatching {
                VpnPlaybackProtection.initializeActiveUserProfile(profile)
                VpnPlaybackProtection.isOn()
            }.getOrDefault(true)
        }
        if (vpn) return Result.success()
        LiveTvFiles.initialize(applicationContext)
        DubAlerts.check(profile)
        return Result.success()
    }
}
