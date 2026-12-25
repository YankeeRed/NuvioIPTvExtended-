package com.nuvio.app.features.search

import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.stableFileKey
import com.nuvio.app.features.livetv.sports.SportsPlatform

/** What a result of "Search everything" is. */
internal enum class EverythingKind { Video, Books, Games, Music, Other }

/** One file in a debrid cloud that a search found. */
internal data class CloudFileHit(
    val item: CloudLibraryItem,
    val file: CloudLibraryFile,
    val kind: EverythingKind,
) {
    val key: String get() = item.stableFileKey(file)
}

internal object EverythingSearch {
    private val books = setOf(
        "epub", "pdf", "mobi", "azw", "azw3", "kfx", "fb2", "djvu", "lit", "cbz", "cbr", "cb7", "cbt", "m4b", "aax",
    )
    private val music = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma", "alac", "ape", "aiff", "dsf", "mka")
    private val games = setOf(
        "nsp", "nsz", "xci", "xcz", "nds", "3ds", "cia", "gba", "gbc", "gb", "nes", "sfc", "smc", "n64", "z64", "v64",
        "wbfs", "rvz", "wad", "gcm", "cso", "chd", "pbp", "vpk", "pkg", "xex", "gdi", "apk", "xapk", "apks", "obb",
    )
    /** Could hold anything, so the names around them decide. */
    private val containers = setOf("zip", "rar", "7z", "tar", "gz", "iso", "bin", "cue", "img", "mdf", "exe", "msi", "dmg")
    /** Comes along with a release and is only worth showing when it was asked for by its own name. */
    private val extras = setOf(
        "nfo", "txt", "sfv", "md5", "sha1", "jpg", "jpeg", "png", "gif", "webp", "url", "html", "htm", "lnk", "ini",
        "srt", "ass", "ssa", "sub", "idx", "vtt", "sup", "m3u", "m3u8", "log", "par2", "torrent", "db", "ds_store",
    )
    private val splitPart = Regex("""r\d{2,3}|\d{3}""")
    private val gameNames = Regex(
        """\b(fitgirl|dodi|gog|repack|elamigos|tenoke|razor1911|skidrow|codex|plaza|flt|rune|empress|goldberg|""" +
            """nsw|nintendo|switch|ps[1-5p]|psx|playstation|xbox|wii|gamecube|dreamcast|roms?|emulator|steam|pc game)\b""",
    )
    private val bookNames = Regex("""\b(audio ?books?|e ?books?|epub|comics?|manga|novels?)\b""")
    private val videoNames = Regex("""\b(480p|720p|1080p|2160p|x26[45]|h ?26[45]|hevc|bluray|web ?dl|webrip|dvdrip|s\d{2}e\d{2,3})\b""")
    private val musicNames = Regex("""\b(flac|mp3|discography|soundtrack|ost|album)\b""")

    fun kindOfFile(file: CloudLibraryFile, folder: String): EverythingKind {
        if (file.playable) return EverythingKind.Video
        val extension = extensionOf(file.name)
        val mime = file.mimeType?.lowercase().orEmpty()
        val names = words("$folder ${file.name}").joinToString(" ")
        return when {
            extension in books || mime == "application/epub+zip" || mime == "application/pdf" -> EverythingKind.Books
            extension in music || mime.startsWith("audio/") ->
                if (bookNames.containsMatchIn(names)) EverythingKind.Books else EverythingKind.Music
            extension in games -> EverythingKind.Games
            extension in containers || splitPart.matches(extension) -> when {
                gameNames.containsMatchIn(names) -> EverythingKind.Games
                bookNames.containsMatchIn(names) -> EverythingKind.Books
                musicNames.containsMatchIn(names) -> EverythingKind.Music
                extension == "exe" || extension == "msi" -> EverythingKind.Games
                else -> EverythingKind.Other
            }
            else -> EverythingKind.Other
        }
    }

    /** The kind of a release that only has a name. */
    fun kindOfName(name: String): EverythingKind {
        val names = words(name).joinToString(" ")
        return when {
            videoNames.containsMatchIn(names) -> EverythingKind.Video
            gameNames.containsMatchIn(names) -> EverythingKind.Games
            bookNames.containsMatchIn(names) -> EverythingKind.Books
            musicNames.containsMatchIn(names) -> EverythingKind.Music
            else -> EverythingKind.Other
        }
    }

    /** The kind of an add-on's catalog, from the type its manifest gives it. */
    fun kindOfCatalog(type: String): EverythingKind {
        val name = type.lowercase()
        return when {
            name in setOf("movie", "series", "anime", "tv", "channel", "events", "sports") -> EverythingKind.Video
            listOf("book", "comic", "manga", "novel").any { it in name } -> EverythingKind.Books
            "game" in name || "rom" == name -> EverythingKind.Games
            listOf("music", "song", "album", "podcast", "radio", "audio").any { it in name } -> EverythingKind.Music
            listOf("movie", "series", "show", "anime", "video", "film").any { it in name } -> EverythingKind.Video
            else -> EverythingKind.Other
        }
    }

    /** Every word of [query] begins a word of one of [names], or is somewhere in it when it is long enough. */
    fun matches(query: String, vararg names: String?): Boolean {
        val wanted = words(query).ifEmpty { return false }
        val present = names.flatMap { words(it.orEmpty()) }
        return wanted.all { word ->
            present.any { it.startsWith(word) || (word.length >= 4 && word in it) }
        }
    }

    /** Files named like [query] first, then what is inside folders named like it. */
    fun cloudFiles(items: List<CloudLibraryItem>, query: String): List<CloudFileHit> {
        val named = ArrayList<CloudFileHit>()
        val inside = ArrayList<CloudFileHit>()
        for (item in items) for (file in item.files) {
            if (file.id.isNullOrBlank() && file.playbackUrl.isNullOrBlank()) continue
            val into = when {
                matches(query, file.name) -> named
                extensionOf(file.name) !in extras && matches(query, item.name, file.name) -> inside
                else -> continue
            }
            into += CloudFileHit(item, file, kindOfFile(file, item.name))
        }
        return (named + inside).distinctBy { it.key }
    }

    /** What is worth downloading from [item], the biggest first. */
    fun filesOf(item: CloudLibraryItem): List<CloudFileHit> {
        val files = item.files.filterNot { it.id.isNullOrBlank() && it.playbackUrl.isNullOrBlank() }
        return files.filterNot { extensionOf(it.name) in extras }.ifEmpty { files }
            .sortedByDescending { it.sizeBytes ?: 0L }
            .map { CloudFileHit(item, it, kindOfFile(it, item.name)) }
            .distinctBy { it.key }
    }

    private fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    private fun words(text: String): List<String> =
        SportsPlatform.foldAccents(text.lowercase()).replace("'", "").replace("\u2019", "")
            .split(notWord).filter(String::isNotEmpty)

    private val notWord = Regex("""[^\p{L}\p{N}]+""")
}
