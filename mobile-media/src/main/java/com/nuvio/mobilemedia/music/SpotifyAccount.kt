/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/** A playlist, or a podcast ([show], made by [by]), in somebody's Spotify account. */
internal data class SpotifyList(val id: String, val name: String, val songs: Int?, val cover: String? = null, val show: Boolean = false, val by: String = "")

internal enum class SpotifyProblem { SIGN_IN, REFUSED, OFFLINE, NOT_FOUND }

internal data class SpotifyState(
    val clientId: String = "", val signedIn: Boolean = false, val busy: Boolean = false, val lists: List<SpotifyList>? = null, val problem: SpotifyProblem? = null,
    /** Podcasts and playlists that could not be brought over. */
    val missed: List<String> = emptyList(),
)

/** What Spotify's answers hold. The names of 2025 and those of 2026 are both read. */
internal object SpotifyAnswers {
    private val json = Json { ignoreUnknownKeys = true }

    fun root(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject

    fun lists(page: JsonObject): List<SpotifyList> = page.items().mapNotNull { list ->
        val id = list.text("id").ifBlank { return@mapNotNull null }
        val count = ((list["items"] as? JsonObject) ?: (list["tracks"] as? JsonObject))?.get("total") as? JsonPrimitive
        SpotifyList(id, list.text("name").ifBlank { "Spotify" }, count?.intOrNull, (list["images"] as? JsonArray)?.firstOrNull().let { (it as? JsonObject)?.text("url") })
    }

    fun tracks(page: JsonObject): List<ImportTrack> = page.items().mapNotNull { row ->
        val track = row["item"] as? JsonObject ?: row["track"] as? JsonObject ?: return@mapNotNull null
        if (track.text("type") == "episode") return@mapNotNull null
        val artists = (track["artists"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("name")?.takeIf(String::isNotBlank) }
        val title = track.text("name")
        if (title.isBlank() || artists.isEmpty()) null
        else ImportTrack(title, artists.joinToString(", "), (track["album"] as? JsonObject)?.text("name").orEmpty(),
            (track["duration_ms"] as? JsonPrimitive)?.longOrNull?.let { (it / 1000).toInt() })
    }

    fun next(page: JsonObject): String? = page.text("next").takeIf { it.startsWith("https://api.spotify.com/") }

    fun JsonObject.text(name: String): String = (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.items(): List<JsonObject> = (this["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
}

/**
 * Reads playlists from the person's Spotify account. Spotify lets an unapproved app in for five people at most, so
 * everybody uses a Client ID of their own. Nothing is played from Spotify.
 */
internal class SpotifyAccountStore(private val library: MusicRuntime) {
    private class Refused(val code: Int) : IOException("Spotify answered $code")

    private val scope = CoroutineScope(library.job + Dispatchers.IO)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val _state = MutableStateFlow(SpotifyState())
    val state: StateFlow<SpotifyState> = _state.asStateFlow()
    private var store: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (store != null) return
        val opened = library.musicSecurePreferences.open(context, "nuvio_music_spotify")
        store = opened
        _state.value = SpotifyState(opened.getString(CLIENT, "").orEmpty(), opened.getString(REFRESH, null) != null)
    }

    /** Opens Spotify's sign-in page in the browser. False when there is no browser. */
    fun signIn(context: Context, clientId: String): Boolean {
        init(context)
        val id = clientId.trim()
        val verifier = random(64)
        val asked = random(16)
        store?.edit()?.putString(CLIENT, id)?.putString(VERIFIER, verifier)?.putString(ASKED, asked)?.apply()
        _state.update { it.copy(clientId = id, problem = null) }
        val page = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("response_type", "code").appendQueryParameter("client_id", id).appendQueryParameter("redirect_uri", REDIRECT)
            .appendQueryParameter("scope", SCOPES).appendQueryParameter("code_challenge_method", "S256").appendQueryParameter("code_challenge", challenge(verifier))
            .appendQueryParameter("state", asked).build()
        return runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Spotify sent the browser back to the app. */
    fun answered(context: Context, link: Uri) {
        init(context)
        val kept = store ?: return
        val verifier = kept.getString(VERIFIER, null)
        if (verifier == null || link.getQueryParameter("state") != kept.getString(ASKED, null)) return
        kept.edit().remove(VERIFIER).remove(ASKED).apply()
        val code = link.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            _state.update { it.copy(problem = SpotifyProblem.SIGN_IN) }
            return
        }
        scope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            val ok = runCatching {
                token(FormBody.Builder().add("grant_type", "authorization_code").add("code", code).add("redirect_uri", REDIRECT)
                    .add("client_id", _state.value.clientId).add("code_verifier", verifier).build())
            }.isSuccess
            _state.update { it.copy(busy = false, signedIn = ok, problem = if (ok) null else SpotifyProblem.SIGN_IN) }
            if (ok) loadLists()
        }
    }

    fun loadLists() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        scope.launch {
            guarded {
                val lists = pages("https://api.spotify.com/v1/me/playlists?limit=50", SpotifyAnswers::lists)
                _state.update { it.copy(lists = lists) }
            }
        }
    }

    /** Reads the songs of [chosen] ([LIKED_ID] is Liked songs) and hands them over. */
    fun import(chosen: List<SpotifyList>) {
        if (_state.value.busy || chosen.isEmpty()) return
        _state.update { it.copy(busy = true, problem = null) }
        scope.launch {
            guarded {
                var refused: IOException? = null
                for (list in chosen) {
                    try {
                        val tracks = pages(if (list.id == LIKED_ID) "https://api.spotify.com/v1/me/tracks?limit=50" else "https://api.spotify.com/v1/playlists/${list.id}/items?limit=50",
                            SpotifyAnswers::tracks)
                        library.musicImport.add(listOf(ImportList(if (list.id == LIKED_ID) MusicImportFiles.LIKED else list.name, tracks)))
                    } catch (closed: Refused) {
                        // Spotify only opens playlists of one's own; the others still come.
                        if (closed.code == 401) throw closed
                        refused = closed
                    }
                }
                refused?.let { throw it }
            }
        }
    }

    fun signOut() {
        store?.edit()?.remove(REFRESH)?.remove(ACCESS)?.remove(UNTIL)?.apply()
        _state.update { SpotifyState(it.clientId) }
    }

    private suspend fun guarded(work: suspend () -> Unit) {
        val problem = try {
            work()
            null
        } catch (stopped: kotlinx.coroutines.CancellationException) {
            throw stopped
        } catch (refused: Refused) {
            if (refused.code == 401 || refused.code == 400) { signOut(); SpotifyProblem.SIGN_IN } else SpotifyProblem.REFUSED
        } catch (_: Exception) {
            SpotifyProblem.OFFLINE
        }
        _state.update { it.copy(busy = false, problem = problem) }
    }

    private suspend fun <T> pages(first: String, read: (JsonObject) -> List<T>): List<T> = withContext(Dispatchers.IO) {
        val all = mutableListOf<T>()
        var link: String? = first
        var count = 0
        while (link != null && count++ < 400) {
            val page = get(link)
            all += read(page)
            link = SpotifyAnswers.next(page)
        }
        all
    }

    private suspend fun get(link: String): JsonObject {
        repeat(4) {
            http.newCall(Request.Builder().url(link).header("Authorization", "Bearer ${access()}").build()).execute().use { answer ->
                if (answer.code != 429) {
                    if (!answer.isSuccessful) throw Refused(answer.code)
                    return SpotifyAnswers.root(answer.body?.string().orEmpty()) ?: throw IOException("Not an answer from Spotify")
                }
                answer.header("Retry-After")?.toLongOrNull() ?: 5L
            }.let { delay(it.coerceIn(1L, 60L) * 1_000L) }
        }
        throw Refused(429)
    }

    private fun access(): String {
        val kept = store ?: throw Refused(401)
        kept.getString(ACCESS, null)?.takeIf { System.currentTimeMillis() < kept.getLong(UNTIL, 0L) }?.let { return it }
        val refresh = kept.getString(REFRESH, null) ?: throw Refused(401)
        return token(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", refresh).add("client_id", _state.value.clientId).build())
    }

    private fun token(form: FormBody): String =
        http.newCall(Request.Builder().url("https://accounts.spotify.com/api/token").post(form).build()).execute().use { answer ->
            if (!answer.isSuccessful) throw Refused(answer.code)
            val root = SpotifyAnswers.root(answer.body?.string().orEmpty()) ?: throw IOException("Not an answer from Spotify")
            fun value(name: String) = (root[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val access = value("access_token") ?: throw IOException("Spotify sent no key")
            store?.edit()?.putString(ACCESS, access)?.putLong(UNTIL, System.currentTimeMillis() + ((value("expires_in")?.toLongOrNull() ?: 3_600L) - 60L) * 1_000L)
                ?.apply { value("refresh_token")?.let { putString(REFRESH, it) } }?.apply()
            access
        }

    private fun random(bytes: Int): String = encode(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    companion object {
        const val REDIRECT = "nuviomusic://spotify"
        const val LIKED_ID = "liked"
        private const val SCOPES = "playlist-read-private playlist-read-collaborative user-library-read"
        private const val CLIENT = "client"
        private const val REFRESH = "refresh"
        private const val ACCESS = "access"
        private const val UNTIL = "until"
        private const val VERIFIER = "verifier"
        private const val ASKED = "asked"

        internal fun challenge(verifier: String): String = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

        private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}

/** Where the browser goes after Spotify's sign-in: takes the answer and brings the app back to the front. */
class SpotifySignInActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent?.data
        // Without an open profile (the app was closed in between) there is nobody to sign in: they try again.
        if (link != null && link.scheme == "nuviomusic") runCatching { library.spotify.answered(applicationContext, link) }
        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
        finish()
    }
}
