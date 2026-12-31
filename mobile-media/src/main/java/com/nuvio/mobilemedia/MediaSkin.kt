package com.nuvio.mobilemedia

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What a page of Music or Free-Tube wears: the app's own colors, or the ticket look's hi-fi and film. */
internal enum class MediaSkin { PLAIN, HIFI, FILM }

internal val LocalMediaSkin = staticCompositionLocalOf { MediaSkin.PLAIN }

/** Music's pages: the front of a hi-fi amplifier. */
internal val hifi: Boolean @Composable get() = LocalMediaSkin.current == MediaSkin.HIFI

/** Free-Tube's pages: a strip of film. */
internal val film: Boolean @Composable get() = LocalMediaSkin.current == MediaSkin.FILM

/** On a settings page choices are buttons; everywhere else in the film look they are tabs with a line under them. */
internal val LocalChoiceButtons = staticCompositionLocalOf { false }

internal val HiFiBlue = Color(0xFF62D4FF)
internal val HiFiRed = Color(0xFFFF4A3D)
internal val HiFiLed = Color(0xFF6DFF9C)
internal val FilmOrange = Color(0xFFFF8A3C)
internal val FilmBrown = Color(0xFF1E1713)
internal val FilmKey = Color(0xFF332820)
internal val SkinGround = Color(0xFF0F1012)

/** One file for every weight, so Android never fattens the letters by itself. */
private fun single(id: Int) = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map { Font(id, it) })

/** Titles. */
internal val AntonFont = single(R.font.hifi_anton)
/** Buttons and small labels. */
internal val BarlowFont = single(R.font.hifi_barlow_condensed)
/** The amplifier's display. */
internal val DisplayFont = single(R.font.hifi_vt323)

internal val HiFiScheme: ColorScheme = darkColorScheme(
    primary = HiFiBlue, onPrimary = Color(0xFF06222C), primaryContainer = Color(0xFF123240), onPrimaryContainer = HiFiBlue,
    secondary = Color(0xFF8FB7C6), onSecondary = Color(0xFF0B1C22), secondaryContainer = Color(0xFF33353A), onSecondaryContainer = Color(0xFFE2E5EA),
    background = SkinGround, onBackground = Color(0xFFF4F6F8), surface = Color(0xFF1B1C1F), onSurface = Color(0xFFF4F6F8),
    surfaceVariant = Color(0xFF2B2D31), onSurfaceVariant = Color(0xFFA6A9B0), surfaceContainerLowest = Color(0xFF07090B), surfaceContainerLow = Color(0xFF1B1C1F),
    surfaceContainer = Color(0xFF202226), surfaceContainerHigh = Color(0xFF26282C), surfaceContainerHighest = Color(0xFF2B2D31),
    outline = Color(0xFF55585F), outlineVariant = Color(0xFF33353A), error = Color(0xFFFF7A6E), onError = Color(0xFF2A0704),
)

internal val FilmScheme: ColorScheme = darkColorScheme(
    primary = FilmOrange, onPrimary = Color(0xFF1A0F07), primaryContainer = Color(0xFF4A2A14), onPrimaryContainer = Color(0xFFFFC79E),
    secondary = Color(0xFFD9A67E), onSecondary = Color(0xFF1A0F07), secondaryContainer = FilmKey, onSecondaryContainer = Color(0xFFE9DFD7),
    background = SkinGround, onBackground = Color(0xFFF7F3EF), surface = FilmBrown, onSurface = Color(0xFFF7F3EF),
    surfaceVariant = Color(0xFF2A211B), onSurfaceVariant = Color(0xFFB8AEA6), surfaceContainerLowest = Color(0xFF14100D), surfaceContainerLow = FilmBrown,
    surfaceContainer = Color(0xFF241C17), surfaceContainerHigh = Color(0xFF2A211B), surfaceContainerHighest = FilmKey,
    outline = Color(0xFF6B5A4D), outlineVariant = Color(0xFF3A3029), error = Color(0xFFFF7A6E), onError = Color(0xFF2A0704),
)

private fun Typography.skinned(): Typography {
    fun TextStyle.anton(size: TextUnit) = copy(fontFamily = AntonFont, fontWeight = FontWeight.Normal, fontSize = size, lineHeight = size * 1.28f, letterSpacing = 0.3.sp)
    fun TextStyle.barlow(size: TextUnit) = copy(fontFamily = BarlowFont, fontWeight = FontWeight.SemiBold, fontSize = size, lineHeight = size * 1.2f, letterSpacing = 0.2.sp)
    return copy(
        displayLarge = displayLarge.anton(30.sp), displayMedium = displayMedium.anton(28.sp), displaySmall = displaySmall.anton(26.sp),
        headlineLarge = headlineLarge.anton(28.sp), headlineMedium = headlineMedium.anton(28.sp), headlineSmall = headlineSmall.anton(24.sp),
        titleLarge = titleLarge.anton(22.sp), titleMedium = titleMedium.anton(18.sp),
        labelLarge = labelLarge.barlow(17.sp), labelMedium = labelMedium.barlow(15.sp), labelSmall = labelSmall.barlow(14.sp),
    )
}

/** Dresses [content] in [skin]: its colors, letters and corners. [MediaSkin.PLAIN] leaves the app's own. */
@Composable
internal fun MediaSkinned(skin: MediaSkin, content: @Composable () -> Unit) {
    if (skin == MediaSkin.PLAIN) return content()
    val scheme = if (skin == MediaSkin.HIFI) HiFiScheme else FilmScheme
    val base = MaterialTheme.typography
    // Pages inside pages (a sheet, the player over the app) are not dressed twice.
    val type = remember(base) { if (base.titleLarge.fontFamily == AntonFont) base else base.skinned() }
    MaterialTheme(scheme, Shapes(RoundedCornerShape(3.dp), RoundedCornerShape(4.dp), RoundedCornerShape(6.dp), RoundedCornerShape(8.dp), RoundedCornerShape(12.dp)), type) {
        CompositionLocalProvider(LocalMediaSkin provides skin, LocalContentColor provides scheme.onBackground,
            LocalTextStyle provides type.bodyLarge, content = content)
    }
}
