package com.nuvio.app.features.setup

import com.nuvio.app.core.network.HomeServerConfig
import com.nuvio.app.features.backup.BackupLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The server this build was made for. Its address is in the app, but locked with a code only its people know: the app
 * and its source are public. The code only hides the address; the account behind it has its own password.
 */
internal object HomeServer {
    val available: Boolean get() = BackupLock.available && HomeServerConfig.LOCKED.isNotBlank()

    /** Capitals, spaces and dashes don't matter. The build does the same. */
    fun plain(code: String): String = code.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    /** Null for a wrong code. */
    suspend fun address(code: String, locked: String = HomeServerConfig.LOCKED): String? = withContext(Dispatchers.Default) {
        val (salt, text) = locked.split('|').takeIf { it.size == 2 } ?: return@withContext null
        val plain = plain(code).ifEmpty { return@withContext null }
        BackupLock.unlock(text, BackupLock.keyFrom(plain, salt))
    }
}
