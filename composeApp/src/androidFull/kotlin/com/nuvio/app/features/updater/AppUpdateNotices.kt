package com.nuvio.app.features.updater

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.core.deeplink.UPDATE_DEEP_LINK_URL
import com.nuvio.app.core.network.backgroundWorkWaitsForVpn
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.NoticeAlarms
import com.nuvio.app.features.notifications.UpdateCheckOutcome
import com.nuvio.app.features.settings.AppIconPlatform
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.update_done_text
import nuvio.composeapp.generated.resources.update_done_title
import nuvio.composeapp.generated.resources.update_notice_channel
import nuvio.composeapp.generated.resources.update_notice_text
import nuvio.composeapp.generated.resources.updates_title_available
import org.jetbrains.compose.resources.getString

/** Announces a new version of the app with a notification. */
internal object AppUpdateNotices {
    private const val WORK = "app_update_checks"
    private const val CHANNEL = "app_updates"
    private const val NOTIFICATION_ID = 7391
    private const val HOURS_BETWEEN = 3L
    private val checking = Mutex()

    fun schedule(context: Context, on: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!on || !AppFeaturePolicy.inAppUpdaterEnabled) {
            workManager.cancelUniqueWork(WORK)
            NoticeAlarms.set(context, NoticeAlarms.UPDATES, null)
            return
        }
        NoticeAlarms.set(context, NoticeAlarms.UPDATES, System.currentTimeMillis() + TimeUnit.HOURS.toMillis(HOURS_BETWEEN))
        workManager.enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(HOURS_BETWEEN, TimeUnit.HOURS)
                .setInitialDelay(HOURS_BETWEEN, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }

    fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    /** Remembers how it went, for the settings. */
    suspend fun checkInBackground(context: Context): UpdateCheckOutcome = checking.withLock {
        AndroidAppUpdaterPlatform.initialize(context)
        val outcome = if (backgroundWorkWaitsForVpn(context)) UpdateCheckOutcome.WaitingForVpn else check(context)
        AndroidAppUpdaterPlatform.saveCheck(outcome)
        outcome
    }

    /** Asks for the newest version and announces it once, unless it was skipped. */
    @SuppressLint("MissingPermission")
    suspend fun check(
        context: Context,
        fetchUpdate: suspend (UpdateChannel, Boolean) -> Result<AppUpdate> = AppUpdaterRepository::getLatestChannelUpdate,
    ): UpdateCheckOutcome {
        AndroidAppUpdaterPlatform.initialize(context)
        EpisodeReleaseNotificationPlatform.initialize(context)
        if (!AndroidAppUpdaterPlatform.updateNotices() || !EpisodeReleaseNotificationPlatform.notificationsAuthorized()) return UpdateCheckOutcome.NotAllowed
        val channel = UpdateChannel.fromStoredValue(AppUpdaterPlatform.getUpdateChannel()) ?: UpdateChannel.STABLE
        val answer = fetchUpdate(channel, false)
        val tag = answer.getOrNull()?.tag
            ?: return if (answer.exceptionOrNull() is NoChannelReleaseException) UpdateCheckOutcome.NothingNew else UpdateCheckOutcome.Failed
        if (tag == AndroidAppUpdaterPlatform.announcedTag() || tag == AppUpdaterPlatform.getIgnoredTag()) return UpdateCheckOutcome.NothingNew
        if (!VersionUtils.isRemoteNewer(tag, AppVersionConfig.VERSION_NAME, AppUpdaterPlatform.installedCode)) return UpdateCheckOutcome.NothingNew

        ensureChannel(context)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_DEEP_LINK_URL)).apply {
            component = AppIconPlatform.currentLauncherComponent(context)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        show(context, open, getString(Res.string.updates_title_available), getString(Res.string.update_notice_text, tag))
        AndroidAppUpdaterPlatform.saveAnnouncedTag(tag)
        return UpdateCheckOutcome.Announced
    }

    suspend fun sayUpdated(context: Context) {
        if (!EpisodeReleaseNotificationPlatform.notificationsAuthorized()) return
        ensureChannel(context)
        val open = Intent(Intent.ACTION_MAIN).apply {
            component = AppIconPlatform.currentLauncherComponent(context)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        show(context, open, getString(Res.string.update_done_title), getString(Res.string.update_done_text))
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, open: Intent, title: String, text: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.nuvio.app.R.drawable.ic_notification_small)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, NOTIFICATION_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private suspend fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(Res.string.update_notice_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
}

class AppUpdateCheckWorker(appContext: Context, parameters: WorkerParameters) : CoroutineWorker(appContext, parameters) {
    override suspend fun doWork(): Result {
        val failed = AppUpdateNotices.checkInBackground(applicationContext) == UpdateCheckOutcome.Failed
        // A moment without internet shouldn't cost hours.
        return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
    }
}
