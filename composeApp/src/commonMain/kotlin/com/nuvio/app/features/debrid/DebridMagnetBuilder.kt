package com.nuvio.app.features.debrid

import com.nuvio.app.features.streams.StreamItem

internal object DebridMagnetBuilder {
    fun fromStream(stream: StreamItem): String? {
        stream.torrentMagnetUri?.takeIf { it.isNotBlank() }?.let { return it }
        val hash = stream.p2pInfoHash ?: return null
        return buildString {
            append("magnet:?xt=urn:btih:")
            append(hash)
            stream.behaviorHints.filename
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { filename ->
                    append("&dn=")
                    append(encodePathSegment(filename))
                }
            stream.sources
                .mapNotNull(::trackerUrl)
                .distinct()
                .forEach { tracker ->
                    append("&tr=")
                    append(encodePathSegment(tracker))
                }
        }
    }

    fun fromHash(hash: String, name: String?): String =
        "magnet:?xt=urn:btih:$hash" + name?.trim()?.takeIf { it.isNotBlank() }?.let { "&dn=" + encodePathSegment(it) }.orEmpty()

    /** For sharing: also finds the torrent in the link of an add-on that resolves it at a debrid service itself. */
    fun forSharing(stream: StreamItem): String? = fromStream(stream) ?: stream.url
        ?.takeIf { "/resolve/" in it }
        ?.substringBefore('?')
        ?.split('/')
        ?.lastOrNull { hashPattern.matches(it) }
        ?.let { fromHash(it, stream.behaviorHints.filename) }

    private val hashPattern = Regex("[0-9a-fA-F]{40}")

    private fun trackerUrl(source: String): String? {
        val value = source.trim()
        if (value.isBlank() || value.startsWith("dht:", ignoreCase = true)) return null
        return value
            .removePrefix("tracker:")
            .trim()
            .takeIf { it.isNotBlank() }
    }
}
