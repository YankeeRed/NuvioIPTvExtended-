package com.nuvio.app.features.health

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.debrid.DebridCredentialValidator
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.downloads.SmartDownloads
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.home.sagas.SagaAi
import com.nuvio.app.features.home.sagas.SagaAiProblem
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.model.EpgSource
import com.nuvio.app.features.livetv.model.PlaylistSource
import com.nuvio.app.features.torrentsearch.TorrentSearchClient
import com.nuvio.app.features.torrentsearch.TorrentSearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** GOOD works, LOOK works with a catch, BAD doesn't, OFF isn't set up, which is fine. */
internal enum class HealthLight { GOOD, LOOK, BAD, OFF }

internal enum class HealthKind(val title: StringResource) {
    INTERNET(Res.string.health_internet),
    SERVER(Res.string.health_server),
    ADDON(Res.string.health_server),
    TORBOX(Res.string.health_torbox),
    TORRENT_SEARCH(Res.string.health_torrent_search),
    VPN(Res.string.health_vpn),
    PLAYLISTS(Res.string.health_playlists),
    GUIDES(Res.string.health_guides),
    GEMINI(Res.string.health_gemini),
    SPACE(Res.string.health_space),
}

/** What came out of a test, in words for the user. Never holds an address or a key. */
internal data class HealthResult(val light: HealthLight, val text: String)

/** One line of the page. [name] replaces the kind's title for the things there can be more of. */
internal data class HealthItem(val kind: HealthKind, val name: String? = null, val target: String? = null) {
    val id: String get() = kind.name + "|" + target.orEmpty()
}

internal data class HealthState(val results: Map<String, HealthResult> = emptyMap(), val testing: Set<String> = emptySet()) {
    fun worst(items: List<HealthItem>): HealthLight? {
        val lights = items.mapNotNull { results[it.id]?.light }
        return listOf(HealthLight.BAD, HealthLight.LOOK, HealthLight.GOOD).firstOrNull { it in lights }
    }

    fun count(items: List<HealthItem>, light: HealthLight): Int = items.count { results[it.id]?.light == light }
}

/** What an answer of a server or an add-on means. */
internal fun lightOf(status: Int): HealthLight = when (status) {
    in 200..299 -> HealthLight.GOOD
    // It is there and talks, but doesn't like the app.
    in 300..499 -> HealthLight.LOOK
    else -> HealthLight.BAD
}

/** How playlists or guides did the last time they were read: how many failed, and how many are old. */
internal data class SourcesHealth(val total: Int, val failed: List<String>, val old: List<String>) {
    val light: HealthLight
        get() = when {
            total == 0 -> HealthLight.OFF
            failed.size == total -> HealthLight.BAD
            failed.isNotEmpty() || old.isNotEmpty() -> HealthLight.LOOK
            else -> HealthLight.GOOD
        }
}

internal fun playlistsHealth(sources: List<PlaylistSource>): SourcesHealth {
    val on = sources.filter { it.enabled }
    return SourcesHealth(on.size, on.filter { !it.lastError.isNullOrBlank() }.map { it.name }, emptyList())
}

internal fun guidesHealth(sources: List<EpgSource>, refreshHours: Int, nowMs: Long): SourcesHealth {
    val on = sources.filter { it.enabled }
    val failed = on.filter { !it.lastError.isNullOrBlank() }
    val old = (on - failed.toSet()).filter { it.lastUpdatedMs > 0L && nowMs - it.lastUpdatedMs > refreshHours.coerceAtLeast(12) * 3 * HOUR_MS }
    return SourcesHealth(on.size, failed.map { it.name }, old.map { it.name })
}

private const val HOUR_MS = 3_600_000L

