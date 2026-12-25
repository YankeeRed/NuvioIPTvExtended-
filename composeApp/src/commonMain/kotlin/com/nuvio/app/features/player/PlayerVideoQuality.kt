package com.nuvio.app.features.player

import kotlin.math.roundToInt

/** One picture quality of the stream playing now. Sizes and [bitrate] are 0 when it doesn't say. */
data class PlayerVideoQuality(val id: String, val width: Int, val height: Int, val bitrate: Int)

/** The [qualities] a stream offers, best first. A plain video file has one, or none it can name. */
data class PlayerVideoQualities(
    val qualities: List<PlayerVideoQuality> = emptyList(),
    /** The one that is fixed; null while the engine changes it with the connection. */
    val chosenId: String? = null,
    /** Whether the engine can change it with the connection. */
    val automatic: Boolean = true,
)

internal fun List<PlayerVideoQuality>.bestFirst(): List<PlayerVideoQuality> =
    sortedWith(compareByDescending<PlayerVideoQuality> { it.height }.thenByDescending { it.bitrate })

/** "1080p", also for a wide film whose black bars were cut off (1920 × 800); null without a size. */
internal fun videoSizeLabel(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val lines = maxOf(minOf(width, height), (maxOf(width, height) * 9f / 16f).roundToInt())
    val standard = listOf(4320, 2160, 1440, 1080, 720, 576, 480, 360, 240, 144)
    return when (val nearest = standard.firstOrNull { lines >= it * 0.93f && lines <= it * 1.08f } ?: lines) {
        4320 -> "8K"
        2160 -> "4K"
        else -> "${nearest}p"
    }
}

/** "5.2 Mbps"; null when unknown. */
internal fun bitrateLabel(bitsPerSecond: Int): String? {
    if (bitsPerSecond <= 0) return null
    val tenths = (bitsPerSecond / 100_000f).roundToInt()
    return if (tenths < 10) "${(bitsPerSecond / 1000f).roundToInt()} kbps" else "${tenths / 10}.${tenths % 10} Mbps"
}
