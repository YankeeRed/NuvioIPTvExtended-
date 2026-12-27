package com.nuvio.app.features.torrentsearch

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nuvio.app.AppStorages
import com.nuvio.app.core.network.backgroundWorkWaitsForVpn
import com.nuvio.app.core.sync.AppForegroundMonitor
import com.nuvio.app.core.sync.AppVisibility
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.downloads.installSmartDownloadRules
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.profiles.ProfileRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Asks TorBox about added torrents while the app is closed. It only exists while something is being fetched. */
class TorboxReadyWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (backgroundWorkWaitsForVpn(applicationContext)) return Result.success()
        // The repositories belong to the main thread; the requests move themselves off it.
        withContext(Dispatchers.Main) {
            // On screen, the app asks itself.
            if (AppForegroundMonitor.events().first() == AppVisibility.Foreground) return@withContext
            AppStorages.initializeForBackground(applicationContext)
            EpisodeReleaseNotificationPlatform.initialize(applicationContext)
            install(applicationContext)
            if (ProfileRepository.state.value.profiles.isEmpty()) ProfileRepository.loadCachedProfiles()
            TorboxReady.ensureLoaded()
            if (TorboxReady.pending.value.any { it.season != null }) {
                // A season may be ready to be saved: that takes the download rules, and its episodes' names.
                installSmartDownloadRules(applicationContext)
                AddonRepository.initialize()
                withTimeoutOrNull(ADDONS_TIMEOUT_MS) { AddonRepository.awaitManifestsLoaded() }
            }
            if (TorboxReady.pending.value.isEmpty()) schedule(applicationContext, false) else TorboxReady.check()
        }
        return Result.success()
    }

    companion object {
        private const val WORK = "torbox_ready"
        /** The shortest time Android allows. */
        private const val MINUTES_BETWEEN = 15L
        private const val ADDONS_TIMEOUT_MS = 30_000L

        fun install(context: Context) {
            val app = context.applicationContext
            TorboxReady.checkInBackground = { on -> schedule(app, on) }
        }

        internal fun schedule(context: Context, on: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!on) {
                workManager.cancelUniqueWork(WORK)
                return
            }
            workManager.enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TorboxReadyWorker>(MINUTES_BETWEEN, TimeUnit.MINUTES)
                    .setInitialDelay(MINUTES_BETWEEN, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}
