package com.nuvio.app.features.search

import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.debrid.encodePathSegment
import com.nuvio.app.features.debrid.queryString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Something the Internet Archive has. What is in it is asked when it is opened. */
internal data class ArchiveFind(val id: String, val title: String, val by: String, val year: String, val kind: EverythingKind)

/** The public films, books, sound and software at archive.org. What can only be borrowed or only be listened to is left out. */
internal object InternetArchiveFiles {
    const val PROVIDER = "archive"
    const val NAME = "Internet Archive"
    private const val PER_KIND = 30
    private const val ANSWER_MAX_BYTES = 12 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val kinds = listOf("movies", "texts", "(audio OR etree)", "software")
    private val videos = setOf("mp4", "mkv", "avi", "m4v", "mov", "mpg", "mpeg", "ogv", "webm", "wmv", "divx", "flv", "3gp", "ts", "m2ts")
    private val others = setOf(
        "epub", "pdf", "mobi", "azw3", "djvu", "cbz", "cbr", "m4b", "mp3", "flac", "m4a", "ogg", "wav",
        "zip", "7z", "rar", "iso", "bin", "cue", "img", "exe", "msi", "dmg", "apk", "chd", "nes", "sfc", "smc", "gb", "gbc", "gba", "n64", "z64",
    )
    /** Made by the site for itself, or locked so that only its own reader opens it. */
    private val inner = Regex("""_(jp2|raw_jp2|images|scandata|encrypted|lcp|bw|text)\.(zip|tar|pdf|epub)$|_(64kb|vbr|128kb)_mp3\.zip$""", RegexOption.IGNORE_CASE)
    private val notWord = Regex("""[^\p{L}\p{N}]+""")

    fun isFrom(item: CloudLibraryItem) = item.providerId == PROVIDER

    /** Null when nothing can be searched for with [words]. */
    fun queryOf(words: String, mediaType: String): String? {
        val typed = words.lowercase().replace(notWord, " ").trim().ifEmpty { return null }
        return "(title:($typed) OR creator:($typed)) AND mediatype:$mediaType AND NOT access-restricted-item:true AND NOT collection:(inlibrary OR printdisabled OR stream_only)"
    }

    /** The most used of each kind. Fails only when none of them could be asked. */
    suspend fun search(words: String): List<ArchiveFind> = coroutineScope {
        val answers = kinds.mapNotNull { queryOf(words, it) }.map { query ->
            async {
                runCatching {
                    finds(
                        read(
                            "https://archive.org/advancedsearch.php?" + queryString("q" to query, "sort[]" to "downloads desc", "rows" to "$PER_KIND", "page" to "1", "output" to "json") +
                                listOf("identifier", "title", "creator", "year", "mediatype", "collection").joinToString("") { "&" + queryString("fl[]" to it) },
                        ),
                    )
                }.onFailure { if (it is CancellationException) throw it }
            }
        }.awaitAll()
        if (answers.isNotEmpty() && answers.all { it.isFailure }) answers.first().getOrThrow()
        answers.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }
    }

    /** Its files, or null when it isn't there any more. */
    suspend fun open(id: String): CloudLibraryItem? = item(read("https://archive.org/metadata/${encodePathSegment(id)}"))

    private suspend fun read(url: String): String {
        val answer = httpRequestRaw("GET", url, mapOf("Accept" to "application/json"), "", maxResponseBodyBytes = ANSWER_MAX_BYTES)
        check(answer.status in 200..299) { "HTTP ${answer.status}" }
        return answer.body
    }

    fun finds(text: String): List<ArchiveFind> {
        val response = (json.parseToJsonElement(text) as? JsonObject)?.get("response") as? JsonObject
        // A search it can't read is answered with an error, not with an empty list.
        val found = requireNotNull(response?.get("docs") as? JsonArray) { "No answer" }
        return found.mapNotNull { entry ->
            val it = entry as? JsonObject ?: return@mapNotNull null
            val id = it.word("identifier").ifEmpty { return@mapNotNull null }
            ArchiveFind(id, it.word("title").ifEmpty { id }, it.words("creator").take(2).joinToString(", "), it.word("year"), kindOf(it.word("mediatype"), it.words("collection")))
        }
    }

    private fun kindOf(mediaType: String, collections: List<String>): EverythingKind = when (mediaType) {
        "movies" -> EverythingKind.Video
        "texts" -> EverythingKind.Books
        "audio", "etree" -> if (collections.any { "librivox" in it || "book" in it }) EverythingKind.Books else EverythingKind.Music
        "software" -> if (collections.any { "game" in it || "console" in it || "arcade" in it }) EverythingKind.Games else EverythingKind.Other
        else -> EverythingKind.Other
    }

    /** An item as if it were one in a cloud, so what plays and downloads those does it with these too. */
    fun item(text: String): CloudLibraryItem? {
        val root = json.parseToJsonElement(text) as? JsonObject ?: return null
        val about = root["metadata"] as? JsonObject ?: return null
        val id = about.word("identifier").ifEmpty { return null }
        val files = (root["files"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val it = entry as? JsonObject ?: return@mapNotNull null
            val name = it.word("name")
            val ending = name.substringAfterLast('.', "").lowercase()
            if (it.word("private") == "true" || inner.containsMatchIn(name) || (ending !in videos && ending !in others)) return@mapNotNull null
            CloudLibraryFile(
                id = name,
                name = name.substringAfterLast('/'),
                sizeBytes = it.word("size").toLongOrNull(),
                playable = ending in videos,
                playbackUrl = "https://archive.org/download/${encodePathSegment(id)}/" + name.split('/').joinToString("/", transform = ::encodePathSegment),
            )
        }
        return CloudLibraryItem(PROVIDER, NAME, id, CloudLibraryItemType.WebDownload, about.word("title").ifEmpty { id }, files = files)
    }

    /** The identifier in what a video from here is remembered by. */
    fun idOf(contentId: String): String? = contentId.removePrefix("$PROVIDER:${CloudLibraryItemType.WebDownload.name}:").takeIf { it != contentId && it.isNotEmpty() }

    /** A field there is a word or a list of words. */
    private fun JsonObject.words(name: String): List<String> = when (val value: JsonElement? = get(name)) {
        is JsonPrimitive -> listOfNotNull(value.contentOrNull)
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> emptyList()
    }

    private fun JsonObject.word(name: String): String = words(name).firstOrNull().orEmpty().trim()
}
