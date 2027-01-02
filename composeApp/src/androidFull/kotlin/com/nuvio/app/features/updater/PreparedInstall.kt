package com.nuvio.app.features.updater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.profileinstaller.DeviceProfileWriter
import androidx.profileinstaller.ProfileInstaller
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Installs a new version together with the list of what Android should prepare in it. Installed without that list, the
 * app runs unprepared, and opens about half as fast, until Android gets to it by itself some night. The list is inside
 * the new version anyway; Android only reads it from a file of its own (a .dm) next to the app.
 */
internal object PreparedInstall {
    private const val TAG = "PreparedInstall"
    private const val APP = "base.apk"
    private const val LIST = "base.dm"

    /** False when it can't be done here. [otherwise] is called when it turned out later that it doesn't work. */
    fun start(context: Context, apk: File, otherwise: () -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return runCatching { install(context, apk, otherwise) }.onFailure { Log.w(TAG, "Not this way: ${it.message}") }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun install(context: Context, apk: File, otherwise: () -> Unit): Boolean {
        val list = File(apk.parentFile, LIST)
        if (!writeList(context, apk, list)) return false
        val installer = context.packageManager.packageInstaller
        // One that was asked for before and never answered.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length() + list.length())
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                for ((name, file) in listOf(APP to apk, LIST to list)) {
                    session.openWrite(name, 0, file.length()).use { output ->
                        file.inputStream().use { it.copyTo(output, 1 shl 18) }
                        session.fsync(output)
                    }
                }
                session.commit(answer(context, id, otherwise))
            }
        } catch (t: Throwable) {
            runCatching { installer.abandonSession(id) }
            throw t
        } finally {
            list.delete()
        }
        return true
    }

    /** Android says what it wants: first that somebody agrees, then how it went. After a success the app is gone already. */
    private fun answer(context: Context, id: Int, otherwise: () -> Unit): IntentSender {
        val action = "${context.packageName}.UPDATE_ANSWER.$id"
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    if (ask != null && runCatching { context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
                }
                runCatching { context.unregisterReceiver(this) }
                if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return
                Log.w(TAG, "Status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                runCatching { context.packageManager.packageInstaller.abandonSession(id) }
                otherwise()
            }
        }, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context, id, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        ).intentSender
    }

    /** The list inside [apk], written the way this version of Android reads it. */
    @Suppress("DEPRECATION")
    internal fun writeList(context: Context, apk: File, into: File): Boolean {
        val manager = context.packageManager
        val info = manager.getPackageArchiveInfo(apk.path, 0) ?: return false
        val app = info.applicationInfo ?: return false
        app.sourceDir = apk.path
        app.publicSourceDir = apk.path
        val assets = manager.getResourcesForApplication(app).assets
        val plain = File(into.parentFile, "primary.prof")
        try {
            plain.delete()
            plain.createNewFile()
            val writer = DeviceProfileWriter(
                assets, { it.run() }, Quiet, APP, "dexopt/baseline.prof", "dexopt/baseline.profm", plain,
            )
            if (!writer.deviceAllowsProfileInstallerAotWrites()) return false
            if (!writer.read().transcodeIfNeeded().write() || plain.length() == 0L) return false
            into.outputStream().use { pack(it, plain, info.packageName, info.versionCode) }
            return true
        } finally {
            plain.delete()
        }
    }

    internal fun pack(output: OutputStream, profile: File, packageName: String, versionCode: Int) {
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("primary.prof"))
            profile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"packageName":"$packageName","versionCode":"$versionCode"}""".encodeToByteArray())
            zip.closeEntry()
        }
    }

    private object Quiet : ProfileInstaller.DiagnosticsCallback {
        override fun onDiagnosticReceived(code: Int, data: Any?) = Unit
        override fun onResultReceived(code: Int, data: Any?) {
            if (code != ProfileInstaller.RESULT_INSTALL_SUCCESS) Log.i(TAG, "The list: $code $data")
        }
    }
}
