package com.nuvio.app.features.insights

import com.nuvio.app.features.torrentsearch.TorrentSearchSource
import com.nuvio.app.features.torrentsearch.TorrentSearchType
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val KIND = "nuvio-history-backup"
private const val VERSION = 1
/** Months name files, so nothing else may come out of a backup. */
private val monthName = Regex("""\d{4}-(0[1-9]|1[0-2])""")
private val json = Json { ignoreUnknownKeys = true }

@Serializable
internal data class BackupSite(val type: TorrentSearchType, val url: String, val apiKey: String? = null)

/** What Insights and the torrent site searches keep on the phone only, as one file. */
@Serializable
internal data class HistoryBackup(
    val kind: String = "",
    val version: Int = 0,
    val months: Map<String, HistoryMonth> = emptyMap(),
    val torrentSites: List<BackupSite> = emptyList(),
) {
    val plays: Int get() = months.values.sumOf { it.plays.size }
}

internal fun historyBackupText(history: WatchHistory, sites: List<TorrentSearchSource>, withKeys: Boolean): String = json.encodeToString(
    HistoryBackup(KIND, VERSION, history.months, sites.map { BackupSite(it.type, it.url, it.apiKey.takeIf { key -> withKeys && key.isNotEmpty() }) }),
)

/** Null when the text is no backup of this kind. A newer version is read as far as it is understood. */
internal fun parseHistoryBackup(text: String): HistoryBackup? = runCatching { json.decodeFromString<HistoryBackup>(text) }.getOrNull()
    ?.takeIf { it.kind == KIND && it.version >= 1 }
    ?.let { backup -> backup.copy(months = backup.months.filterKeys(monthName::matches)) }

/** Both months together, in the order things were watched; the same sitting is kept once. */
internal fun mergedMonth(own: HistoryMonth, saved: HistoryMonth): HistoryMonth {
    val known = own.plays.mapTo(HashSet()) { it.videoId to it.startedAtMs }
    val added = saved.plays.filter { known.add(it.videoId to it.startedAtMs) }
    if (added.isEmpty()) return own
    return HistoryMonth(saved.titles + own.titles, (own.plays + added).sortedBy { it.startedAtMs })
}

/** What has to be saved to have [saved] too: new sites, and keys for those that miss one. */
internal fun sitesToRestore(own: List<TorrentSearchSource>, saved: List<BackupSite>, newId: () -> String): List<TorrentSearchSource> =
    saved.distinctBy { it.type to it.url }.mapNotNull { site ->
        // Goes through the same check as a typed address.
        val source = TorrentSearchSource.of(newId(), site.type, site.url, site.apiKey.orEmpty()) ?: return@mapNotNull null
        val known = own.firstOrNull { it.type == source.type && it.url == source.url } ?: return@mapNotNull source
        known.copy(apiKey = source.apiKey).takeIf { known.apiKey.isEmpty() && source.apiKey.isNotEmpty() }
    }
