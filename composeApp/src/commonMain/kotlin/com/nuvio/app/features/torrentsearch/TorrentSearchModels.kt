package com.nuvio.app.features.torrentsearch

import com.nuvio.app.features.search.EverythingKind
import com.nuvio.app.features.usenet.httpUrlOrNull
import com.nuvio.app.features.usenet.queryParameter
import kotlinx.serialization.Serializable

/** The apps that search torrent sites. [Torznab] is the address of any single feed. */
@Serializable
internal enum class TorrentSearchType { Prowlarr, Jackett, Torznab }

@Serializable
internal data class TorrentSearchSource(
    val id: String,
    val type: TorrentSearchType,
    val url: String,
    val apiKey: String,
) {
    val label: String
        get() = if (type == TorrentSearchType.Torznab) httpUrlOrNull(url)?.host ?: type.name else type.name

    companion object {
        private val prowlarrPage = Regex("""(?<![:/])/(login|search|settings|indexers?|history|system|api|add)(/.*)?$""", RegexOption.IGNORE_CASE)
        private val jackettPage = Regex("""(?<![:/])/(ui|api)(/.*)?$""", RegexOption.IGNORE_CASE)

        /**
         * What was typed or pasted as a source, or null when it is no address. A page of the app
         * copied from the browser counts as the app's address, and a key in the address as the key.
         */
        fun of(id: String, type: TorrentSearchType, address: String, key: String): TorrentSearchSource? {
            val typed = address.trim()
            val url = httpUrlOrNull(if ("://" in typed) typed else "http://$typed")?.takeIf { it.user == null } ?: return null
            val base = (if ("://" in typed) typed else "http://$typed").substringBefore('#').substringBefore('?').trimEnd('/')
            val app = when (type) {
                TorrentSearchType.Prowlarr -> base.replace(prowlarrPage, "")
                TorrentSearchType.Jackett -> base.replace(jackettPage, "")
                TorrentSearchType.Torznab -> if (base.endsWith("/results/torznab")) "$base/api" else base
            }
            return TorrentSearchSource(id, type, app, key.trim().ifEmpty { url.queryParameter("apikey").orEmpty() })
        }
    }
}

/** One torrent a site has. */
internal data class TorrentHit(
    val title: String,
    val site: String,
    val sizeBytes: Long?,
    val seeders: Int?,
    val infoHash: String?,
    /** A magnet link, or where the torrent file is. May hold the source's key: never shown. */
    val links: List<String>,
    val kind: EverythingKind,
) {
    /** The same torrent from two sites is one result. */
    val key: String get() = infoHash?.lowercase() ?: "$site|$title|$sizeBytes"
}

internal enum class TorrentSearchProblem { Key, Unreachable, Answer }

internal class TorrentSearchException(val problem: TorrentSearchProblem) : Exception(problem.name)
