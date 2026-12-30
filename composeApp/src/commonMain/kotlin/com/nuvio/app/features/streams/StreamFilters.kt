package com.nuvio.app.features.streams

import androidx.compose.runtime.mutableStateMapOf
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
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What the source list can be narrowed down by, in the order the sheet shows it. */
internal enum class StreamFilterGroup { RESOLUTION, DUB, LANGUAGE, SOURCE, PACK, VIDEO, AUDIO, CODEC, SIZE }

/** An option for sources whose name doesn't say, so they can be kept as well as hidden. */
internal const val STREAM_FILTER_UNKNOWN = "?"

/** What a source says about its voices. Mostly for anime, where "English" alone can mean the subtitles. */
internal const val STREAM_FILTER_ENGLISH_DUB = "English dub"
internal const val STREAM_FILTER_DUAL_AUDIO = "Dual audio"
internal const val STREAM_FILTER_SUBBED = "Subbed"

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
    val text = streamFilterText(stream)
    val flags = LANGUAGE_FLAGS.filterKeys { it in text }.values
    val spoken = (facts.languages.filter { it != DebridStreamLanguage.UNKNOWN } + flags).toSet()
    val languages = spoken.map { it.label }.toSet()
    val codec = facts.encode.takeIf { it != DebridStreamEncode.UNKNOWN } ?: when {
        dottedHevc.containsMatchIn(text) -> DebridStreamEncode.HEVC
        dottedAvc.containsMatchIn(text) -> DebridStreamEncode.AVC
        else -> null
    }
    val bytes = facts.size ?: smartDownloadSizeBytes(null, listOf(stream.name, stream.title, stream.description))
    return mapOf(
        StreamFilterGroup.RESOLUTION to setOf(facts.resolution.label.takeIf { facts.resolution != DebridStreamResolution.UNKNOWN } ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.DUB to setOf(streamDub(text, spoken) ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.LANGUAGE to languages.ifEmpty { UNKNOWN_ONLY },
        StreamFilterGroup.SOURCE to setOf(facts.quality.label.takeIf { facts.quality != DebridStreamQuality.UNKNOWN } ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.PACK to setOf(streamPackKind(stream) ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.VIDEO to video,
        StreamFilterGroup.AUDIO to audio.ifEmpty { UNKNOWN_ONLY },
        StreamFilterGroup.CODEC to setOf(codec?.label ?: STREAM_FILTER_UNKNOWN),
        StreamFilterGroup.SIZE to setOf(
            if (bytes == null || bytes <= 0L) STREAM_FILTER_UNKNOWN
            else STREAM_FILTER_SIZES_GB.last { bytes >= it * BYTES_PER_GB }.toString(),
        ),
    )
}

internal fun streamFilterText(stream: StreamItem): String {
    val resolve = stream.clientResolve
    return listOfNotNull(
        stream.name, stream.title, stream.description, stream.behaviorHints.filename, stream.debridCacheStatus?.cachedName,
        resolve?.torrentName, resolve?.filename, resolve?.stream?.raw?.torrentName, resolve?.stream?.raw?.filename,
    ).joinToString(" ")
}

/** A dub of another language ("Hindi Dubbed") isn't an English one; one that names no language is taken as English. */
private fun streamDub(text: String, languages: Set<DebridStreamLanguage>): String? = when {
    dualAudio.containsMatchIn(text) || dualWord.containsMatchIn(text) -> STREAM_FILTER_DUAL_AUDIO
    englishDub.containsMatchIn(text) -> STREAM_FILTER_ENGLISH_DUB
    dubbed.containsMatchIn(text) ->
        STREAM_FILTER_ENGLISH_DUB.takeIf { DebridStreamLanguage.EN in languages || languages.all { it in NOT_A_DUB_LANGUAGE } }
    subbed.containsMatchIn(text) -> STREAM_FILTER_SUBBED
    else -> null
}

/** Any of the options picked in a group, and every group with a pick. */
internal fun StreamTags.passes(picked: StreamTags): Boolean =
    picked.all { (group, options) -> options.isEmpty() || this[group].orEmpty().any { it in options } }

/** Every option of the groups Smart downloads can prefer. Size has its own setting there. */
internal fun streamPreferenceOptions(): Map<StreamFilterGroup, List<String>> =
    OPTION_ORDER.filterKeys { it != StreamFilterGroup.SIZE }
        .mapValues { (_, options) -> options.filter { it != DebridStreamEncode.UNKNOWN.label } }

/** The options worth showing: those [tags] have, plus the ones picked. A group with one option does nothing. */
internal fun streamFilterOptions(tags: List<StreamTags>, picked: StreamTags): Map<StreamFilterGroup, List<String>> =
    StreamFilterGroup.entries.associateWith { group ->
        val present = tags.flatMapTo(mutableSetOf()) { it[group].orEmpty() }
        val options = present + picked[group].orEmpty()
        if (options.size < 2 && picked[group].isNullOrEmpty()) emptyList()
        else options.sortedBy { option -> OPTION_ORDER.getValue(group).indexOf(option).let { if (it < 0) Int.MAX_VALUE else it } }
    }.filterValues { it.isNotEmpty() }

@Serializable
internal data class SavedStreamFilters(
    val picked: Map<StreamFilterGroup, Set<String>> = emptyMap(),
    /** The one add-on whose sources are shown; null for all of them. */
    val provider: String? = null,
)

/**
 * The filters picked in a source list. Each profile's stay as they are, also after the app was
 * closed, until they are changed or cleared by hand. Automatic playback doesn't look at them.
 */
internal object StreamFilters {
    private val json = Json { ignoreUnknownKeys = true }
    private val byProfile = mutableStateMapOf<Int, SavedStreamFilters>()

    private var saved: SavedStreamFilters
        get() {
            val profile = ProfileRepository.activeProfileId
            return byProfile[profile] ?: load(profile).also { byProfile[profile] = it }
        }
        set(value) {
            val profile = ProfileRepository.activeProfileId
            byProfile[profile] = value
            runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, file(profile), json.encodeToString(value)) }
        }

    val picked: StreamTags get() = saved.picked

    /** Picked in the row of add-ons. An episode this add-on has nothing for shows all of them. */
    var provider: String?
        get() = saved.provider
        set(value) {
            if (value != saved.provider) saved = saved.copy(provider = value)
        }

    private fun file(profile: Int) = "stream_filters_$profile.json"

    private fun load(profile: Int): SavedStreamFilters = runCatching {
        LiveTvFiles.readSmall(LiveTvDirs.STATE, file(profile))?.let { json.decodeFromString<SavedStreamFilters>(it) }
    }.getOrNull() ?: SavedStreamFilters()

    /** The active profile's filters, for a backup. */
    fun kept(): SavedStreamFilters = saved

    /** Takes a backup's filters when none are picked here. */
    fun restore(filters: SavedStreamFilters): Boolean {
        if (saved != SavedStreamFilters() || filters == saved) return false
        saved = filters
        return true
    }

    /** Drops what is in memory, as closing the app does. */
    internal fun reload() = byProfile.clear()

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
        saved = saved.copy(picked = if (changed.isEmpty()) picked - group else picked + (group to changed))
    }

    fun clear() {
        saved = saved.copy(picked = emptyMap())
    }

    fun apply(streams: List<StreamItem>, picked: StreamTags = this.picked): List<StreamItem> =
        if (picked.isEmpty()) streams
        else {
            // Statistics and errors of an add-on have no quality or language to match, so filters leave them alone.
            val kept = streams.filter { it.isNotice || tags(it).passes(picked) }
            if (kept.all { it.isNotice } && streams.any { !it.isNotice }) emptyList() else kept
        }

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
private const val WORD_START = "(?:^|[^A-Za-z0-9])"
private const val WORD_END = "(?=$|[^A-Za-z0-9])"
private val dualAudio = Regex("$WORD_START(?:dual|multi)[ ._-]*audios?$WORD_END", RegexOption.IGNORE_CASE)
/** On its own only in capitals, as releases write it, so a title with the word isn't read as one. */
private val dualWord = Regex("${WORD_START}DUAL$WORD_END")
private val englishDub = Regex("$WORD_START(?:eng?|english)[ ._-]*(?:dub|dubs|dubbed)$WORD_END", RegexOption.IGNORE_CASE)
private val dubbed = Regex("$WORD_START(?:dub|dubs|dubbed)$WORD_END", RegexOption.IGNORE_CASE)
private val subbed = Regex("$WORD_START(?:(?:eng?|english)[ ._-]*subs?|sub|subbed|softsubs?|hardsubs?)$WORD_END", RegexOption.IGNORE_CASE)
private val dottedHevc = Regex("${WORD_START}[hx][. ]?265$WORD_END", RegexOption.IGNORE_CASE)
private val dottedAvc = Regex("${WORD_START}[hx][. ]?264$WORD_END", RegexOption.IGNORE_CASE)
private val NOT_A_DUB_LANGUAGE = setOf(DebridStreamLanguage.JA, DebridStreamLanguage.MULTI)
/** Addons such as Torrentio name the languages by flag only. */
private val LANGUAGE_FLAGS = mapOf(
    "🇬🇧" to DebridStreamLanguage.EN, "🇺🇸" to DebridStreamLanguage.EN, "🇯🇵" to DebridStreamLanguage.JA,
    "🇮🇳" to DebridStreamLanguage.HI, "🇮🇹" to DebridStreamLanguage.IT, "🇪🇸" to DebridStreamLanguage.ES,
    "🇫🇷" to DebridStreamLanguage.FR, "🇩🇪" to DebridStreamLanguage.DE, "🇵🇹" to DebridStreamLanguage.PT,
    "🇧🇷" to DebridStreamLanguage.PT, "🇵🇱" to DebridStreamLanguage.PL, "🇨🇿" to DebridStreamLanguage.CS,
    "🇲🇽" to DebridStreamLanguage.LA, "🇰🇷" to DebridStreamLanguage.KO, "🇨🇳" to DebridStreamLanguage.ZH,
)
private val OPTION_ORDER: Map<StreamFilterGroup, List<String>> = mapOf(
    StreamFilterGroup.RESOLUTION to DebridStreamResolution.defaultOrder.map { it.label },
    StreamFilterGroup.DUB to listOf(STREAM_FILTER_ENGLISH_DUB, STREAM_FILTER_DUAL_AUDIO, STREAM_FILTER_SUBBED),
    StreamFilterGroup.LANGUAGE to DebridStreamLanguage.entries.map { it.label },
    StreamFilterGroup.SOURCE to DebridStreamQuality.defaultOrder.map { it.label },
    StreamFilterGroup.PACK to listOf(STREAM_FILTER_SEASON_PACK, STREAM_FILTER_SINGLE_EPISODE),
    StreamFilterGroup.VIDEO to listOf(DOLBY_VISION, DebridStreamVisualTag.HDR.label) + OTHER_VIDEO.map { it.label } + DebridStreamVisualTag.SDR.label,
    StreamFilterGroup.AUDIO to DebridStreamAudioTag.defaultOrder.map { it.label } + DebridStreamAudioChannel.defaultOrder.map { it.label },
    StreamFilterGroup.CODEC to DebridStreamEncode.defaultOrder.map { it.label },
    StreamFilterGroup.SIZE to STREAM_FILTER_SIZES_GB.map { it.toString() },
)
