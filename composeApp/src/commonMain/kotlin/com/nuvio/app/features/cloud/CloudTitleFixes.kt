package com.nuvio.app.features.cloud

import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlin.concurrent.Volatile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The titles picked by hand for cloud items, which count more than what was looked up. Kept on this device. */
internal object CloudTitleFixes {
    private const val FILE = "cloud_title_fixes.json"
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    @Volatile private var loaded = false
    private val fixes = MutableStateFlow<Map<String, CloudTitle>>(emptyMap())

    suspend fun load() {
        if (!loaded) lock.withLock { read() }
    }

    private fun read() {
        if (loaded) return
        fixes.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)
            ?.let { runCatching { json.decodeFromString<Map<String, CloudTitle>>(it) }.getOrNull() }.orEmpty()
        loaded = true
    }

    suspend fun saved(): Map<String, CloudTitle> = lock.withLock { read(); fixes.value }

    /** Adds the picks of a backup; what was picked here stays. */
    suspend fun add(saved: Map<String, CloudTitle>): Boolean = lock.withLock {
        read()
        val all = saved + fixes.value
        if (all == fixes.value) return@withLock false
        fixes.value = all
        LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(all))
        true
    }

    /** For the item itself, or else for everything called the same. */
    fun titleOf(itemKey: String, nameKey: String?): CloudTitle? = fixes.value.titleOf(itemKey, nameKey)

    /** [title] null goes back to what is looked up. */
    suspend fun set(itemKeys: Collection<String>, nameKeys: Collection<String>, title: CloudTitle?) = lock.withLock {
        read()
        val changed = fixes.value.changed(itemKeys, nameKeys, title)
        fixes.value = changed
        runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(changed)) }
        Unit
    }

    internal fun Map<String, CloudTitle>.titleOf(itemKey: String, nameKey: String?): CloudTitle? =
        this["item:$itemKey"] ?: nameKey?.let { this["name:$it"] }

    internal fun Map<String, CloudTitle>.changed(
        itemKeys: Collection<String>,
        nameKeys: Collection<String>,
        title: CloudTitle?,
    ): Map<String, CloudTitle> {
        val keys = (itemKeys.map { "item:$it" } + nameKeys.map { "name:$it" }).toSet()
        return if (title == null) this - keys else this + keys.associateWith { title }
    }
}
