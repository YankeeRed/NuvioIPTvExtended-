package com.nuvio.app.features.datause

internal actual object DataUsePlatform {
    actual val available: Boolean = false
    actual fun phoneTotals(startMs: Long, endMs: Long): NetBytes? = null
}
