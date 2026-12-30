package com.nuvio.app.features.backup

/** Backups are for Android only. */
internal actual object BackupLock {
    actual val available: Boolean = false
    actual fun pack(text: String): String = error("No backups here")
    actual fun unpack(packed: String): String? = null
    actual fun newSalt(): String = error("No backups here")
    actual fun keyFrom(password: String, salt: String): String = error("No backups here")
    actual fun lock(text: String, key: String): String = error("No backups here")
    actual fun unlock(locked: String, key: String): String? = null
}
