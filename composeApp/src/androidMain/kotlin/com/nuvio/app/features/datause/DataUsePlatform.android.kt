package com.nuvio.app.features.datause

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Process
import android.os.SystemClock
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLongArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal actual object DataUsePlatform {
    private const val NETWORK_CHECK_MS = 2_000L
    @Volatile private var context: Context? = null
    @Volatile private var mobile = false
    @Volatile private var checkedAt = 0L

    fun initialize(app: Context) { context = app.applicationContext }

    actual val available: Boolean = true

    /** An app may always read its own numbers, without a permission. The app's traffic to itself isn't in them. */
    @Suppress("DEPRECATION")
    actual fun phoneTotals(startMs: Long, endMs: Long): NetBytes? {
        if (endMs <= startMs) return null
        val manager = context?.getSystemService(NetworkStatsManager::class.java) ?: return null
        return runCatching {
            NetBytes(
                wifi = manager.ownBytes(ConnectivityManager.TYPE_WIFI, startMs, endMs),
                mobile = manager.ownBytes(ConnectivityManager.TYPE_MOBILE, startMs, endMs),
            )
        }.getOrNull()
    }

    private fun NetworkStatsManager.ownBytes(type: Int, startMs: Long, endMs: Long): Long {
        val stats = queryDetailsForUid(type, null, startMs, endMs, Process.myUid()) ?: return 0L
        try {
            val bucket = NetworkStats.Bucket()
            var bytes = 0L
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                bytes += bucket.rxBytes + bucket.txBytes
            }
            return bytes
        } finally {
            stats.close()
        }
    }

    /** Whether data goes over the mobile network now. With a VPN on, Android names the network under it. */
    fun onMobile(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (checkedAt == 0L || now - checkedAt > NETWORK_CHECK_MS) {
            checkedAt = now
            val manager = context?.getSystemService(ConnectivityManager::class.java)
            // Between two networks the last one stays.
            manager?.getNetworkCapabilities(manager.activeNetwork)?.let { caps ->
                mobile = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> false
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
                    else -> !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                }
            }
        }
        return mobile
    }
}

/** Takes every piece read by a player or a download, and hands the sum over every few seconds. Cheap enough for each read. */
internal object DataUseMeter {
    private const val SAVE_EVERY_MS = 5_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val waiting = AtomicLongArray(DataKind.entries.size * 2)
    private val saving = AtomicBoolean(false)

    fun add(kind: DataKind, bytes: Long) {
        if (bytes <= 0L) return
        waiting.addAndGet(kind.ordinal * 2 + if (DataUsePlatform.onMobile()) 1 else 0, bytes)
        if (saving.compareAndSet(false, true)) scope.launch {
            delay(SAVE_EVERY_MS)
            saving.set(false)
            DataUsage.add(take())
        }
    }

    internal fun take(): Map<DataKind, NetBytes> = DataKind.entries.associateWith {
        NetBytes(wifi = waiting.getAndSet(it.ordinal * 2, 0L), mobile = waiting.getAndSet(it.ordinal * 2 + 1, 0L))
    }.filterValues { it.total > 0L }

    /** The app's own local servers (torrents, folders on the network) pass on data that is counted elsewhere or not at all. */
    fun isThisPhone(host: String?): Boolean = when (host?.lowercase()) {
        "127.0.0.1", "localhost", "::1", "[::1]" -> true
        else -> false
    }
}

/** Counts what a media3 source really reads from the network; parts already kept on the phone never reach it. */
internal class DataUseListener(private val kind: DataKind) : TransferListener {
    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork && !DataUseMeter.isThisPhone(dataSpec.uri.host)) DataUseMeter.add(kind, bytesTransferred.toLong())
    }
}
