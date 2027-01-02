package com.nuvio.app.features.anilist

import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.torrentsearch.TorrentSearchStorage
import io.ktor.http.encodeURLParameter
import io.ktor.http.parseQueryString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class AniListAccount(val token: String, val expiresAtMs: Long, val name: String? = null)

/** Who is signed in to AniList in which profile. AniList signs people in for a year, without a renewal. */
internal object AniListAccounts {
    const val REDIRECT = "nuvioiptv://auth/anilist"
    const val DEVELOPER_PAGE = "https://anilist.co/settings/developer"

    /** All of it shares the encrypted storage of the torrent searches, in places no profile has. */
    private const val PENDING_SLOT = -198
    private const val APP_SLOT = -199
    private const val FIRST_SLOT = -200
    private const val SIGN_IN_MS = 20 * 60_000L
    private val json = Json { ignoreUnknownKeys = true }

    private val _appId = MutableStateFlow<String?>(null)
    private val _accounts = MutableStateFlow<Map<Int, AniListAccount?>>(emptyMap())
    private var appLoaded = false

    /** The number AniList gave the user's own app entry; the same for every profile. */
    val appId: StateFlow<String?> = _appId.asStateFlow()
    val accounts: StateFlow<Map<Int, AniListAccount?>> = _accounts.asStateFlow()

    fun load(profileId: Int = ProfileRepository.activeProfileId): AniListAccount? {
        if (!appLoaded) {
            appLoaded = true
            _appId.value = read(APP_SLOT)
        }
        if (profileId !in _accounts.value) {
            val stored = read(FIRST_SLOT - profileId)?.let { runCatching { json.decodeFromString<AniListAccount>(it) }.getOrNull() }
            _accounts.update { if (profileId in it) it else it + (profileId to stored) }
        }
        return _accounts.value[profileId]?.takeIf { it.expiresAtMs > LiveTvClock.nowMs() }
    }

    fun saveAppId(id: String) {
        appLoaded = true
        _appId.value = id.filter(Char::isDigit).takeIf { it.isNotEmpty() }
        write(APP_SLOT, _appId.value)
    }

    /** Where to sign in; null without an app id. */
    fun startSignIn(profileId: Int = ProfileRepository.activeProfileId): String? {
        load(profileId)
        val id = _appId.value ?: return null
        write(PENDING_SLOT, "$profileId|${LiveTvClock.nowMs()}")
        return "https://anilist.co/api/v2/oauth/authorize?client_id=${id.encodeURLParameter()}&response_type=token"
    }

    /** True when [url] is AniList's answer. It only counts shortly after a sign-in was started here. */
    fun handleCallback(url: String): Boolean {
        val answer = parseAnswer(url) ?: return false
        val (profileId, startedAt) = read(PENDING_SLOT)?.split('|')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 } ?: return true
        write(PENDING_SLOT, null)
        if (LiveTvClock.nowMs() - startedAt !in 0..SIGN_IN_MS || answer.token.isEmpty()) return true
        val account = AniListAccount(answer.token, LiveTvClock.nowMs() + answer.seconds * 1000)
        store(profileId.toInt(), account)
        AniListProgress.signedIn(profileId.toInt())
        return true
    }

    data class Answer(val token: String, val seconds: Long)

    /** Null when [url] is not AniList's answer; an empty token when the user refused. */
    fun parseAnswer(url: String): Answer? {
        val rest = url.trim().takeIf { it.startsWith(REDIRECT, ignoreCase = true) }?.drop(REDIRECT.length) ?: return null
        if (rest.isNotEmpty() && rest[0] !in "/?#") return null
        val values = parseQueryString(rest.substringAfter('#', ""))
        return Answer(values["access_token"].orEmpty(), values["expires_in"]?.toLongOrNull()?.coerceAtLeast(0) ?: (365L * 86_400))
    }

    /** An account from a backup. False when somebody is signed in here, or the sign-in ran out. */
    fun restore(profileId: Int, account: AniListAccount): Boolean {
        if (load(profileId) != null || account.token.isEmpty() || account.expiresAtMs <= LiveTvClock.nowMs()) return false
        store(profileId, account)
        AniListProgress.signedIn(profileId)
        return true
    }

    fun setName(profileId: Int, token: String, name: String) {
        val account = _accounts.value[profileId]?.takeIf { it.token == token } ?: return
        store(profileId, account.copy(name = name))
    }

    /** Only the sign-in [token] belongs to, so a new one isn't lost to a late answer about the old one. */
    fun signOut(profileId: Int, token: String? = null) {
        if (token != null && _accounts.value[profileId]?.token != token) return
        store(profileId, null)
    }

    fun removeProfile(profileId: Int) = store(profileId, null)

    fun clearLocalState() {
        appLoaded = false
        _appId.value = null
        _accounts.value = emptyMap()
    }

    private fun store(profileId: Int, account: AniListAccount?) {
        _accounts.update { it + (profileId to account) }
        write(FIRST_SLOT - profileId, account?.let { json.encodeToString(it) })
    }

    private fun read(slot: Int): String? = runCatching { TorrentSearchStorage.load(slot) }.getOrNull()

    private fun write(slot: Int, text: String?) {
        runCatching { TorrentSearchStorage.save(slot, text) }
    }
}
