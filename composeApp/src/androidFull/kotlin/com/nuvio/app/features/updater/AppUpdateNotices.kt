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
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.app.features.settings.AppIconPlatform
import com.nuvio.vpn.android.VpnHomeBypass
import com.nuvio.vpn.android.VpnPlaybackProtection
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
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

    fun schedule(context: Context, on: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!on || !AppFeaturePolicy.inAppUpdaterEnabled) {
            workManager.cancelUniqueWork(WORK)
            return
        }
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

    /** Asks for the newest version and announces it once, unless it was skipped. */
    @SuppressLint("MissingPermission")
    suspend fun check(
        context: Context,
        fetchUpdate: suspend (UpdateChannel, Boolean) -> Result<AppUpdate> = AppUpdaterRepository::getLatestChannelUpdate,
    ) {
        AndroidAppUpdaterPlatform.initialize(context)
        EpisodeReleaseNotificationPlatform.initialize(context)
        if (!AndroidAppUpdaterPlatform.updateNotices() || !EpisodeReleaseNotificationPlatform.notificationsAuthorized()) return
        val channel = UpdateChannel.fromStoredValue(AppUpdaterPlatform.getUpdateChannel()) ?: UpdateChannel.STABLE
        val tag = fetchUpdate(channel, false).getOrNull()?.tag ?: return
        if (tag == AndroidAppUpdaterPlatform.announcedTag() || tag == AppUpdaterPlatform.getIgnoredTag()) return
        if (!VersionUtils.isRemoteNewer(tag, AppVersionConfig.VERSION_NAME, AppUpdaterPlatform.installedCode)) return

        ensureChannel(context)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_DEEP_LINK_URL)).apply {
            component = AppIconPlatform.currentLauncherComponent(context)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val text = getString(Res.string.update_notice_text, tag)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.nuvio.app.R.drawable.ic_notification_small)
            .setContentTitle(getString(Res.string.updates_title_available))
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
        AndroidAppUpdaterPlatform.saveAnnouncedTag(tag)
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
        // With the whole app on its VPN, nothing goes out before the VPN is connected.
        val waitsForVpn = withContext(Dispatchers.IO) {
            runCatching {
                VpnPlaybackProtection.initializeActiveUserProfile(ProfileStorage.savedActiveProfileForBackground(applicationContext))
                VpnHomeBypass.fullAppOn(applicationContext) &&
                    VpnPlaybackProtection.peerCover() != VpnPlaybackProtection.PeerCover.COVERED
            }.getOrDefault(true)
        }
        if (!waitsForVpn) AppUpdateNotices.check(applicationContext)
        return Result.success()
    }
}
