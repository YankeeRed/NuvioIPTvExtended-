package com.nuvio.app.core.sync

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** [features] to use here; [unsent] when the server has yet to hear of something in them. */
internal class MergedSettings(val features: JsonObject, val unsent: Boolean)

/**
 * Puts the settings of this device and the server's together, one by one. [agreed] is what both had after the last
 * sync: what differs from it here was changed here and stays, everything else comes from the server. What only one of
 * them has stays, as the other may just never have had it; only what was cleared here since is gone.
 *
 * Without [agreed] the server's wins, except for a [preferOwn] group, where what was set here stays.
 */
internal fun mergeSettings(agreed: JsonObject?, own: JsonObject, server: JsonObject, preferOwn: Set<String> = emptySet()): MergedSettings {
    var unsent = false
    fun pick(known: Boolean, before: JsonElement?, here: JsonElement?, there: JsonElement?, keepHere: Boolean, empty: Boolean): JsonElement? = when {
        here.isNothing() && !empty && known && !before.isNothing() && here != before && there == before -> here.also { unsent = true }
        here.isNothing() -> there ?: here
        there.isNothing() -> here.also { unsent = true }
        here == there -> there
        if (known) here != before else keepHere -> here.also { unsent = true }
        else -> there
    }
    val out = LinkedHashMap<String, JsonElement>()
    for (group in server.keys + own.keys) {
        val here = own[group]
        val there = server[group]
        val before = agreed?.get(group)
        val keepHere = group in preferOwn
        if (here is JsonObject && (there == null || there is JsonObject)) {
            val theirs = there?.jsonObject.orEmpty()
            val last = before as? JsonObject
            out[group] = JsonObject((theirs.keys + here.keys).mapNotNull { key -> pick(last != null, last?.get(key), here[key], theirs[key], keepHere, empty = here.isEmpty())?.let { key to it } }.toMap())
        } else pick(before != null, before, here, there, keepHere, empty = true)?.let { out[group] = it }
    }
    return MergedSettings(JsonObject(out), unsent)
}

/** What both have in common now that [own] is here and [server] there. Where they differ it is still what it was. */
internal fun agreedSettings(before: JsonObject?, own: JsonObject, server: JsonObject): JsonObject {
    fun same(old: JsonElement?, here: JsonElement?, there: JsonElement?) = if (here == there) here else old
    return JsonObject(
        (own.keys + server.keys).mapNotNull { group ->
            val here = own[group]
            val there = server[group]
            val last = before?.get(group)
            val now = if (here is JsonObject && there is JsonObject) {
                val old = last as? JsonObject
                JsonObject((here.keys + there.keys).mapNotNull { key -> same(old?.get(key), here[key], there[key])?.let { key to it } }.toMap())
            } else same(last, here, there)
            now?.let { group to it }
        }.toMap(),
    )
}

private fun JsonElement?.isNothing() = this == null || this is JsonPrimitive && contentOrNull.isNullOrBlank()

/** What this device and the server last had in common, for each profile. */
internal object AgreedSettings {
    private const val FILE = "settings_agreed"

    fun of(profileId: Int): JsonObject? = load()["$profileId"] as? JsonObject

    fun keep(profileId: Int, features: JsonObject) = save(load() + ("$profileId" to features))

    /** The account's data goes from this device. Of a group in [stays] the settings stay, so what both had stays as well. */
    fun forget(stays: Set<String> = emptySet()) =
        save(if (stays.isEmpty()) emptyMap() else load().mapValues { (_, features) -> JsonObject((features as? JsonObject).orEmpty().filterKeys { it in stays }) })

    private fun load(): Map<String, JsonElement> =
        runCatching { LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)?.let { Json.parseToJsonElement(it).jsonObject } }.getOrNull().orEmpty()

    private fun save(all: Map<String, JsonElement>) {
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, JsonObject(all).toString()) }
    }
}
