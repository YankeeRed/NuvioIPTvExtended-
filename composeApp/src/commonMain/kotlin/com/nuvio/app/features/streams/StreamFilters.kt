package com.nuvio.app.features.streams

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.debrid.DebridStreamAudioChannel
import com.nuvio.app.features.debrid.DebridStreamAudioTag
import com.nuvio.app.features.debrid.DebridStreamEncode
import com.nuvio.app.features.debrid.DebridStreamLanguage
import com.nuvio.app.features.debrid.DebridStreamMetadata
import com.nuvio.app.features.debrid.DebridStreamPreferences
import com.nuvio.app.features.debrid.DebridStreamQuality
import com.nuvio.app.features.debrid.DebridStreamResolution
import com.nuvio.app.features.debrid.DebridStreamVisualTag
import com.nuvio.app.features.downloads.smartDownloadSizeBytes

/** What the source list can be narrowed down by, in the order the sheet shows it. */
internal enum class StreamFilterGroup { RESOLUTION, LANGUAGE, SOURCE, VIDEO, AUDIO, CODEC, SIZE }

/** An option for sources whose name doesn't say, so they can be kept as well as hidden. */
internal const val STREAM_FILTER_UNKNOWN = "?"

/** Size options, by their lower limit in GB. */
internal val STREAM_FILTER_SIZES_GB = listOf(0, 2, 5, 10, 20)

internal typealias StreamTags = Map<StreamFilterGroup, Set<String>>

