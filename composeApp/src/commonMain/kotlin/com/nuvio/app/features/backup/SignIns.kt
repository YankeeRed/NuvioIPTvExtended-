package com.nuvio.app.features.backup

import co.touchlab.kermit.Logger
import com.nuvio.app.features.anilist.AniListAccount
import com.nuvio.app.features.anilist.AniListAccounts
import com.nuvio.app.features.mdblist.MdbListStoredAuth
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklAuthStorage
import com.nuvio.app.features.simkl.SimklStoredAuthState
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktAuthState
import com.nuvio.app.features.trakt.TraktAuthStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Sign-ins by name. Each is a piece of text only its own service understands. */
internal interface SignInStore {
    val ids: Set<String>

    /** Null when nobody is signed in there. */
    suspend fun read(profileId: Int, id: String): String?

    /** False when somebody is signed in there already; that one stays. */
    suspend fun write(profileId: Int, id: String, text: String): Boolean

    /** After the last [write], when at least one was taken. */
    suspend fun written(profileId: Int) = Unit
}

/** What became of the sign-ins of a backup, by the names people know. */
internal data class SignInsBack(val back: List<String> = emptyList(), val kept: List<String> = emptyList(), val failed: List<String> = emptyList())

/** The names of [ids], each once: YouTube's two are one to the user. */
internal fun signInNames(ids: Collection<String>): List<String> = ids.map { signInName(it) }.distinct()

private fun signInName(id: String): String = when (id) {
    "trakt" -> "Trakt"
    "simkl" -> "Simkl"
    "anilist", "anilist_app" -> "AniList"
    "mdblist" -> "MDBList"
    "youtube" -> "YouTube"
    "youtube_music" -> "YouTube Music"
    "spotify", "spotify_app" -> "Spotify"
    "lastfm" -> "Last.fm"
    "music_keys" -> "Music app keys"
    "webdav" -> "WebDAV"
    "navidrome" -> "Navidrome"
    "google_drive" -> "Google Drive"
    "internet_archive" -> "Internet Archive"
    "media_sources" -> "Music servers"
    else -> id
}

/** The account of the app itself stays out: it is what the backup is fetched with. */
internal class SignInsPart(private val stores: () -> List<SignInStore>) : BackupPart {
    private val log = Logger.withTag("SignIns")
    private val json = Json { ignoreUnknownKeys = true }
    private val _last = MutableStateFlow<SignInsBack?>(null)
    /** What the last restore did. */
    val last: StateFlow<SignInsBack?> = _last.asStateFlow()

    override suspend fun save(profileId: Int): String? {
        var failed: Exception? = null
        val found = buildMap {
            stores().forEach { store ->
                store.ids.forEach { id ->
                    try {
                        store.read(profileId, id)?.let { put(id, it) }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        log.w { "Could not read $id: ${error::class.simpleName}" }
                        failed = error
                    }
                }
            }
        }
        // One that can't be read doesn't keep the others out.
        if (found.isEmpty()) failed?.let { throw it }
        return if (found.isEmpty()) null else json.encodeToString(found)
    }

    override suspend fun restore(profileId: Int, text: String): Boolean {
        val saved = json.decodeFromString<Map<String, String>>(text)
        val back = mutableListOf<String>()
        val kept = mutableListOf<String>()
        val failed = mutableListOf<String>()
        stores().forEach { store ->
            val before = back.size
            store.ids.forEach { id ->
                val one = saved[id] ?: return@forEach
                try {
                    (if (store.write(profileId, id, one)) back else kept) += id
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    log.w { "Could not restore $id: ${error::class.simpleName}" }
                    failed += id
                }
            }
            if (back.size > before) store.written(profileId)
        }
        _last.value = SignInsBack(signInNames(back), signInNames(kept), signInNames(failed))
        return back.isNotEmpty()
    }

    fun forgetLast() { _last.value = null }
}

/** The watch trackers. */
internal object TrackerSignIns : SignInStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Simkl(val about: String? = null, val access: String, val refresh: String? = null)

    override val ids = setOf("trakt", "simkl", "anilist_app", "anilist", "mdblist")

    private fun trakt(profileId: Int): TraktAuthState? =
        TraktAuthStorage.loadPayload(profileId)?.takeIf(String::isNotBlank)?.let { json.decodeFromString<TraktAuthState>(it) }?.takeIf { it.isAuthenticated }

    override suspend fun read(profileId: Int, id: String): String? = when (id) {
        // A sign-in that is half done is of no use elsewhere.
        "trakt" -> trakt(profileId)?.copy(
            deviceCode = null, deviceUserCode = null, deviceVerificationUrl = null, deviceCodeExpiresAtMillis = null, devicePollIntervalSeconds = null,
        )?.let { json.encodeToString(it) }
        "simkl" -> SimklAuthStorage.loadAccessToken()?.takeIf(String::isNotBlank)?.let { access ->
            val about = SimklAuthStorage.loadMetadataPayload()?.takeIf(String::isNotBlank)?.let { json.decodeFromString<SimklStoredAuthState>(it) }
                ?.copy(pendingAuthorizationState = null, pendingAuthorizationStartedAtEpochMs = null)
            json.encodeToString(Simkl(about?.let { json.encodeToString(it) }, access, SimklAuthStorage.loadRefreshToken()))
        }
        "anilist_app" -> { AniListAccounts.load(profileId); AniListAccounts.appId.value }
        "anilist" -> AniListAccounts.load(profileId)?.let { json.encodeToString(it) }
        "mdblist" -> { MdbListTracker.ensureLoaded(); MdbListTracker.store.kept()?.let { json.encodeToString(it) } }
        else -> null
    }

    override suspend fun write(profileId: Int, id: String, text: String): Boolean = when (id) {
        "trakt" -> {
            val saved = json.decodeFromString<TraktAuthState>(text)
            (saved.isAuthenticated && trakt(profileId) == null).also { take ->
                if (take) {
                    TraktAuthStorage.savePayload(profileId, json.encodeToString(saved))
                    TraktAuthRepository.onProfileChanged(profileId)
                }
            }
        }
        "simkl" -> {
            val saved = json.decodeFromString<Simkl>(text)
            SimklAuthStorage.loadAccessToken().isNullOrBlank().also { take ->
                if (take) {
                    SimklAuthStorage.saveMetadataPayload(saved.about ?: json.encodeToString(SimklStoredAuthState()))
                    SimklAuthStorage.saveRefreshToken(saved.refresh)
                    SimklAuthStorage.saveAccessToken(saved.access)
                    SimklAuthRepository.onProfileChanged()
                }
            }
        }
        "anilist_app" -> {
            AniListAccounts.load(profileId)
            (AniListAccounts.appId.value == null).also { if (it) AniListAccounts.saveAppId(text) }
        }
        "anilist" -> AniListAccounts.restore(profileId, json.decodeFromString<AniListAccount>(text))
        "mdblist" -> { MdbListTracker.ensureLoaded(); MdbListTracker.store.restore(json.decodeFromString<MdbListStoredAuth>(text)) }
        else -> false
    }
}

internal val signInsPart = SignInsPart { listOfNotNull(TrackerSignIns, BackupLinks.signIns) }
