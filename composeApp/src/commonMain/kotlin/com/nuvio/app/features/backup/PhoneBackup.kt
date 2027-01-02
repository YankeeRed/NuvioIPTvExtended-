package com.nuvio.app.features.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What a backup holds. The locked ones are only saved behind the user's password. */
internal enum class BackupKind(val id: String, val locked: Boolean = false, /** Tells a phone in use from a new one. */ val personal: Boolean = false) {
    SAGAS("sagas", personal = true),
    HISTORY("history", personal = true),
    CURIO("curio", personal = true),
    MUSIC("music", personal = true),
    DOWNLOADS("downloads"),
    SOURCES("sources"),
    KEYS("keys", locked = true),
    SIGN_INS("sign_ins", locked = true),
    LIVE_TV("live_tv", locked = true),
    VPN("vpn", locked = true),
    ;

    companion object {
        fun of(id: String): BackupKind? = entries.firstOrNull { it.id == id }
    }
}

/** One backup, on the server or in a file: [open] and [locked] are the parts by [BackupKind.id], packed. */
@Serializable
internal data class PhoneBackup(
    val kind: String = "",
    val version: Int = 0,
    val savedAtMs: Long = 0L,
    val device: String = "",
    val app: String = "",
    /** The parts inside, the locked ones too, so they can be named without the password. */
    val parts: List<String> = emptyList(),
    val open: String = "",
    val locked: LockedText? = null,
) {
    companion object {
        const val KIND = "nuvio-phone-backup"
        const val VERSION = 1
    }
}

/** Text only the password opens. [salt] made the key from it. */
@Serializable
internal data class LockedText(val salt: String, val text: String)

private val json = Json { ignoreUnknownKeys = true }

internal fun PhoneBackup.asText(): String = json.encodeToString(this)

/** Null when [text] is no backup of this kind. A newer version is read as far as it is understood. */
internal fun parsePhoneBackup(text: String): PhoneBackup? =
    runCatching { json.decodeFromString<PhoneBackup>(text) }.getOrNull()?.takeIf { it.kind == PhoneBackup.KIND && it.version >= 1 }

/** One of the copies on the server. */
@Serializable
internal data class BackupCopy(
    /** The place it is kept in, which the next one can take over. */
    val place: Int,
    val savedAtMs: Long,
    val deviceId: String,
    val device: String,
    /** Kept for weeks instead of days. */
    val weekly: Boolean = false,
    val locked: Boolean = false,
)

@Serializable
internal data class BackupShelf(val version: Int = 1, val copies: List<BackupCopy> = emptyList()) {
    fun with(copy: BackupCopy) = copy(copies = (copies.filter { it.place != copy.place } + copy).sortedByDescending { it.savedAtMs })
}

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS
private const val DAILY_COPIES = 3
private const val WEEKLY_COPIES = 2
private const val MOST_COPIES = 20

/** Where the next copy of a phone goes, and whether it is one that stays for weeks. */
internal data class BackupPlace(val number: Int, val weekly: Boolean)

/**
 * Each phone has three copies of the last days and two that are at least a week apart, so a backup made after something
 * went wrong doesn't take the last good one with it. Two on one day share a place.
 */
internal fun placeFor(copies: List<BackupCopy>, deviceId: String, now: Long): BackupPlace {
    val own = copies.filter { it.deviceId == deviceId }
    val weekly = own.none { it.weekly && it.savedAtMs > now - 7 * DAY_MS }
    val same = own.filter { it.weekly == weekly }.sortedBy { it.savedAtMs }
    same.lastOrNull()?.takeIf { !weekly && it.savedAtMs > now - 12 * HOUR_MS }?.let { return BackupPlace(it.place, false) }
    if (same.size >= (if (weekly) WEEKLY_COPIES else DAILY_COPIES)) return BackupPlace(same.first().place, weekly)
    val taken = copies.mapTo(HashSet()) { it.place }
    val free = (1..MOST_COPIES).firstOrNull { it !in taken }
    // Many phones, or one that was set up anew many times: the oldest copy of another one makes room.
    return BackupPlace(free ?: (copies - own.toSet()).ifEmpty { copies }.minBy { it.savedAtMs }.place, weekly)
}

/** Once a day; also when the phone's clock was set back. */
internal fun backupIsDue(lastAtMs: Long, now: Long): Boolean = now - lastAtMs >= 20 * HOUR_MS || lastAtMs > now + HOUR_MS
