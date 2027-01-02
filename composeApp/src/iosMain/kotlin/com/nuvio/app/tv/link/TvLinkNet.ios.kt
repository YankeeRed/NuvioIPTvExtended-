package com.nuvio.app.tv.link

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Play on TV is for Android only. */
internal actual object TvLinkCrypto {
    actual fun newKey(): TvLinkKey = error("No TV here")
    actual fun mix(key: String, text: String): String = error("No TV here")
    actual fun random(): kotlin.random.Random = kotlin.random.Random.Default
}

internal actual object TvLinkNet {
    actual val available: Boolean = false
    actual val deviceName: String = ""
    actual suspend fun serve(id: String, name: String, onPhone: suspend (TvLinkSocket) -> Unit) = Unit
    actual fun find(): Flow<List<TvLinkPlace>> = flowOf(emptyList())
    actual suspend fun connect(host: String, port: Int): TvLinkSocket = error("No TV here")
    actual fun address(): String? = null
    actual fun load(name: String): String? = null
    actual fun save(name: String, text: String?) = Unit
}
