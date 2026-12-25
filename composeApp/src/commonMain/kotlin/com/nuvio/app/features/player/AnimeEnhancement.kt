package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.anime_enhancement_sharpen
import org.jetbrains.compose.resources.stringResource

/** What Anime4K does to the video that is playing (Settings › Playback › Video › Anime enhancement). */
internal data class AnimeEnhancement(val upscale: Boolean = false, val sharpen: Boolean = false) {
    val isActive: Boolean get() = upscale || sharpen
}

/** Read by the libmpv surface; only the full player sets it. */
internal val LocalAnimeEnhancement = compositionLocalOf { AnimeEnhancement() }

/** The upscaler doubles sources up to 1080p. The shader's own condition has the same limit. */
internal const val AnimeUpscaleMaxSourceHeight = 1100

internal fun animeEnhancementFor(
    upscalerEnabled: Boolean,
    sharpenerEnabled: Boolean,
    isAnime: Boolean,
    isHdr: Boolean,
): AnimeEnhancement =
    // Anime4K was made for SDR colours.
    if (!isAnime || isHdr) AnimeEnhancement() else AnimeEnhancement(upscale = upscalerEnabled, sharpen = sharpenerEnabled)

/** "Anime4K · 1080p → 2160p · Sharpen"; null when nothing applies to a video this size. */
internal fun animeEnhancementLabel(enhancement: AnimeEnhancement, videoHeight: Int, sharpen: String): String? {
    val upscaled = enhancement.upscale && videoHeight in 1 until AnimeUpscaleMaxSourceHeight
    if (videoHeight <= 0 || (!upscaled && !enhancement.sharpen)) return null
    return listOfNotNull(
        "Anime4K",
        if (upscaled) "${videoHeight}p → ${videoHeight * 2}p" else null,
        if (enhancement.sharpen) sharpen else null,
    ).joinToString(" · ")
}

/** What the engine has loaded for the current video, for the line under the title. */
internal object ActiveAnimeEnhancement {
    data class Applied(val enhancement: AnimeEnhancement, val videoHeight: Int)

    private val _applied = MutableStateFlow<Applied?>(null)
    val applied: StateFlow<Applied?> = _applied.asStateFlow()

    fun set(enhancement: AnimeEnhancement, videoHeight: Int) {
        _applied.value = if (enhancement.isActive) Applied(enhancement, videoHeight) else null
    }

    fun clear() {
        _applied.value = null
    }
}

@Composable
internal fun AnimeEnhancementLine(style: TextStyle, modifier: Modifier = Modifier) {
    val applied by ActiveAnimeEnhancement.applied.collectAsStateWithLifecycle()
    val current = applied ?: return
    val label = animeEnhancementLabel(current.enhancement, current.videoHeight, stringResource(Res.string.anime_enhancement_sharpen)) ?: return
    Text(
        text = label,
        modifier = modifier,
        style = style,
        color = Color.White.copy(alpha = 0.8f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