/** Settings › Phone › Health: whether everything the app leans on works. */
internal object HealthChecks {
    private const val TIMEOUT_MS = 25_000L
    private const val VPN_TIMEOUT_MS = 90_000L
    private const val LOW_BYTES = 3L * 1_073_741_824L
    private const val MAX_BYTES = 256 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val running = mutableMapOf<String, Job>()
    private val _state = MutableStateFlow(HealthState())
    val state: StateFlow<HealthState> = _state.asStateFlow()

    /** Set by Android: how the VPN test ended, see VpnIpCheck.Verdict. Null where the app has no VPN of its own. */
    var vpn: (suspend () -> String)? = null

    /** Everything there is to test right now. */
    fun items(): List<HealthItem> = buildList {
        add(HealthItem(HealthKind.INTERNET))
        add(HealthItem(HealthKind.SERVER))
        AddonRepository.initialize()
        AddonRepository.uiState.value.addons.filter { it.enabled }.forEach { add(HealthItem(HealthKind.ADDON, it.displayTitle, it.manifestUrl)) }
        add(HealthItem(HealthKind.TORBOX))
        TorrentSearchRepository.ensureLoaded()
        TorrentSearchRepository.sources.value.forEach { add(HealthItem(HealthKind.TORRENT_SEARCH, it.type.name, it.id)) }
        if (vpn != null) add(HealthItem(HealthKind.VPN))
        add(HealthItem(HealthKind.PLAYLISTS))
        add(HealthItem(HealthKind.GUIDES))
        add(HealthItem(HealthKind.GEMINI))
        add(HealthItem(HealthKind.SPACE))
    }

    fun testAll(items: List<HealthItem>) = items.forEach(::test)

    fun test(item: HealthItem) {
        if (running[item.id]?.isActive == true) return
        _state.update { it.copy(testing = it.testing + item.id) }
        running[item.id] = scope.launch {
            val result = try {
                withTimeoutOrNull(if (item.kind == HealthKind.VPN) VPN_TIMEOUT_MS else TIMEOUT_MS) { check(item) }
                    ?: bad(Res.string.health_timeout)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                // Its message may name the address, so it isn't shown.
                bad(Res.string.health_no_answer)
            }
            _state.update { HealthState(it.results + (item.id to result), it.testing - item.id) }
        }
    }

    private suspend fun check(item: HealthItem): HealthResult = when (item.kind) {
        HealthKind.INTERNET -> {
            val status = get("https://connectivitycheck.gstatic.com/generate_204")
            if (status in 200..299) good(Res.string.health_internet_ok) else bad(Res.string.health_no_answer)
        }
        HealthKind.SERVER -> server()
        HealthKind.ADDON -> answered(get(item.target.orEmpty()), Res.string.health_addon_ok)
        HealthKind.TORBOX -> {
            val key = DebridSettingsRepository.snapshot().torboxApiKey
            when {
                key.isBlank() -> result(HealthLight.OFF, Res.string.health_torbox_none)
                DebridCredentialValidator.validateProvider("torbox", key) -> good(Res.string.health_torbox_ok)
                else -> bad(Res.string.health_torbox_bad)
            }
        }
        HealthKind.TORRENT_SEARCH -> {
            val source = TorrentSearchRepository.sources.value.firstOrNull { it.id == item.target }
            val sites = source?.let { TorrentSearchClient.test(it) }
            when {
                source == null -> result(HealthLight.OFF, Res.string.health_no_answer)
                sites == 0 -> result(HealthLight.LOOK, Res.string.health_torrent_no_sites)
                else -> good(Res.string.health_torrent_ok)
            }
        }
        HealthKind.VPN -> vpnResult(vpn?.let { withContext(Dispatchers.Default) { it() } })
        HealthKind.PLAYLISTS -> sources(playlistsHealth(LiveTvPreferences.currentPlaylists()))
        HealthKind.GUIDES -> sources(guidesHealth(LiveTvPreferences.currentEpgSources(), LiveTvPreferences.currentSettings().epgRefreshHours, LiveTvClock.nowMs()))
        HealthKind.GEMINI -> {
            SagaAi.ensureLoaded()
            val key = SagaAi.key.value
            if (key.isNullOrBlank()) result(HealthLight.OFF, Res.string.health_gemini_none)
            else when (SagaAi.check(key)) {
                null -> good(Res.string.health_gemini_ok)
                SagaAiProblem.Key -> bad(Res.string.sagas_ai_problem_key)
                SagaAiProblem.Limit -> result(HealthLight.LOOK, Res.string.sagas_ai_problem_limit)
                SagaAiProblem.Unreachable -> bad(Res.string.sagas_ai_problem_unreachable)
                else -> result(HealthLight.LOOK, Res.string.sagas_ai_problem_busy)
            }
        }
        HealthKind.SPACE -> {
            val free = SmartDownloads.freeBytes()
            if (free == null) result(HealthLight.OFF, Res.string.health_space_unknown)
            else result(if (free < LOW_BYTES) HealthLight.LOOK else HealthLight.GOOD, Res.string.health_space_free, formatBytes(free))
        }
    }