/** The options [stream] falls under, read from what its source says and its file name. */
internal fun streamFilterTags(stream: StreamItem): StreamTags {
    val facts = DebridStreamMetadata.facts(stream, DebridStreamPreferences())
    val dolbyVision = facts.visualTags.any {
        it == DebridStreamVisualTag.DV || it == DebridStreamVisualTag.DV_ONLY || it == DebridStreamVisualTag.HDR_DV
    }
    val hdr = facts.visualTags.any {
        it == DebridStreamVisualTag.HDR || it == DebridStreamVisualTag.HDR10 || it == DebridStreamVisualTag.HDR10_PLUS ||
            it == DebridStreamVisualTag.HLG
    }
    val video = buildSet {
        if (dolbyVision) add(DOLBY_VISION)
        if (hdr) add(DebridStreamVisualTag.HDR.label)
        if (!dolbyVision && !hdr) add(DebridStreamVisualTag.SDR.label)
        facts.visualTags.filter { it in OTHER_VIDEO }.forEach { add(it.label) }
    }
    val audio = (
        facts.audioTags.filter { it != DebridStreamAudioTag.UNKNOWN }.map { it.label } +
            facts.audioChannels.filter { it != DebridStreamAudioChannel.UNKNOWN }.map { it.label }
        ).toSet()
    val languages = facts.languages.filter { it != DebridStreamLanguage.UNKNOWN }.map { it.label }.toSet()
    val bytes = facts.size ?: smartDownloadSizeBytes(null, listOf(stream.name, stream.title, stream.description))
    return mapOf(
        StreamFilterGroup.RESOLUTION to setOf(facts.resolution.label.takeIf { facts.resolution != DebridStreamResolution.UNKNOWN } ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.LANGUAGE to languages.ifEmpty { UNKNOWN_ONLY },
        StreamFilterGroup.SOURCE to setOf(facts.quality.label.takeIf { facts.quality != DebridStreamQuality.UNKNOWN } ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.VIDEO to video,
        StreamFilterGroup.AUDIO to audio.ifEmpty { UNKNOWN_ONLY },
        StreamFilterGroup.CODEC to setOf(facts.encode.label.takeIf { facts.encode != DebridStreamEncode.UNKNOWN } ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.SIZE to setOf(
            if (bytes == null || bytes <= 0L) STREAM_FILTER_UNKNOWN
            else STREAM_FILTER_SIZES_GB.last { bytes >= it * BYTES_PER_GB }.toString(),
        ),
    )
}

/** Any of the options picked in a group, and every group with a pick. */
internal fun StreamTags.passes(picked: StreamTags): Boolean =
    picked.all { (group, options) -> options.isEmpty() || this[group].orEmpty().any { it in options } }

/** The options worth showing: those [tags] have, plus the ones picked. A group with one option does nothing. */
internal fun streamFilterOptions(tags: List<StreamTags>, picked: StreamTags): Map<StreamFilterGroup, List<String>> =
    StreamFilterGroup.entries.associateWith { group ->
        val present = tags.flatMapTo(mutableSetOf()) { it[group].orEmpty() }
        val options = present + picked[group].orEmpty()
        if (options.size < 2 && picked[group].isNullOrEmpty()) emptyList()
        else options.sortedBy { option -> OPTION_ORDER.getValue(group).indexOf(option).let { if (it < 0) Int.MAX_VALUE else it } }
    }.filterValues { it.isNotEmpty() }

/**
 * The filters picked in a source list. They stay while the app is open, so picking sources for
 * several episodes doesn't mean setting them again. Automatic playback doesn't look at them.
 */
internal object StreamFilters {
    var picked: StreamTags by mutableStateOf(emptyMap())
        private set

    val count: Int get() = picked.values.sumOf { it.size }

    // Reading a source's name is slow enough to notice in a list of hundreds.
    private val known = HashMap<StreamItem, StreamTags>()

    fun tags(stream: StreamItem): StreamTags {
        if (known.size > MAX_KNOWN) known.clear()
        return known.getOrPut(stream) { streamFilterTags(stream) }
    }

    fun toggle(group: StreamFilterGroup, option: String) {
        val options = picked[group].orEmpty()
        val changed = if (option in options) options - option else options + option
        picked = if (changed.isEmpty()) picked - group else picked + (group to changed)
    }

    fun clear() {
        picked = emptyMap()
    }

    fun apply(streams: List<StreamItem>, picked: StreamTags = this.picked): List<StreamItem> =
        if (picked.isEmpty()) streams else streams.filter { tags(it).passes(picked) }

    fun applyToGroups(groups: List<AddonStreamGroup>, picked: StreamTags = this.picked): List<AddonStreamGroup> =
        if (picked.isEmpty()) groups else groups.map { it.copy(streams = apply(it.streams, picked)) }

    private const val MAX_KNOWN = 3_000
}

private const val DOLBY_VISION = "Dolby Vision"
private const val BYTES_PER_GB = 1_073_741_824L
private val UNKNOWN_ONLY = setOf(STREAM_FILTER_UNKNOWN)
private val OTHER_VIDEO = listOf(
    DebridStreamVisualTag.HDR10_PLUS, DebridStreamVisualTag.TEN_BIT, DebridStreamVisualTag.IMAX,
    DebridStreamVisualTag.THREE_D, DebridStreamVisualTag.AI,
)
private val OPTION_ORDER: Map<StreamFilterGroup, List<String>> = mapOf(
    StreamFilterGroup.RESOLUTION to DebridStreamResolution.defaultOrder.map { it.label },
    StreamFilterGroup.LANGUAGE to DebridStreamLanguage.entries.map { it.label },
    StreamFilterGroup.SOURCE to DebridStreamQuality.defaultOrder.map { it.label },
    StreamFilterGroup.VIDEO to listOf(DOLBY_VISION, DebridStreamVisualTag.HDR.label) + OTHER_VIDEO.map { it.label } + DebridStreamVisualTag.SDR.label,
    StreamFilterGroup.AUDIO to DebridStreamAudioTag.defaultOrder.map { it.label } + DebridStreamAudioChannel.defaultOrder.map { it.label },
    StreamFilterGroup.CODEC to DebridStreamEncode.defaultOrder.map { it.label },
    StreamFilterGroup.SIZE to STREAM_FILTER_SIZES_GB.map { it.toString() },
)
