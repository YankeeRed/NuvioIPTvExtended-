package com.nuvio.app.features.backup

import com.nuvio.app.features.cloud.CloudEpisodeFixes
import com.nuvio.app.features.cloud.CloudSourceSettings
import com.nuvio.app.features.cloud.CloudSourceState
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.cloud.CloudTitleFixes
import com.nuvio.app.features.cloud.EpisodeNumber
import com.nuvio.app.features.curio.CurioStateCodec
import com.nuvio.app.features.curio.CurioStateRepository
import com.nuvio.app.features.curio.CurioStoredState
import com.nuvio.app.features.curio.plus
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.SmartDownloadSettings
import com.nuvio.app.features.home.sagas.MySagas
import com.nuvio.app.features.home.sagas.SagaAi
import com.nuvio.app.features.home.sagas.SagaBackup
import com.nuvio.app.features.insights.BackupSite
import com.nuvio.app.features.insights.HistoryMonth
import com.nuvio.app.features.insights.WatchHistoryRepository
import com.nuvio.app.features.insights.addSites
import com.nuvio.app.features.livetv.data.LiveTvBackupApply
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.data.exportForSync
import com.nuvio.app.features.livetv.data.exportVpnBackup
import com.nuvio.app.features.livetv.data.restoreVpnBackup
import com.nuvio.app.features.streams.SavedStreamFilters
import com.nuvio.app.features.streams.StreamFilters
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import com.nuvio.app.features.watchstats.WatchStatsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** One thing that is only on the phone. Both work on the active profile, or on what all profiles share. */
internal interface BackupPart {
    /** Null when there is nothing worth keeping. */
    suspend fun save(profileId: Int): String?

    /** Adds what is missing here and takes nothing away. False when that was nothing. */
    suspend fun restore(profileId: Int, text: String): Boolean
}

/** Parts only the Android app has; it sets them when it starts. */
internal object BackupLinks {
    var music: BackupPart? = null
    /** Wi-Fi only, how many at once and going on with the app closed. */
    var downloadRules: BackupPart? = null
    /** YouTube, Spotify and the others of Free-Tube and Music. */
    var signIns: SignInStore? = null
}

private val json = Json { ignoreUnknownKeys = true }
private const val VPN_KEY = "vpn_profiles_v1"

internal fun phoneBackupParts(): Map<BackupKind, BackupPart> = buildMap {
    put(BackupKind.SAGAS, SagaPart)
    put(BackupKind.HISTORY, HistoryPart)
    put(BackupKind.CURIO, CurioPart)
    BackupLinks.music?.let { put(BackupKind.MUSIC, it) }
    put(BackupKind.DOWNLOADS, DownloadsPart)
    put(BackupKind.SOURCES, SourcesPart)
    put(BackupKind.KEYS, KeysPart)
    put(BackupKind.SIGN_INS, signInsPart)
    put(BackupKind.LIVE_TV, LiveTvPart)
    put(BackupKind.VPN, VpnPart)
}

private object SagaPart : BackupPart {
    override suspend fun save(profileId: Int) = MySagas.saved(profileId)?.let { json.encodeToString(it) }
    override suspend fun restore(profileId: Int, text: String) = MySagas.add(profileId, json.decodeFromString<SagaBackup>(text))
}

private object HistoryPart : BackupPart {
    @Serializable
    private data class Saved(val months: Map<String, HistoryMonth> = emptyMap(), val counted: Map<String, String> = emptyMap(), val counting: Boolean = false)

    /** Months name files, so nothing else may come out of a backup. */
    private val month = Regex("""\d{4}-(0[1-9]|1[0-2])""")

    override suspend fun save(profileId: Int): String? {
        val saved = Saved(
            WatchHistoryRepository.snapshot(profileId).months.filterValues { it.plays.isNotEmpty() },
            WatchStatsRepository.saved(profileId), WatchStatsRepository.trackingEnabled.value,
        )
        return if (saved.months.isEmpty() && saved.counted.isEmpty()) null else json.encodeToString(saved)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<Saved>(text)
        val plays = WatchHistoryRepository.merge(profileId, saved.months.filterKeys(month::matches))
        val counted = WatchStatsRepository.restore(profileId, saved.counted)
        if (counted && saved.counting) WatchStatsRepository.setTrackingEnabled(true)
        return plays > 0 || counted
    }
}

private object CurioPart : BackupPart {
    override suspend fun save(profileId: Int): String? {
        val state = CurioStateRepository.current(profileId).copy(traktQueue = null)
        return if (state == CurioStoredState()) null else CurioStateCodec.encode(state)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<CurioStoredState>(text)
        val before = CurioStateRepository.current(profileId)
        CurioStateRepository.update(profileId) { it.plus(saved) }
        return CurioStateRepository.current(profileId) != before
    }
}

private object DownloadsPart : BackupPart {
    @Serializable
    private data class Saved(val smart: SmartDownloadSettings = SmartDownloadSettings(), val rules: String? = null)

