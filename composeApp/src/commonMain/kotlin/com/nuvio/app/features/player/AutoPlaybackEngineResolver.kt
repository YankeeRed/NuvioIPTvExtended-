package com.nuvio.app.features.player

/**
 * Mirrors NuvioTV's `resolveAutoInternalPlayerEngine()`: anime goes to libmpv, everything else to
 * ExoPlayer, HDR/Dolby Vision takes precedence over anime.
 */
internal fun resolveAutoPlaybackEngine(
    playbackEngineSetting: AndroidPlaybackEngine,
    videoId: String?,
    streamFilename: String?,
    streamName: String?,
    streamDescription: String?,
    contentTitle: String?,
    genres: List<String>,
    country: String?,
    animeEnhancementWanted: Boolean = false,
): AndroidPlaybackEngine? {
    // Anime4K only runs in libmpv, so asking for it also sends anime there from ExoPlayer.
    val enhanceFromExoPlayer = animeEnhancementWanted && playbackEngineSetting == AndroidPlaybackEngine.ExoPlayer
    if (playbackEngineSetting != AndroidPlaybackEngine.Auto && !enhanceFromExoPlayer) return null

    val streamMetadataText = buildString {
        streamFilename?.let { appendLine(it) }
        streamName?.let { appendLine(it) }
        streamDescription?.let { appendLine(it) }
        append(contentTitle.orEmpty())
    }

    // HDR / Dolby Vision takes precedence: libmpv would improperly tonemap it to SDR.
    if (isHdrStreamText(streamMetadataText)) {
        return AndroidPlaybackEngine.ExoPlayer
    }

    if (isAnimeContent(videoId, genres, country)) return AndroidPlaybackEngine.Libmpv

    return AndroidPlaybackEngine.ExoPlayer
}

internal fun isAnimeContent(videoId: String?, genres: List<String>, country: String?): Boolean =
    listOf("kitsu:", "mal:", "anilist:").any { videoId?.startsWith(it) == true } ||
        genres.any { it.equals("anime", ignoreCase = true) } ||
        (genres.any { it.equals("animation", ignoreCase = true) } && isJapan(country))

internal fun isHdrStreamText(text: String): Boolean = HDR_OR_DOLBY_VISION_REGEX.containsMatchIn(text)

private val HDR_OR_DOLBY_VISION_REGEX = Regex("""(?i)\b(hdr|hdr10\+?|dv|dolby\s*vision)\b""")

// TMDB enrichment rewrites `country` as comma-joined ISO codes ("US, GB"), addon metadata as
// full names ("Japan") — match whole comma-separated tokens.
private fun isJapan(country: String?): Boolean =
    country?.split(',')?.any { token ->
        val value = token.trim()
        value.equals("japan", ignoreCase = true) || value.equals("jp", ignoreCase = true)
    } == true
