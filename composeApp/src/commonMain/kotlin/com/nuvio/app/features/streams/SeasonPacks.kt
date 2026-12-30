package com.nuvio.app.features.streams

import com.nuvio.app.features.cloud.ReleaseName
import com.nuvio.app.features.streams.quality.PlaybackDeviceSupport

/** What a source of an episode is: the file of one episode, or part of a torrent with many of them. */
internal const val STREAM_FILTER_SEASON_PACK = "Season pack"
internal const val STREAM_FILTER_SINGLE_EPISODE = "Single episode"

private val PACK_WORD = Regex("""(?i)\b(?:season|series|complete)[ ._-]*pack\b|\bbatch\b""")
/** "S01E01-E10", "S01E01-10". */
private val EPISODE_RANGE = Regex("""(?i)s\d{1,2}[ ._]*e\d{1,3}(?:\s*-\s*e\d{1,3}|-\d{1,3})\b""")
/** "[Group] Show (01-12)", but not a date or a title with a number. */
private val NUMBER_RANGE = Regex("""(?<![\w\-.])\d{2,3}\s?[-~]\s?\d{2,4}(?![\w\-])""")
private val NAMED_EPISODE = Regex("""(?i)\b(?:episode|ep|e)[ ._]*\d{1,4}\b""")
private val RESOLUTION = Regex("""(?i)\b(?:(2160|1440|1080|720|576|480)[pi]?|(4k|uhd))\b""")

/** "2160p" and so on, from a release's name. */
internal fun releaseResolution(text: String): String? {
    // Someone's "x264.1080p.UHD.source" is still 1080p: a number says more than "UHD".
    val found = RESOLUTION.findAll(text).toList().ifEmpty { return null }
    return found.firstNotNullOfOrNull { it.groupValues[1].ifEmpty { null } }?.let { "${it}p" } ?: "2160p"
}

private enum class ReleaseKind { PACK, EPISODE }

private fun kindOf(name: String): ReleaseKind? {
    if (name.isBlank()) return null
    if (PACK_WORD.containsMatchIn(name) || EPISODE_RANGE.containsMatchIn(name)) return ReleaseKind.PACK
    val release = ReleaseName.parse(name) ?: return null
    if (release.episode != null) return ReleaseKind.EPISODE
    if (NAMED_EPISODE.containsMatchIn(name)) return ReleaseKind.EPISODE
    return ReleaseKind.PACK.takeIf { release.isSeries }
}

/** Whether a torrent's [name] says that it holds many episodes. */
internal fun namesSeasonPack(name: String): Boolean = when (kindOf(name)) {
    ReleaseKind.PACK -> true
    ReleaseKind.EPISODE -> false
    null -> ReleaseName.parse(name) != null && NUMBER_RANGE.containsMatchIn(name)
}

/**
 * [STREAM_FILTER_SEASON_PACK], [STREAM_FILTER_SINGLE_EPISODE], or null when the source doesn't say
 * (or is a film). Addons write the torrent's name and the file's on lines of their own.
 */
internal fun streamPackKind(stream: StreamItem): String? {
    val raw = stream.clientResolve?.stream?.raw
    val torrents = listOfNotNull(stream.clientResolve?.torrentName, raw?.torrentName, stream.debridCacheStatus?.cachedName)
    val lines = listOfNotNull(stream.title, stream.description, stream.name).flatMap { it.lines() }
    val files = listOfNotNull(stream.behaviorHints.filename, stream.clientResolve?.filename, raw?.filename)
    val kinds = (torrents + lines + files).mapNotNull(::kindOf)
    val single = ReleaseKind.EPISODE in kinds
    return when {
        ReleaseKind.PACK in kinds -> STREAM_FILTER_SEASON_PACK
        // A folder much bigger than the episode holds more of them.
        single && raw?.size != null && raw.folderSize != null && raw.folderSize > raw.size * 2 -> STREAM_FILTER_SEASON_PACK
        // The range alone could be anything, so it only counts next to nothing that names an episode.
        !single && (torrents + lines).any { ReleaseName.parse(it) != null && NUMBER_RANGE.containsMatchIn(it) } -> STREAM_FILTER_SEASON_PACK
        single -> STREAM_FILTER_SINGLE_EPISODE
        else -> null
    }
}

/**
 * [streams] with, among those of one resolution, the files already in your cloud first and then,
 * with [packsFirst], season packs. Resolutions keep the order they came in, and so does everything
 * when there is nothing to move.
 */
internal fun preferCloudAndPacks(streams: List<StreamItem>, packsFirst: Boolean): List<StreamItem> =
    reorderSources(streams) { cloudAndPacksFirst(it, packsFirst) }

/**
 * [streams] with [reorder] applied to what can be played. An add-on's statistics and errors stay above or
 * below them, where the add-on put them.
 */
internal fun reorderSources(streams: List<StreamItem>, reorder: (List<StreamItem>) -> List<StreamItem>): List<StreamItem> {
    if (streams.none { it.isNotice }) return reorder(streams)
    val above = streams.takeWhile { it.isNotice }
    val (below, sources) = streams.drop(above.size).partition { it.isNotice }
    return above + reorder(sources) + below
}

private fun cloudAndPacksFirst(streams: List<StreamItem>, packsFirst: Boolean): List<StreamItem> {
    if (streams.size < 2) return streams
    val rank = streams.map { stream ->
        when {
            stream.cloudFileKey != null && playsHere(stream) -> 0
            packsFirst && streamPackKind(stream) == STREAM_FILTER_SEASON_PACK && playsHere(stream) -> 1
            else -> 2
        }
    }
    if (rank.distinct().size < 2) return streams
    val resolutions = streams.map { releaseResolution(streamFilterText(it)) }
    val order = resolutions.distinct().withIndex().associate { it.value to it.index }
    return streams.indices.sortedWith(compareBy({ order.getValue(resolutions[it]) }, { rank[it] })).map(streams::get)
}

private val AV1 = Regex("""(?i)\bav1\b""")

private fun playsHere(stream: StreamItem) = PlaybackDeviceSupport.hardwareAv1 || !AV1.containsMatchIn(streamFilterText(stream))
