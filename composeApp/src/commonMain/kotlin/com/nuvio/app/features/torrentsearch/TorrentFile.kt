package com.nuvio.app.features.torrentsearch

import com.nuvio.app.features.livetv.data.GuideIds

/** What a .torrent file says about itself. */
internal class TorrentFile(
    /** Null for a torrent that only has the newer kind of hash. */
    val infoHash: String?,
    val name: String?,
    val trackers: List<String>,
    /** Only its own site's members can find each other, so a magnet link leads nowhere. */
    val isPrivate: Boolean,
) {
    companion object {
        /** Null when [bytes] are no torrent file. */
        fun read(bytes: ByteArray): TorrentFile? = runCatching {
            val reader = Reader(bytes)
            val root = reader.value(0) as Map<*, *>
            val info = root["info"] as Map<*, *>
            val more = (root["announce-list"] as? List<*>).orEmpty().flatMap { it as? List<*> ?: listOf(it) }
            TorrentFile(
                infoHash = if ("pieces" in info) GuideIds.sha1Hex(bytes.copyOfRange(reader.infoStart, reader.infoEnd)) else null,
                name = info["name"] as? String,
                trackers = (listOf(root["announce"]) + more).filterIsInstance<String>().filter { it.isNotBlank() }.distinct(),
                isPrivate = info["private"] == 1L,
            )
        }.getOrNull()
    }

    /** Bencoding: i12e, 4:text, l...e and d...e. */
    private class Reader(private val bytes: ByteArray) {
        private var at = 0
        var infoStart = 0
        var infoEnd = 0

        fun value(depth: Int): Any {
            require(depth < 40)
            return when (bytes[at].toInt().toChar()) {
                'i' -> { at++; number('e') }
                'l' -> {
                    at++
                    buildList { while (!ended()) add(value(depth + 1)) }
                }
                'd' -> {
                    at++
                    buildMap {
                        while (!ended()) {
                            val key = text()
                            val start = at
                            put(key, value(depth + 1))
                            if (depth == 0 && key == "info") { infoStart = start; infoEnd = at }
                        }
                    }
                }
                else -> text()
            }
        }

        private fun ended() = (bytes[at].toInt().toChar() == 'e').also { if (it) at++ }

        private fun number(end: Char): Long {
            val start = at
            while (bytes[at].toInt().toChar() != end) { require(at - start < 20); at++ }
            return bytes.decodeToString(start, at++).toLong()
        }

        private fun text(): String {
            val length = number(':')
            require(length in 0..(bytes.size - at).toLong())
            // Piece hashes are long and no text.
            val shown = minOf(length, 4096L).toInt()
            return bytes.decodeToString(at, at + shown).also { at += length.toInt() }
        }
    }
}
