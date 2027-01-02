/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.mobilemedia.core.profile.ProtectedProfilePreferences
import com.nuvio.mobilemedia.youtube.AccountScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The sign-ins of Free-Tube and Music, read for a locked backup and put back from one. They never leave otherwise. */
internal object SignInStores {
    /** One encrypted store of a profile. [proof] is there once somebody is signed in, [kept] is what goes along. */
    private class Secure(val name: String, val proof: List<String>, val kept: List<String>)

    private val plain = mapOf("youtube" to "video_accounts", "youtube_music" to "music_accounts", "media_sources" to "media_sources")
    private val secure = mapOf(
        "spotify" to Secure(SpotifyWebStore.STORE, listOf(SpotifyWebStore.COOKIES), listOf(SpotifyWebStore.COOKIES)),
        "spotify_app" to Secure("nuvio_music_spotify", listOf("refresh"), listOf("client", "refresh")),
        "lastfm" to Secure("nuvio_music_lastfm_secure", listOf("session_key"), listOf("username", "session_key", "enabled")),
        "music_keys" to Secure("nuvio_music_clients", listOf("lastfm", "drive", "jamendo"), listOf("lastfm", "lastfm_secret", "drive", "drive_secret", "jamendo")),
        "webdav" to Secure("nuvio_music_webdav", listOf("url"), listOf("url", "user", "password")),
        "navidrome" to Secure("nuvio_music_navidrome", listOf("token"), listOf("url", "user", "token", "salt")),
        "internet_archive" to Secure(InternetArchiveStore.STORE, listOf("sig"), listOf("name", "item", "user", "sig")),
        "google_drive" to Secure("nuvio_music_drive", listOf("refresh_token"), listOf("refresh_token", "email", "folder_id")),
    )

    val ids: Set<String> get() = plain.keys + secure.keys

    private fun plain(app: Context, name: String) = ProtectedProfilePreferences(app, name, "nuvio.$name")

    private fun open(app: Context, profile: Int, store: Secure): SharedPreferences =
        (MusicRuntime.current?.takeIf { it.profile == profile } ?: MusicRuntime(profile, AccountScope(Any()))).musicSecurePreferences.open(app, store.name)

    private fun SharedPreferences.has(store: Secure) = store.proof.any { !getString(it, null).isNullOrBlank() }

    /** Null when nobody is signed in there. */
    fun read(app: Context, profile: Int, id: String): String? {
        plain[id]?.let { return plain(app, it).read(profile)?.takeIf(String::isNotBlank) }
        val store = secure[id] ?: return null
        val held = open(app, profile, store)
        return if (held.has(store)) pack(held.all.filterKeys { it in store.kept }) else null
    }

    /** False when somebody is signed in there already; that one stays. */
    fun write(app: Context, profile: Int, id: String, text: String): Boolean {
        plain[id]?.let { name ->
            val held = plain(app, name)
            if (!held.read(profile).isNullOrBlank()) return false
            held.write(profile, text)
            return true
        }
        val store = secure[id] ?: return false
        val held = open(app, profile, store)
        if (held.has(store)) return false
        val edit = held.edit()
        unpack(text).filterKeys { it in store.kept }.forEach { (name, value) ->
            if (value is Boolean) edit.putBoolean(name, value) else edit.putString(name, value.toString())
        }
        check(edit.commit()) { "Not saved" }
        return true
    }

    /** Words and switches; nothing else is kept in these stores. */
    fun pack(values: Map<String, Any?>): String = buildJsonObject {
        values.forEach { (name, value) -> if (value is Boolean) put(name, value) else if (value is String) put(name, value) }
    }.toString()

    fun unpack(text: String): Map<String, Any> = (Json.parseToJsonElement(text) as? JsonObject).orEmpty().mapNotNull { (name, value) ->
        val one = value as? JsonPrimitive ?: return@mapNotNull null
        name to (if (one.isString) one.content else one.booleanOrNull ?: return@mapNotNull null)
    }.toMap()
}
