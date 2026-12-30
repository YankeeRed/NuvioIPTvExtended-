package com.nuvio.app.features.backup

/** Packs text small, and locks it with a password. */
internal expect object BackupLock {
    /** Where backups work at all. */
    val available: Boolean

    fun pack(text: String): String

    /** Null when [packed] isn't what [pack] made. */
    fun unpack(packed: String): String?

    fun newSalt(): String

    /** Slow on purpose, so passwords can't be tried quickly. */
    fun keyFrom(password: String, salt: String): String

    fun lock(text: String, key: String): String

    /** Null with the wrong key, or when anything was changed. */
    fun unlock(locked: String, key: String): String?
}