    private suspend fun server(): HealthResult {
        val server = ServerConfigurationRepository.active.value
        val status = get(server.backendUrl.trimEnd('/') + "/auth/v1/health", mapOf("apikey" to server.publishableKey))
        val signedIn = (AuthRepository.state.value as? AuthState.Authenticated)?.isAnonymous == false
        return when {
            status !in 200..299 -> answered(status, Res.string.health_server_ok)
            !signedIn -> result(HealthLight.LOOK, Res.string.health_server_signed_out)
            else -> good(if (server.isCustom) Res.string.health_server_own else Res.string.health_server_ok)
        }
    }

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): Int = withContext(Dispatchers.Default) {
        httpRequestRaw(method = "GET", url = url, headers = headers, body = "", maxResponseBodyBytes = MAX_BYTES).status
    }

    private suspend fun answered(status: Int, fine: StringResource): HealthResult = when (lightOf(status)) {
        HealthLight.GOOD -> good(fine)
        HealthLight.LOOK -> result(HealthLight.LOOK, Res.string.health_refused, status)
        else -> result(HealthLight.BAD, Res.string.health_server_trouble, status)
    }

    private suspend fun sources(health: SourcesHealth): HealthResult = HealthResult(
        health.light,
        listOfNotNull(
            when {
                health.total == 0 -> getString(Res.string.health_sources_none)
                health.light == HealthLight.GOOD -> getString(Res.string.health_sources_ok, health.total)
                else -> null
            },
            names(health.failed)?.let { getString(Res.string.health_sources_failed, it) },
            names(health.old)?.let { getString(Res.string.health_sources_old, it) },
        ).joinToString("\n"),
    )

    /** Names are the user's own; a link somebody put there as the name stays out. */
    private fun names(all: List<String>): String? = all.map { if ("://" in it || it.isBlank()) "?" else it }
        .takeIf { it.isNotEmpty() }?.let { list -> list.take(4).joinToString(", ") + if (list.size > 4) " +${list.size - 4}" else "" }

    internal suspend fun vpnResult(verdict: String?): HealthResult = when (verdict) {
        "PROTECTED" -> good(Res.string.health_vpn_ok)
        "OFF" -> result(HealthLight.OFF, Res.string.health_vpn_off)
        "OTHER_VPN" -> good(Res.string.health_vpn_other)
        "SAME_ADDRESS" -> bad(Res.string.health_vpn_same)
        "NOT_COMPARED" -> result(HealthLight.LOOK, Res.string.health_vpn_unsure)
        else -> bad(Res.string.health_vpn_down)
    }

    private suspend fun good(text: StringResource) = result(HealthLight.GOOD, text)
    private suspend fun bad(text: StringResource) = result(HealthLight.BAD, text)
    private suspend fun result(light: HealthLight, text: StringResource, vararg args: Any) = HealthResult(light, getString(text, *args))
}
