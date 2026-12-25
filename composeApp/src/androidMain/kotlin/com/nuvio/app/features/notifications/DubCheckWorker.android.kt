package com.nuvio.app.features.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nuvio.app.core.network.backgroundWorkWaitsForVpn
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.profiles.ProfileStorage

/** Looks for new English dubs while the app is closed. */
class DubCheckWorker(appContext: Context, workerParameters: WorkerParameters) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        EpisodeReleaseNotificationPlatform.initialize(applicationContext)
        if (!EpisodeReleaseNotificationPlatform.notificationsAuthorized()) return Result.success()
        val profile = ProfileStorage.savedActiveProfileForBackground(applicationContext)
        if (backgroundWorkWaitsForVpn(applicationContext)) return Result.success()
        LiveTvFiles.initialize(applicationContext)
        DubAlerts.check(profile)
        return Result.success()
    }
}
