package com.nuvio.app.features.updater

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.notifications.BackgroundNotices
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.UpdateCheck
import com.nuvio.app.features.notifications.UpdateCheckOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.update_closes_app
import nuvio.composeapp.generated.resources.updates_checksum_mismatch
import nuvio.composeapp.generated.resources.updates_download_failed_http
import nuvio.composeapp.generated.resources.updates_downloaded_file_missing
import nuvio.composeapp.generated.resources.updates_empty_download_body
import nuvio.composeapp.generated.resources.updates_install_failed
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.compose.resources.getString
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object AndroidAppUpdaterPlatform {
    private const val preferencesName = "nuvio_updater"
    private const val ignoredTagKey = "ignored_release_tag"
    private const val updateChannelKey = "update_channel"
    // Never copied by setup sync. A restored channel cannot enroll a new phone.
    private const val betaConfirmedKey = "beta_test_builds_confirmed"

    private const val lastRunCodeKey = "last_run_code"
    private const val updateNoticesKey = "update_notices"
    private const val announcedTagKey = "announced_release_tag"
    private const val askedKey = "asked_to_notify"
    private const val lastCheckKey = "last_background_check_ms"
    private const val lastOutcomeKey = "last_background_check_outcome"
    private const val installStartedKey = "install_started"
    private const val sayUpdatedKey = "say_updated"
    private val installing = AtomicBoolean(false)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        BackgroundNotices.lastUpdateCheck = ::lastCheck
    }

    /** The app shows a new version by itself now, and looks for the next one while it is closed. */
    fun onAppOpened() {
        val context = appContext ?: return
        runCatching {
            AppUpdateNotices.dismiss(context)
            planChecks()
        }
        askOnceToNotify()
    }

    /** The new version is in. Installed this way, Android offers no button to open it, so a notification does. */
    suspend fun onReplaced() {
        val context = appContext ?: return
        if (!preferences().getBoolean(sayUpdatedKey, false)) return
        preferences().edit().remove(sayUpdatedKey).commit()
        runCatching { AppUpdateNotices.sayUpdated(context) }
    }

    fun planChecks() {
        val context = appContext ?: return
        runCatching { AppUpdateNotices.schedule(context, updateNotices() && !isDebugBuild()) }
    }

    suspend fun checkInBackground() {
        AppUpdateNotices.checkInBackground(appContext ?: return)
    }

    /** Notices are on from the start, but Android shows none before somebody allowed them. */
    private fun askOnceToNotify() {
        if (!AppFeaturePolicy.inAppUpdaterEnabled || !updateNotices() || isDebugBuild() || preferences().getBoolean(askedKey, false)) return
        MainScope().launch {
            // The app is still opening.
            delay(8_000)
            if (!EpisodeReleaseNotificationPlatform.notificationsAuthorized()) EpisodeReleaseNotificationPlatform.requestAuthorization()
            preferences().edit().putBoolean(askedKey, true).apply()
        }
    }

    internal fun lastCheck(): UpdateCheck? {
        val prefs = preferences()
        val outcome = UpdateCheckOutcome.entries.firstOrNull { it.name == prefs.getString(lastOutcomeKey, null) } ?: return null
        return UpdateCheck(prefs.getLong(lastCheckKey, 0L), outcome)
    }

    internal fun saveCheck(outcome: UpdateCheckOutcome) {
        preferences().edit().putLong(lastCheckKey, System.currentTimeMillis()).putString(lastOutcomeKey, outcome.name).apply()
    }

    internal fun updateNotices(): Boolean = preferences().getBoolean(updateNoticesKey, true)

    internal fun setUpdateNotices(on: Boolean) {
        preferences().edit().putBoolean(updateNoticesKey, on).apply()
        planChecks()
    }

    /** The version last announced: each one is announced once. */
    internal fun announcedTag(): String? = preferences().getString(announcedTagKey, null)

    internal fun saveAnnouncedTag(tag: String) = preferences().edit().putString(announcedTagKey, tag).apply()

    // A re-signed Stable APK still has its original AppVersionConfig constants.
    @Suppress("DEPRECATION")
    internal fun installedCode(): Int {
        val context = appContext ?: return 0
        return context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    }

    /** Versions before this check saved nothing: Android's own record tells an update from a new install. */
    internal fun lastRunCode(): Int? {
        val prefs = preferences()
        if (prefs.contains(lastRunCodeKey)) return prefs.getInt(lastRunCodeKey, 0)
        val context = requireContext()
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (info.lastUpdateTime > info.firstInstallTime) 0 else null
    }

    internal fun installStarted(): Boolean = preferences().getBoolean(installStartedKey, false)

    internal fun saveRun(code: Int) {
        preferences().edit().putInt(lastRunCodeKey, code).remove(installStartedKey).apply()
    }

    fun getSupportedAbis(): List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()

    fun isDebugBuild(): Boolean {
        val context = appContext ?: return false
        return context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }

    fun getIgnoredTag(): String? =
        preferences().getString(ignoredTagKey, null)

    fun setIgnoredTag(tag: String?) {
        preferences().edit().apply {
            if (tag == null) remove(ignoredTagKey) else putString(ignoredTagKey, tag)
        }.apply()
    }

    fun getUpdateChannel(): String? {
        val prefs = preferences()
        val stored = prefs.getString(updateChannelKey, null)
        return stored?.takeIf {
            it == UpdateChannel.resolve(it, prefs.getBoolean(betaConfirmedKey, false)).storedValue
        }
    }

    fun setUpdateChannel(channel: String) {
        preferences().edit()
            .putString(updateChannelKey, channel)
            .putBoolean(betaConfirmedKey, channel == UpdateChannel.BETA.storedValue)
            .apply()
    }

    fun deleteDownloadedApk(path: String) {
        File(path).delete()
    }

    suspend fun downloadApk(
        assetUrl: String,
        assetName: String,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val context = requireContext()
            val safeName = assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destination = File(File(context.cacheDir, "updates"), safeName)
            destination.parentFile?.mkdirs()
            if (destination.exists()) {
                destination.delete()
            }

            val request = Request.Builder()
                .url(assetUrl)
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error(runBlocking { getString(Res.string.updates_download_failed_http, response.code) })
                }

                val body = response.body ?: error(runBlocking { getString(Res.string.updates_empty_download_body) })
                val totalBytes = body.contentLength().takeIf { it > 0L }
                body.byteStream().use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var downloadedBytes = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            currentCoroutineContext().ensureActive()
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloadedBytes += read
                            onProgress(downloadedBytes, totalBytes)
                        }
                        output.flush()
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!UpdateChecksum.matches(expectedSha256, actual)) {
                error(runBlocking { getString(Res.string.updates_checksum_mismatch) })
            }
            } catch (t: Throwable) {
                // Never leave a half-written or unchecked file behind to be installed.
                destination.delete()
                throw t
            }

            destination.absolutePath
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        val context = appContext ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: SecurityException) {
            
                true
            }
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings() {
        val context = appContext ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun installDownloadedApk(path: String): Result<Unit> = runCatching {
        val context = requireContext()
        val apkFile = File(path)
        check(apkFile.exists()) { runBlocking { getString(Res.string.updates_downloaded_file_missing) } }
        if (!installing.compareAndSet(false, true)) return@runCatching
        MainScope().launch {
            try {
                val started = withContext(Dispatchers.IO) { PreparedInstall.start(context, apkFile) { openInstaller(context, apkFile) } }
                if (started) {
                    // Written at once: Android stops the app as soon as the installation begins.
                    preferences().edit().putBoolean(installStartedKey, true).putBoolean(sayUpdatedKey, true).commit()
                    Toast.makeText(context, getString(Res.string.update_closes_app), Toast.LENGTH_LONG).show()
                } else openInstaller(context, apkFile)
            } finally {
                installing.set(false)
            }
        }
        Unit
    }

    /** Android's own window for installing a file. */
    private fun openInstaller(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )

        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(apkUri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, runBlocking { getString(Res.string.updates_install_failed) }, Toast.LENGTH_LONG).show()
            return
        }
        // Written at once: Android stops the app as soon as the installation begins.
        preferences().edit().putBoolean(installStartedKey, true).remove(sayUpdatedKey).commit()
    }

    private fun preferences() = requireContext().getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    private fun requireContext(): Context =
        requireNotNull(appContext) { "AndroidAppUpdaterPlatform.initialize must be called before use." }
}
