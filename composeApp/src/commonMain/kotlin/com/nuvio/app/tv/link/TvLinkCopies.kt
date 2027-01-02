package com.nuvio.app.tv.link

import com.nuvio.app.features.backup.BackupLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a phone sent of its setup. It waits in memory until a profile is open, and is never written down as it is. */
internal object TvLinkCopies {
    /** One line between the two may hold a million letters. */
    private const val PIECE = 300_000
    private const val MOST_PIECES = 200

    private val _waiting = MutableStateFlow<String?>(null)
    val waiting: StateFlow<String?> = _waiting.asStateFlow()

    fun put(packed: String) { _waiting.value = packed }

    /** Done with [packed]; a newer one stays. */
    fun take(packed: String) { _waiting.compareAndSet(packed, null) }

    fun pieces(packed: String): List<TvLinkMessage.Copy> = packed.chunked(PIECE).let { all -> all.mapIndexed { at, text -> TvLinkMessage.Copy(at, all.size, text) } }

    /** Puts the pieces of one phone together. */
    class Pieces {
        private val parts = mutableListOf<String>()

        /** True or false once all are there: whether it can be read. Null before that. */
        fun add(piece: TvLinkMessage.Copy): Boolean? {
            if (piece.at == 0) parts.clear()
            if (piece.at != parts.size || piece.of !in 1..MOST_PIECES) { parts.clear(); return false }
            parts += piece.text
            if (parts.size < piece.of) return null
            val packed = parts.joinToString("")
            parts.clear()
            return (BackupLock.unpack(packed) != null).also { if (it) put(packed) }
        }
    }
}
