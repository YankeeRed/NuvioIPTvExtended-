package com.nuvio.app.tv.link

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import kotlin.random.asKotlinRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal actual object TvLinkCrypto {
    actual fun newKey(): TvLinkKey {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        return object : TvLinkKey {
            override val public: String = encode(pair.public.encoded)
            override fun agree(otherPublic: String): String {
                val other = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(otherPublic)))
                return encode(KeyAgreement.getInstance("ECDH").apply { init(pair.private); doPhase(other, true) }.generateSecret())
            }
        }
    }

    actual fun mix(key: String, text: String): String =
        encode(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(decode(key), "HmacSHA256")) }.doFinal(text.toByteArray()))

    actual fun random(): kotlin.random.Random = SecureRandom().asKotlinRandom()

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)
}

internal actual object TvLinkNet {
    private const val TYPE = "_starfish-tv._tcp"
    private const val CONNECT_MS = 6_000
    private const val MOST_PHONES = 6
    private var app: Context? = null

    fun install(context: Context) { app = context.applicationContext }

    actual val available: Boolean get() = app != null

    actual val deviceName: String
        get() = app?.let { runCatching { Settings.Global.getString(it.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull() }?.takeIf { it.isNotBlank() }
            ?: Build.MODEL.orEmpty().ifBlank { "Android" }

    actual suspend fun serve(id: String, name: String, onPhone: suspend (TvLinkSocket) -> Unit): Unit = coroutineScope {
        val server = withContext(Dispatchers.IO) {
            // Always the same door, so an address typed by hand keeps working.
            runCatching { open(TV_LINK_PORT) }.getOrElse { open(0) }
        }
        val sign = announce(id, name, server.localPort)
        try {
            val open = java.util.concurrent.atomic.AtomicInteger()
            launch(Dispatchers.IO) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: if (server.isClosed) break else { delay(500); continue }
                    val from = socket.inetAddress
                    if (from is Inet4Address && !(from.isSiteLocalAddress || from.isLinkLocalAddress || from.isLoopbackAddress) || open.get() >= MOST_PHONES) {
                        runCatching { socket.close() }
                        continue
                    }
                    open.incrementAndGet()
                    launch {
                        val line = SocketLines(socket, quietMs = 30_000)
                        try { onPhone(line) } finally { line.close(); open.decrementAndGet() }
                    }
                }
            }
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { server.close() } }
            sign()
        }
    }

    private fun open(port: Int) = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(port)) }

    private val nsd: NsdManager? get() = app?.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private fun announce(id: String, name: String, port: Int): () -> Unit {
        val manager = nsd ?: return {}
        val info = NsdServiceInfo().apply { serviceName = name.take(50); serviceType = TYPE; this.port = port; setAttribute("id", id) }
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        }
        val known = runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess
        return { if (known) runCatching { manager.unregisterService(listener) } }
    }

    @Suppress("DEPRECATION")
    actual fun find(): Flow<List<TvLinkPlace>> = callbackFlow {
        val manager = nsd
        if (manager == null) { send(emptyList()); awaitClose {}; return@callbackFlow }
        // Some phones drop what is sent to everyone unless asked not to.
        val wifi = app?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching { wifi?.createMulticastLock("starfish-tv")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val found = LinkedHashMap<String, TvLinkPlace>()
        val asking = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        fun tell() { trySend(synchronized(found) { found.values.distinctBy { it.id } }) }
        // Older phones look up one at a time.
        launch {
            for (info in asking) {
                val done = Channel<NsdServiceInfo?>(1)
                runCatching {
                    manager.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, error: Int) { done.trySend(null) }
                        override fun onServiceResolved(info: NsdServiceInfo) { done.trySend(info) }
                    })
                }.onFailure { done.trySend(null) }
                val known = kotlinx.coroutines.withTimeoutOrNull(8_000) { done.receive() } ?: continue
                val host = known.host?.hostAddress ?: continue
                val id = known.attributes["id"]?.toString(Charsets.UTF_8) ?: continue
                synchronized(found) { found[info.serviceName] = TvLinkPlace(id, known.serviceName, host, known.port) }
                tell()
            }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, error: Int) = Unit
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onServiceFound(info: NsdServiceInfo) { asking.trySend(info) }
            override fun onServiceLost(info: NsdServiceInfo) { synchronized(found) { found.remove(info.serviceName) }; tell() }
        }
        tell()
        val started = runCatching { manager.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess
        awaitClose {
            if (started) runCatching { manager.stopServiceDiscovery(listener) }
            asking.close()
            runCatching { lock?.release() }
        }
    }

    actual suspend fun connect(host: String, port: Int): TvLinkSocket = withContext(Dispatchers.IO) {
        // Over the Wi-Fi itself: a VPN on the phone doesn't know the way to the TV.
        val ways: List<() -> Socket> = listOfNotNull(local()?.let { network -> { network.socketFactory.createSocket() } }, { Socket() })
        var last: Exception? = null
        for (way in ways) {
            val socket = runCatching(way).getOrNull() ?: continue
            try {
                socket.connect(InetSocketAddress(host, port), CONNECT_MS)
                return@withContext SocketLines(socket, quietMs = 25_000)
            } catch (error: Exception) {
                last = error
                runCatching { socket.close() }
            }
        }
        throw last ?: java.io.IOException("No way to the TV")
    }

    @Suppress("DEPRECATION")
    private fun local(): Network? {
        val manager = app?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return manager.allNetworks.firstOrNull { network ->
            val can = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
            !can.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                (can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    }

    actual fun address(): String? {
        val manager = app?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        val network = local() ?: return null
        return manager.getLinkProperties(network)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }

    private val saved: SharedPreferences? get() = app?.getSharedPreferences("tv_link", Context.MODE_PRIVATE)
    actual fun load(name: String): String? = saved?.getString(name, null)
    actual fun save(name: String, text: String?) { saved?.edit()?.apply { if (text == null) remove(name) else putString(name, text) }?.apply() }
}

/** A connection read line by line on a thread of its own. Silence longer than [quietMs] means the other side is gone. */
internal class SocketLines(private val socket: Socket, quietMs: Int) : TvLinkSocket {
    private val lines = Channel<String>(64)

    init {
        runCatching { socket.tcpNoDelay = true; socket.keepAlive = true; socket.soTimeout = quietMs }
        thread(isDaemon = true, name = "tv-link") {
            runCatching {
                val input = BufferedInputStream(socket.getInputStream())
                val line = ByteArrayOutputStream()
                while (true) {
                    val byte = input.read()
                    if (byte < 0) break
                    if (byte != '\n'.code) {
                        if (line.size() >= MOST_BYTES) break
                        line.write(byte)
                        continue
                    }
                    val text = line.toByteArray().toString(Charsets.UTF_8)
                    line.reset()
                    if (lines.trySendBlocking(text).isFailure) break
                }
            }
            close()
        }
    }

    override suspend fun send(line: String): Unit = withContext(Dispatchers.IO) {
        socket.getOutputStream().apply { write((line + "\n").toByteArray()); flush() }
    }

    override suspend fun receive(): String? = lines.receiveCatching().getOrNull()

    override fun close() {
        lines.close()
        runCatching { socket.close() }
    }

    private companion object { const val MOST_BYTES = 1024 * 1024 }
}
