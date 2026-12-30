package com.nuvio.app.features.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings › Downloads › When: "Only on Wi-Fi" and "Keep going with the app closed". Kept per phone in
 * "nuvio_download_rules" (Music reads the same file for its song downloads).
 */
internal object DownloadRules {
    private const val FILE = "nuvio_download_rules"
    private val _wifiOnly = MutableStateFlow(false)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()
    private val _keepGoing = MutableStateFlow(true)
    val keepGoing: StateFlow<Boolean> = _keepGoing.asStateFlow()
    /** Settings › Downloads › Downloads at the same time; 0 is no limit. */
    val activeLimit: StateFlow<Int> = DownloadQueue.limit.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _wifiOnly.value = p.getBoolean("wifi_only", false)
        _keepGoing.value = p.getBoolean("keep_going", true)
        DownloadQueue.limit.value = p.getInt("active_limit", 0).coerceIn(0, MAX_ACTIVE_DOWNLOADS)
    }

    fun setWifiOnly(context: Context, on: Boolean) {
        load(context)
        _wifiOnly.value = on
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("wifi_only", on).apply()
        onWifiChanged(on)
    }

    fun setActiveLimit(context: Context, limit: Int) {
        load(context)
        DownloadQueue.limit.value = limit.coerceIn(0, MAX_ACTIVE_DOWNLOADS)
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt("active_limit", DownloadQueue.limit.value).apply()
    }

    fun setKeepGoing(context: Context, on: Boolean) {
        load(context)
        _keepGoing.value = on
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("keep_going", on).apply()
    }

    @kotlinx.serialization.Serializable
    private data class Saved(val wifiOnly: Boolean = false, val keepGoing: Boolean = true, val activeLimit: Int = 0)

    /** The rules in a backup; one brings them back where none were changed. */
    class Backup(private val app: Context) : com.nuvio.app.features.backup.BackupPart {
        private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        private fun now(): Saved {
            load(app)
            return Saved(_wifiOnly.value, _keepGoing.value, DownloadQueue.limit.value)
        }

        override suspend fun save(profileId: Int): String? =
            now().takeIf { it != Saved() }?.let { json.encodeToString(Saved.serializer(), it) }

        override suspend fun restore(profileId: Int, text: String): Boolean {
            val saved = json.decodeFromString(Saved.serializer(), text)
            if (now() != Saved() || saved == Saved()) return false
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                setWifiOnly(app, saved.wifiOnly)
                setKeepGoing(app, saved.keepGoing)
                setActiveLimit(app, saved.activeLimit)
            }
            return true
        }
    }

    /** Music's song downloads (mobile-media) follow "Only on Wi-Fi" and stop while the app is away. */
    var onWifiChanged: (Boolean) -> Unit = {}
    var onHold: (Boolean) -> Unit = {}
    private var watching = false

    /**
     * "Keep going with the app closed" off: NuTube and song downloads stop when the app leaves the screen and
     * carry on when it comes back. Films and shows always keep going (Android runs them as their own job).
     */
    fun watchApp(app: Context) {
        if (watching) return
        watching = true
        load(app)
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                if (_keepGoing.value) return
                com.nuvio.app.features.livetv.media.NuTubeDownloads.hold(app)
                onHold(true)
            }
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                com.nuvio.app.features.livetv.media.NuTubeDownloads.release(app)
                onHold(false)
            }
        })
    }

    /** False while "Only on Wi-Fi" is on and the phone is on mobile data (or offline). */
    fun networkAllowed(context: Context): Boolean {
        load(context)
        return !_wifiOnly.value || isUnmetered(context)
    }

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    /** On Wi-Fi, or another connection Android doesn't count as mobile data. */
    fun isUnmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Waits until downloads may use the network (Wi-Fi when "Only on Wi-Fi" is on). */
    suspend fun awaitNetwork(context: Context) {
        while (!networkAllowed(context)) delay(5_000)
    }
}
