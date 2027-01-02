package com.nuvio.app.features.backup

import co.touchlab.kermit.Logger
import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.core.sync.SyncClientIdentity
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** What the page shows. */
internal data class PhoneBackupState(
    val automatic: Boolean = true,
    /** Keys, Live TV and VPN go along, behind the password. */
    val hasPassword: Boolean = false,
    /** The copies on the server, newest first; null until they were read. */
    val copies: List<BackupCopy>? = null,
    /** When this phone last made one of this profile. */
    val lastAtMs: Long = 0L,
    /** The last automatic one didn't get through. */
    val failed: Boolean = false,
)

internal class BackupMade(val copy: BackupCopy?, /** Parts that couldn't be read, so they are missing. */ val missing: List<BackupKind>)

internal sealed interface BackupRestored {
    /** [added] has something new now, [same] had it all or a setup of its own, [failed] couldn't be read. */
    data class Done(val added: List<BackupKind>, val same: List<BackupKind>, val failed: List<BackupKind>) : BackupRestored
    data object WrongPassword : BackupRestored
}

/** Saves what is only on this phone to the user's own server or to a file, and brings it back. */
internal open class PhoneBackupKeeper(
    private val store: BackupStore,
    private val parts: () -> Map<BackupKind, BackupPart>,
    private val now: () -> Long = LiveTvClock::nowMs,
    private val deviceId: () -> String = SyncClientIdentity::currentClientId,
    private val activeProfile: () -> Int = { ProfileRepository.activeProfileId },
    private val serverIsReady: () -> Boolean = { OwnServer.isReady },
) {
    @Serializable
    private data class Last(val atMs: Long = 0L, val content: Int = 0, /** Restoring was offered, which happens once. */ val offered: Boolean = false, /** The next one is due whatever changed. */ val again: Boolean = false)

    @Serializable
    private data class Saved(val automatic: Boolean = true, val last: Map<Int, Last> = emptyMap())

    /** What the password became. The password itself isn't kept. */
    @Serializable
    private data class Key(val salt: String, val key: String)

    private val log = Logger.withTag("PhoneBackup")
    private val json = Json { ignoreUnknownKeys = true }
    private val working = Mutex()
    private var saved: Saved? = null
    private val _state = MutableStateFlow(PhoneBackupState())
    val state: StateFlow<PhoneBackupState> = _state.asStateFlow()

    private fun read(): Saved = saved ?: (
        runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { json.decodeFromString<Saved>(it) } }.getOrNull() ?: Saved()
    ).also { saved = it }

    private fun keep(change: (Saved) -> Saved) {
        val new = change(read())
        saved = new
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(new)) }
    }

    private fun Saved.with(profileId: Int, change: (Last) -> Last) = copy(last = last + (profileId to change(last[profileId] ?: Last())))

    private fun key(): Key? = runCatching { TorrentSearchStorage.load(KEY_SLOT)?.let { json.decodeFromString<Key>(it) } }.getOrNull()

    fun open(profileId: Int) {
        val saved = read()
        _state.update {
            it.copy(automatic = saved.automatic, hasPassword = key() != null, lastAtMs = saved.last[profileId]?.atMs ?: 0L)
        }
    }

    fun setAutomatic(on: Boolean) {
        keep { it.copy(automatic = on) }
        _state.update { it.copy(automatic = on) }
    }

    /** With a password, keys, Live TV and VPN go into the next backups. Null leaves them out again. */
    suspend fun setPassword(password: String?) = withContext(Dispatchers.Default) {
        val key = password?.let { typed ->
            val salt = BackupLock.newSalt()
            Key(salt, BackupLock.keyFrom(typed, salt))
        }
        TorrentSearchStorage.save(KEY_SLOT, key?.let { json.encodeToString(it) })
        _state.update { it.copy(hasPassword = key() != null) }
        // The next check makes a backup with them, or without.
        nextCheck.clear()
        keep { all -> all.copy(last = all.last.mapValues { it.value.copy(again = true) }) }
    }

    private class Collected(val open: Map<String, String>, val locked: Map<String, String>, val missing: List<BackupKind>) {
        val isEmpty get() = open.isEmpty() && locked.isEmpty()
        val content get() = 31 * open.hashCode() + locked.hashCode()
    }

    private suspend fun collect(profileId: Int, withLocked: Boolean): Collected {
        val missing = mutableListOf<BackupKind>()
        val found = parts().filterKeys { withLocked || !it.locked }.mapNotNull { (kind, part) ->
            val text = try {
                part.save(profileId)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                log.w { "Could not read ${kind.id}: ${error::class.simpleName}" }
                missing += kind
                null
            }
            text?.let { kind to it }
        }
        check(activeProfile() == profileId) { "Another profile was opened" }
        fun of(locked: Boolean) = found.filter { it.first.locked == locked }.associate { it.first.id to it.second }
        return Collected(of(false), of(true), missing)
    }

    private fun Collected.packed(key: Key?): PhoneBackup = PhoneBackup(
        kind = PhoneBackup.KIND, version = PhoneBackup.VERSION, savedAtMs = now(), device = LiveTvFiles.deviceName,
        app = AppVersionConfig.VERSION_NAME, parts = open.keys.toList() + locked.keys,
        open = BackupLock.pack(json.encodeToString(open)),
        locked = key?.takeIf { locked.isNotEmpty() }?.let { LockedText(it.salt, BackupLock.lock(json.encodeToString(locked), it.key)) },
    )

    /** The text of a backup file; null when there is nothing to save. */
    suspend fun fileText(profileId: Int): Pair<String?, List<BackupKind>> = withContext(Dispatchers.Default) {
        val key = key()
        val collected = collect(profileId, key != null)
        (if (collected.isEmpty) null else collected.packed(key).asText()) to collected.missing
    }

    private suspend fun shelf(profileId: Int): BackupShelf =
        store.read(profileId, SHELF)?.let { json.decodeFromJsonElement<BackupShelf>(it) } ?: BackupShelf()

    /** Saves to the server now. Throws when that fails. */
    suspend fun backUp(profileId: Int): BackupMade = withContext(Dispatchers.Default) {
        working.withLock {
            val key = key()
            put(profileId, collect(profileId, key != null), key)
        }
    }

    private suspend fun put(profileId: Int, collected: Collected, key: Key?): BackupMade {
        if (collected.isEmpty) return BackupMade(null, collected.missing)
        val shelf = shelf(profileId)
        val place = placeFor(shelf.copies, deviceId(), now())
        val backup = collected.packed(key)
        val copy = BackupCopy(place.number, backup.savedAtMs, deviceId(), backup.device, place.weekly, backup.locked != null)
        store.write(profileId, "$COPY${place.number}", json.encodeToJsonElement(backup))
        val new = shelf.with(copy)
        store.write(profileId, SHELF, json.encodeToJsonElement(new))
        keep { all -> all.with(profileId) { it.copy(atMs = backup.savedAtMs, content = collected.content, again = false) } }
        _state.update { it.copy(copies = new.copies, lastAtMs = backup.savedAtMs, failed = false) }
        return BackupMade(copy, collected.missing)
    }

    /** Reads which copies are on the server. */
    suspend fun refresh(profileId: Int): List<BackupCopy> = withContext(Dispatchers.Default) {
        shelf(profileId).copies.sortedByDescending { it.savedAtMs }.also { copies -> _state.update { it.copy(copies = copies) } }
    }

    /** Null when the copy is gone or can't be read. */
    suspend fun load(profileId: Int, copy: BackupCopy): PhoneBackup? = withContext(Dispatchers.Default) {
        store.read(profileId, "$COPY${copy.place}")?.let { parsePhoneBackup(it.toString()) }
    }

    /** Whether [backup] opens with the password set on this phone. */
    fun opensHere(backup: PhoneBackup): Boolean {
        val locked = backup.locked ?: return true
        return key()?.takeIf { it.salt == locked.salt }?.let { BackupLock.unlock(locked.text, it.key) } != null
    }

    /** Adds what [backup] has and this phone doesn't. [withLocked] false leaves out the part behind the password. */
    suspend fun restore(profileId: Int, backup: PhoneBackup, password: String?, withLocked: Boolean = true): BackupRestored =
        withContext(Dispatchers.Default) {
            working.withLock {
                val texts = BackupLock.unpack(backup.open)?.let { json.decodeFromString<Map<String, String>>(it) } ?: error("Not readable")
                val locked = backup.locked?.takeIf { withLocked }?.let { text ->
                    val known = key()?.takeIf { it.salt == text.salt }
                    val key = if (password == null) known else Key(text.salt, BackupLock.keyFrom(password, text.salt))
                    val opened = key?.let { BackupLock.unlock(text.text, it.key) } ?: return@withLock BackupRestored.WrongPassword
                    // A new phone goes on with the same password.
                    if (key() == null) TorrentSearchStorage.save(KEY_SLOT, json.encodeToString(key))
                    json.decodeFromString<Map<String, String>>(opened)
                }.orEmpty()
                _state.update { it.copy(hasPassword = key() != null) }
                add(profileId) { kind -> (if (kind.locked) locked else texts)[kind.id] }
            }
        }

    private suspend fun add(profileId: Int, text: (BackupKind) -> String?): BackupRestored.Done {
        val added = mutableListOf<BackupKind>()
        val same = mutableListOf<BackupKind>()
        val failed = mutableListOf<BackupKind>()
        val known = parts()
        BackupKind.entries.forEach { kind ->
            val saved = text(kind) ?: return@forEach
            check(activeProfile() == profileId) { "Another profile was opened" }
            try {
                val part = known[kind]
                if (part != null) (if (part.restore(profileId, saved)) added else same).add(kind)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                log.w { "Could not restore ${kind.id}: ${error::class.simpleName}" }
                failed += kind
            }
        }
        return BackupRestored.Done(added, same, failed)
    }

    /** All of it, keys and sign-ins too, for another device of the user. Only for a line that is encrypted itself. */
    suspend fun copyText(profileId: Int): String? = withContext(Dispatchers.Default) {
        val all = collect(profileId, withLocked = true)
        if (all.isEmpty) null else BackupLock.pack(json.encodeToString(all.open + all.locked))
    }

    /** Adds what [copyText] gave on the other device. */
    suspend fun restoreCopy(profileId: Int, packed: String): BackupRestored.Done = withContext(Dispatchers.Default) {
        working.withLock {
            val texts = BackupLock.unpack(packed)?.let { json.decodeFromString<Map<String, String>>(it) } ?: error("Not readable")
            add(profileId) { texts[it.id] }
        }
    }

    private val nextCheck = mutableMapOf<Int, Long>()

    /** Makes a backup when the last one is a day old and something changed since. */
    suspend fun backUpIfDue(profileId: Int) {
        val last = read().last[profileId] ?: Last()
        val time = now()
        if (!read().automatic || !serverIsReady() || !(last.again || backupIsDue(last.atMs, time)) || time < (nextCheck[profileId] ?: 0L)) return
        nextCheck[profileId] = time + AGAIN_AFTER_FAILURE_MS
        try {
            withContext(Dispatchers.Default) {
                working.withLock {
                    val key = key()
                    val collected = collect(profileId, key != null)
                    if (collected.isEmpty || (last.atMs > 0L && !last.again && collected.content == last.content)) nextCheck[profileId] = time + UNCHANGED_MS
                    else put(profileId, collected, key)
                }
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            log.w { "No automatic backup: ${error::class.simpleName}" }
            _state.update { it.copy(failed = true) }
        }
    }

    /** The newest copy, for a phone that has nothing of its own yet. Only once for each profile. */
    suspend fun toOffer(profileId: Int): BackupCopy? = withContext(Dispatchers.Default) {
        if (!serverIsReady() || read().last[profileId]?.let { it.offered || it.atMs > 0L } == true) return@withContext null
        val isNew = parts().none { (kind, part) -> kind.personal && runCatching { part.save(profileId) }.getOrDefault("") != null }
        if (!isNew) {
            offered(profileId)
            return@withContext null
        }
        runCatching { refresh(profileId) }.getOrNull()?.firstOrNull()
    }

    fun offered(profileId: Int) = keep { all -> all.with(profileId) { it.copy(offered = true) } }

    /** Another account: its backups are other ones. What is on the server stays. */
    fun clearLocalState() {
        saved = null
        nextCheck.clear()
        runCatching { LiveTvFiles.delete(LiveTvDirs.STATE, FILE) }
        _state.value = PhoneBackupState()
    }

    /** Runs while [profileId] is open. */
    suspend fun keepUp(profileId: Int) {
        open(profileId)
        delay(FIRST_CHECK_MS)
        while (true) {
            backUpIfDue(profileId)
            delay(CHECK_EVERY_MS)
        }
    }

    private companion object {
        const val FILE = "phone_backup.json"
        const val SHELF = "yankeered_backup"
        const val COPY = "yankeered_backup_"
        /** The key shares the encrypted storage of the torrent searches, in a place no profile has. */
        const val KEY_SLOT = -101
        const val FIRST_CHECK_MS = 90_000L
        const val CHECK_EVERY_MS = 15 * 60_000L
        const val AGAIN_AFTER_FAILURE_MS = 60 * 60_000L
        const val UNCHANGED_MS = 6 * 60 * 60_000L
    }
}

internal object PhoneBackups : PhoneBackupKeeper(OwnServer, ::phoneBackupParts)
