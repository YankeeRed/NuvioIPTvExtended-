package com.nuvio.app.features.downloads

import android.content.Context
import android.os.StatFs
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
import com.nuvio.app.features.plugins.PluginRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Lets Smart downloads look for the next episodes a few times a day while the app is closed. */
class SmartDownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (backgroundWorkWaitsForVpn(applicationContext)) return Result.success()
        // The repositories belong to the main thread; what is slow in them moves itself off it.
        withContext(Dispatchers.Main) {
            // On screen, Home looks for episodes itself.
            if (AppForegroundMonitor.events().first() == AppVisibility.Foreground) return@withContext
            AppStorages.initializeForBackground(applicationContext)
            installSmartDownloadRules(applicationContext)
            DownloadsRepository.ensureLoaded()
            if (!DownloadsRepository.smartSettings.value.worksInBackground) return@withContext
            coroutineScope {
                val search = launch {
                    withTimeoutOrNull(TIME_LIMIT_MS) {
                        loadRepositories()
                        SmartDownloads.runInBackground()
                    }
                }
                val opened = launch {
                    AppForegroundMonitor.events().first { it == AppVisibility.Foreground }
                    search.cancel()
                }
                search.join()
                opened.cancel()
            }
        }
        return Result.success()
    }

    private suspend fun loadRepositories() {
        if (ProfileRepository.state.value.profiles.isEmpty()) ProfileRepository.loadCachedProfiles()
        AddonRepository.initialize()
        PluginRepository.initialize()
        WatchedRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
        withTimeoutOrNull(ADDONS_TIMEOUT_MS) { AddonRepository.awaitManifestsLoaded() }
    }

    companion object {
        private const val WORK = "smart_downloads"
        private const val HOURS_BETWEEN = 6L
        /** Android stops ordinary work after ten minutes. */
        private const val TIME_LIMIT_MS = 8 * 60_000L
        private const val ADDONS_TIMEOUT_MS = 30_000L
        private var following = false

        /** Keeps the schedule in step with the settings. */
        fun followSettings(context: Context) {
            if (following) return
            following = true
            MainScope().launch {
                DownloadsRepository.ensureLoaded()
                DownloadsRepository.smartSettings.map { it.worksInBackground to it.mobileData }.distinctUntilChanged()
                    .collect { (on, mobileData) -> schedule(context, on, mobileData) }
            }
        }

        internal fun schedule(context: Context, on: Boolean, mobileData: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!on) {
                workManager.cancelUniqueWork(WORK)
                return
            }
            workManager.enqueueUniquePeriodicWork(
                WORK,
                // Keeps its place in time; only what it needs changes.
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<SmartDownloadWorker>(HOURS_BETWEEN, TimeUnit.HOURS)
                    .setInitialDelay(HOURS_BETWEEN, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED)
                            .setRequiresBatteryNotLow(true)
                            .setRequiresStorageNotLow(true)
                            .build(),
                    )
                    .build(),
            )
        }
    }
}

internal fun installSmartDownloadRules(app: Context) {
    DownloadRules.load(app)
    SmartDownloads.networkAllowed = { mobileData ->
        if (mobileData) DownloadRules.isOnline(app) && DownloadRules.networkAllowed(app) else DownloadRules.isUnmetered(app)
    }
    SmartDownloads.freeBytes = { runCatching { StatFs(app.filesDir.path).availableBytes }.getOrNull() }
}
