package com.nuvio.app.features.notifications

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlin.math.abs

class EpisodeReleaseNotificationWorker(
    appContext: android.content.Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        // The app is usually closed when an episode comes out, so nothing else has done this yet.
        EpisodeReleaseNotificationPlatform.initialize(applicationContext)
        if (!EpisodeReleaseNotificationPlatform.notificationsAuthorized()) {
            return Result.success()
        }

        val requestId = inputData.getString(EpisodeReleaseNotificationPlatform.workerRequestIdKey)
            ?: return Result.failure()
        if (EpisodeReleaseNotificationPlatform.wasShown(applicationContext, requestId)) return Result.success()
        val title = inputData.getString(EpisodeReleaseNotificationPlatform.workerTitleKey)
            ?: return Result.failure()
        val body = inputData.getString(EpisodeReleaseNotificationPlatform.workerBodyKey)
            ?: return Result.failure()
        val deepLink = inputData.getString(EpisodeReleaseNotificationPlatform.workerDeepLinkKey)
            ?: return Result.failure()
        val backdropUrl = inputData.getString(EpisodeReleaseNotificationPlatform.workerBackdropUrlKey)

        val request = EpisodeReleaseNotificationRequest(
            requestId = requestId,
            notificationTitle = title,
            notificationBody = body,
            releaseDateIso = "",
            deepLinkUrl = deepLink,
            backdropUrl = backdropUrl,
        )

        val notification = EpisodeReleaseNotificationPlatform.buildNotification(
            context = applicationContext,
            request = request,
        )

        NotificationManagerCompat.from(applicationContext)
            .notify(abs(requestId.hashCode()), notification)
        EpisodeReleaseNotificationPlatform.markShown(applicationContext, requestId)

        return Result.success()
    }
}
