package com.nuvio.app.features.streams.quality

import com.nuvio.app.features.debrid.DebridStreamMetadata
import com.nuvio.app.features.debrid.DebridStreamPreferences
import com.nuvio.app.features.downloads.smartDownloadSizeBytes
import com.nuvio.app.features.livetv.sync.LiveTvDriveHttp
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The biggest source to use on mobile data; 0 is no limit. */
internal data class MobileDataLimit(val height: Int = 0, val sizeGb: Int = 0) {
    val isOn: Boolean get() = height > 0 || sizeGb > 0

    /** One that doesn't say how big it is counts as fitting. */
    fun fits(stream: StreamItem): Boolean {
        if (stream.isNotice) return true
        val facts = DebridStreamMetadata.facts(stream, DebridStreamPreferences())
        if (height > 0 && facts.resolution.value > height) return false
        if (sizeGb <= 0) return true
        val bytes = facts.size ?: smartDownloadSizeBytes(stream.behaviorHints.videoSize, listOf(stream.name, stream.title, stream.description))
        return bytes == null || bytes <= sizeGb * 1_073_741_824L
    }

    /** Only what fits; everything when nothing does, so there is always something to play. */
    fun keep(streams: List<StreamItem>): List<StreamItem> {
        if (!isOn) return streams
        val fitting = streams.filter(::fits)
        return if (fitting.any { !it.isNotice }) fitting else streams
    }

    /** [known]: what [fits] said before, for a list that is gone through again with every source that arrives. */
    fun keepInGroups(groups: List<AddonStreamGroup>, known: MutableMap<StreamItem, Boolean> = mutableMapOf()): List<AddonStreamGroup> {
        if (!isOn) return groups
        val fitting = groups.map { group -> group.copy(streams = group.streams.filter { known.getOrPut(it) { fits(it) } }) }
        return if (fitting.any { group -> group.streams.any { !it.isNotice } }) fitting else groups
    }
}

/** Playback › Stream selection › On mobile data. Kept on the phone, like the Quality rules. */
internal object ConnectionQuality {
    private const val KEY_HEIGHT = "stream_mobile_height"
    private const val KEY_SIZE = "stream_mobile_size_gb"
    val HEIGHTS = listOf(0, 1080, 720, 480)
    val SIZES_GB = listOf(0, 1, 2, 4, 8, 15)

    /** Set by Android. */
    var onMobileData: () -> Boolean = { false }

    private var loaded = false
    private val _limit = MutableStateFlow(MobileDataLimit())
    val limit: StateFlow<MobileDataLimit> get() { ensureLoaded(); return _limit.asStateFlow() }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            _limit.value = MobileDataLimit(
                height = LiveTvDriveHttp.getString(KEY_HEIGHT)?.toIntOrNull()?.takeIf { it in HEIGHTS } ?: 0,
                sizeGb = LiveTvDriveHttp.getString(KEY_SIZE)?.toIntOrNull()?.takeIf { it in SIZES_GB } ?: 0,
            )
        }
    }

    fun set(limit: MobileDataLimit) {
        ensureLoaded()
        _limit.value = limit
        LiveTvDriveHttp.putString(KEY_HEIGHT, limit.height.takeIf { it > 0 }?.toString())
        LiveTvDriveHttp.putString(KEY_SIZE, limit.sizeGb.takeIf { it > 0 }?.toString())
    }

    /** The limit that counts right now: none on Wi-Fi. */
    fun now(): MobileDataLimit {
        ensureLoaded()
        return _limit.value.takeIf { it.isOn && runCatching { onMobileData() }.getOrDefault(false) } ?: MobileDataLimit()
    }
}
