/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A song as another service names it. */
@Serializable
internal data class ImportTrack(val title: String, val artist: String, val album: String = "", val seconds: Int? = null) {
    val key: String get() = title.trim().lowercase() + "\u0000" + artist.trim().lowercase()
}

/** A playlist from another service. */
@Serializable
internal data class ImportList(val name: String, val tracks: List<ImportTrack>)

/** Reads the playlist files people get out of Spotify: Exportify, TuneMyMusic, Spotify's own account data, or "Artist - Title" lines. */
internal object MusicImportFiles {
    const val LIKED = "Spotify liked songs"
    const val PASTED = "Imported songs"
    private const val MAX_FILE = 40 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun read(name: String, input: InputStream): List<ImportList> = read(name, input.limited())

    fun read(name: String, bytes: ByteArray): List<ImportList> {
        val lists = if (bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                generateSequence { zip.nextEntry }.flatMap { entry ->
                    val file = entry.name.substringAfterLast('/')
                    if (entry.isDirectory || file.substringAfterLast('.').lowercase() !in setOf("csv", "json", "txt")) emptyList()
                    else readText(file, text(zip.limited()))
                }.toList()
            }
        } else readText(name, text(bytes))
        return lists.filter { it.tracks.isNotEmpty() }.groupBy { it.name }.map { (list, parts) -> ImportList(list, parts.flatMap { it.tracks }.distinctBy { it.key }) }
    }

    fun readText(name: String, text: String): List<ImportList> {
        val plain = text.removePrefix("\uFEFF").trim()
        val title = name.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Spotify" }
        return when {
            plain.isEmpty() -> emptyList()
            plain.startsWith("{") -> spotifyData(plain)
            // Spotify's history files; they hold no playlist.
            plain.startsWith("[{") || plain.startsWith("[\n") -> emptyList()
            else -> table(title, plain) ?: listOf(ImportList(title, lines(plain)))
        }
    }

    /** "Artist - Title", one song per line. */
    fun lines(text: String): List<ImportTrack> = text.lines().mapNotNull { line ->
        val parts = line.trim().split(Regex("""\s+[-–—]\s+"""), 2)
        if (parts.size < 2 || parts.any { it.isBlank() }) null else ImportTrack(parts[1].trim(), parts[0].trim().replace(Regex("""^\d{1,4}[.)]\s+"""), ""))
    }.distinctBy { it.key }

    private fun table(title: String, text: String): List<ImportList>? {
        val head = text.lineSequence().first()
        val separator = listOf(',', ';', '\t').maxByOrNull { mark -> head.count { it == mark } } ?: ','
        val rows = csv(text, separator)
        val names = rows.first().map { it.trim().lowercase() }
        fun column(vararg wanted: String) = wanted.firstNotNullOfOrNull { want -> names.indexOf(want).takeIf { it >= 0 } }
        val song = column("track name", "title", "song", "song name", "track", "name") ?: return null
        val artist = column("artist name(s)", "artist name", "artist names", "artist", "artists", "artist(s)") ?: return null
        val album = column("album name", "album")
        val length = column("track duration (ms)", "duration (ms)", "duration_ms")
        val list = column("playlist name", "playlist")
        return rows.drop(1).mapNotNull { row ->
            fun cell(index: Int?) = index?.let(row::getOrNull)?.trim().orEmpty()
            if (cell(song).isEmpty() || cell(artist).isEmpty()) null
            else cell(list).ifEmpty { title } to ImportTrack(cell(song), cell(artist).replace(';', ',').replace(Regex(""",(?=\S)"""), ", "), cell(album),
                cell(length).toLongOrNull()?.let { (it / 1000).toInt() }?.takeIf { it > 0 })
        }.groupBy({ it.first }, { it.second }).map { (name, tracks) -> ImportList(name, tracks) }
    }

    /** Rows of a CSV file, with quoted cells that may hold separators, quotes and line breaks. */
    internal fun csv(text: String, separator: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row += cell.toString(); cell.clear() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> if (quoted) quoted = false else if (cell.isBlank()) { cell.clear(); quoted = true } else cell.append(c)
                quoted -> cell.append(c)
                c == separator -> endCell()
                c == '\n' -> { endCell(); rows += row; row = mutableListOf() }
                c != '\r' -> cell.append(c)
            }
            i++
        }
        endCell()
        if (row.any { it.isNotBlank() }) rows += row
        return rows.filter { cells -> cells.any { it.isNotBlank() } }.ifEmpty { listOf(emptyList()) }
    }

    /** Playlist1.json and YourLibrary.json from Spotify's "Download your data". */
    private fun spotifyData(text: String): List<ImportList> {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return emptyList()
        val playlists = (root["playlists"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val list = entry as? JsonObject ?: return@mapNotNull null
            ImportList(list.text("name").ifBlank { "Spotify" }, (list["items"] as? JsonArray).orEmpty().mapNotNull { item ->
                val track = (item as? JsonObject)?.get("track") as? JsonObject ?: return@mapNotNull null
                named(track.text("trackName"), track.text("artistName"), track.text("albumName"))
            })
        }
        val liked = (root["tracks"] as? JsonArray).orEmpty().mapNotNull { entry ->
            (entry as? JsonObject)?.let { named(it.text("track"), it.text("artist"), it.text("album")) }
        }
        return playlists + ImportList(LIKED, liked)
    }

    private fun named(title: String, artist: String, album: String) = if (title.isBlank() || artist.isBlank()) null else ImportTrack(title, artist, album)

    private fun JsonObject.text(name: String): String = (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    private fun text(bytes: ByteArray) = bytes.toString(Charsets.UTF_8)

    private fun InputStream.limited(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toByteArray()
            out.write(buffer, 0, count)
            if (out.size() > MAX_FILE) throw java.io.IOException("This file is too large")
        }
    }
}