    override suspend fun save(profileId: Int): String? {
        DownloadsRepository.ensureLoaded()
        // Which episodes were handled or locked says something about the files, and those aren't in a backup.
        val saved = Saved(
            DownloadsRepository.smartSettings.value.copy(handled = emptyList(), locked = emptySet()),
            BackupLinks.downloadRules?.save(profileId),
        )
        return if (saved == Saved()) null else json.encodeToString(saved)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<Saved>(text)
        DownloadsRepository.ensureLoaded()
        val own = DownloadsRepository.smartSettings.value
        val untouched = own.copy(handled = emptyList(), locked = emptySet()) == SmartDownloadSettings()
        val smart = untouched && saved.smart != SmartDownloadSettings()
        if (smart) DownloadsRepository.updateSmartSettings { saved.smart.copy(handled = it.handled, locked = it.locked) }
        val rules = saved.rules?.let { BackupLinks.downloadRules?.restore(profileId, it) } == true
        return smart || rules
    }
}

private object SourcesPart : BackupPart {
    @Serializable
    private data class Saved(
        val filters: SavedStreamFilters = SavedStreamFilters(),
        val sites: List<BackupSite> = emptyList(),
        val titles: Map<String, CloudTitle> = emptyMap(),
        val episodes: Map<String, EpisodeNumber> = emptyMap(),
        val cloud: CloudSourceState = CloudSourceState(),
    )

    override suspend fun save(profileId: Int): String? {
        TorrentSearchRepository.ensureLoaded()
        val saved = Saved(
            StreamFilters.kept(), TorrentSearchRepository.sources.value.map { BackupSite(it.type, it.url) },
            CloudTitleFixes.saved(), CloudEpisodeFixes.saved(), CloudSourceSettings.state.value,
        )
        return if (saved == Saved()) null else json.encodeToString(saved)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<Saved>(text)
        val filters = StreamFilters.restore(saved.filters)
        val sites = addSites(saved.sites) > 0
        val titles = CloudTitleFixes.add(saved.titles)
        val episodes = CloudEpisodeFixes.add(saved.episodes)
        val cloud = CloudSourceSettings.state.value == CloudSourceState() && saved.cloud != CloudSourceState()
        if (cloud) CloudSourceSettings.update { saved.cloud }
        return filters || sites || titles || episodes || cloud
    }
}

private object KeysPart : BackupPart {
    @Serializable
    private data class Saved(val gemini: String? = null, val sites: List<BackupSite> = emptyList())

    override suspend fun save(profileId: Int): String? {
        SagaAi.ensureLoaded()
        TorrentSearchRepository.ensureLoaded()
        val saved = Saved(
            SagaAi.key.value,
            TorrentSearchRepository.sources.value.filter { it.apiKey.isNotEmpty() }.map { BackupSite(it.type, it.url, it.apiKey) },
        )
        return if (saved == Saved()) null else json.encodeToString(saved)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<Saved>(text)
        SagaAi.ensureLoaded()
        val gemini = SagaAi.key.value == null && !saved.gemini.isNullOrBlank()
        if (gemini) SagaAi.saveKey(saved.gemini)
        return (addSites(saved.sites) > 0) || gemini
    }
}

/** Its playlists carry names and passwords. */
private object LiveTvPart : BackupPart {
    private val isEmpty get() = LiveTvPreferences.currentPlaylists().isEmpty() && LiveTvPreferences.currentEpgSources().isEmpty()

    override suspend fun save(profileId: Int): String? =
        if (isEmpty) null else JsonObject(LiveTvPreferences.exportForSync().filterKeys { it != VPN_KEY }).toString()

    /** It would replace the whole setup, so it is only for a phone without one. */
    override suspend fun restore(profileId: Int, text: String): Boolean {
        if (!isEmpty) return false
        val data = json.parseToJsonElement(text).jsonObject
        return LiveTvBackupApply.apply(JsonObject(data.filterKeys { it != VPN_KEY })).changedAnything
    }
}

private object VpnPart : BackupPart {
    private fun hasProfiles(text: String) = (json.parseToJsonElement(text).jsonObject["profiles"] as? JsonArray)?.isNotEmpty() == true

    override suspend fun save(profileId: Int): String? = exportVpnBackup(null)?.takeIf(::hasProfiles)

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val own = exportVpnBackup(null) ?: return false
        return !hasProfiles(own) && hasProfiles(text) && restoreVpnBackup(vpnSwitchedOff(text))
    }
}

/** The VPN comes back switched off: a file another device is using would otherwise cut this one off. */
internal fun vpnSwitchedOff(text: String): String {
    fun off(element: JsonElement) = JsonObject(element.jsonObject + ("scope" to JsonPrimitive("OFF")))
    val setup = off(json.parseToJsonElement(text))
    val profiles = setup["profileOverrides"] ?: return setup.toString()
    return JsonObject(setup + ("profileOverrides" to JsonObject(profiles.jsonObject.mapValues { off(it.value) }))).toString()
}
