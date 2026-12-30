package com.nuvio.app.features.backup

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.sync.putSyncOriginClientId
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.auth
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Where the copies are kept, by the name of a place. */
internal interface BackupStore {
    /** Null when nothing is there. */
    suspend fun read(profileId: Int, place: String): JsonElement?
    suspend fun write(profileId: Int, place: String, value: JsonElement)
}

/**
 * The user's own Nuvio server. It keeps one record of settings for each kind of app ("mobile", "tv"); backups go in records
 * with names of their own beside those, so the server needs no change and no other Nuvio app sees them.
 */
internal object OwnServer : BackupStore {
    private val json = Json { ignoreUnknownKeys = true }

    /** Signed in to a server of one's own. Backups don't go to the public one. */
    fun isUsedBy(state: AuthState): Boolean =
        ServerConfigurationRepository.active.value.isCustom && state is AuthState.Authenticated && !state.isAnonymous

    val isReady: Boolean get() = isUsedBy(AuthRepository.state.value)

    override suspend fun read(profileId: Int, place: String): JsonElement? {
        val rows = json.parseToJsonElement(call("sync_pull_profile_settings_blob", profileId, place) {})
        return (rows as? JsonArray)?.firstOrNull()?.jsonObject?.get("settings_json")?.takeIf { it != JsonNull }
    }

    override suspend fun write(profileId: Int, place: String, value: JsonElement) {
        call("sync_push_profile_settings_blob", profileId, place) {
            put("p_settings_json", value)
            putSyncOriginClientId()
        }
    }

    /** Like the app's other calls to the server, with more time: a backup is far bigger than they are. */
    @OptIn(SupabaseInternal::class)
    private suspend fun call(name: String, profileId: Int, place: String, more: JsonObjectBuilder.() -> Unit): String {
        check(isReady) { "Not signed in" }
        val server = ServerConfigurationRepository.active.value
        val client = SupabaseProvider.client
        val token = checkNotNull(client.auth.currentAccessTokenOrNull()) { "Not signed in" }
        val body = buildJsonObject {
            put("p_profile_id", profileId)
            put("p_platform", place)
            more()
        }
        val response = client.httpClient.httpClient.post("${server.backendUrl.trimEnd('/')}/rest/v1/rpc/$name") {
            timeout {
                requestTimeoutMillis = 180_000
                socketTimeoutMillis = 60_000
            }
            header("apikey", server.publishableKey)
            header("Authorization", "Bearer $token")
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }
        check(response.status.value in 200..299) { "The server answered ${response.status.value}" }
        return response.bodyAsText()
    }
}
