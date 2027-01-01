package com.nuvio.app.features.details.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioPosterWatchedOverlay
import com.nuvio.app.core.ui.PosterTicket
import com.nuvio.app.core.ui.nuvioHorizontalScrollBleed
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.PosterLandscapeAspectRatio
import com.nuvio.app.core.ui.SkeletonPoster
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.home.components.HomePosterCard
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.library.LibraryMembershipLookup
import com.nuvio.app.features.library.LocalLibraryMembershipLookup
import com.nuvio.app.features.library.rememberLibraryTitles
import com.nuvio.app.features.library.rememberSavedAs
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tmdb.TmdbSettingsRepository

@Composable
fun DetailPosterRailSection(
    title: String,
    items: List<MetaPreview>,
    watchedKeys: Set<String>,
    modifier: Modifier = Modifier,
    fullyWatchedSeriesKeys: Set<String> = emptySet(),
    showHeader: Boolean = true,
    headerHorizontalPadding: Dp = 0.dp,
    horizontalScrollPadding: Dp = 0.dp,
    sourceLabel: String? = null,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val posterCardStyle = rememberPosterCardStyleUiState()
    val libraryTitles = rememberLibraryTitles()
    val showsLibraryBadge = LocalLibraryMembershipLookup.current !== LibraryMembershipLookup.NONE
    val tmdbSettings by remember {
        TmdbSettingsRepository.ensureLoaded()
        TmdbSettingsRepository.uiState
    }.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxWidth()) {
        NuvioShelfSection(
            title = if (showHeader) title else "",
            entries = items,
            headerHorizontalPadding = headerHorizontalPadding,
            rowContentPadding = PaddingValues(
                horizontal = headerHorizontalPadding + horizontalScrollPadding,
            ),
            rowModifier = Modifier.nuvioHorizontalScrollBleed(horizontalScrollPadding),
            key = { item -> item.stableKey() },
        ) { item ->
            val landscape = posterCardStyle.catalogLandscapeModeEnabled || item.posterShape == PosterShape.Landscape
            val localizedBackdrop = rememberDetailBackdrop(
                item = item,
                language = tmdbSettings.language,
                enabled = landscape && (item.id.startsWith("tmdb:") || tmdbSettings.enabled && tmdbSettings.useArtwork),
            )
            if (localizedBackdrop.isLoading) {
                SkeletonPoster(
                    modifier = Modifier.width(landscapePosterWidth(posterCardStyle.widthDp)),
                    aspectRatio = PosterLandscapeAspectRatio,
                    cornerRadius = if (LocalTicketLook.current) 4.dp else posterCardStyle.cornerRadiusDp.dp,
                    showLabels = !posterCardStyle.hideLabelsEnabled,
                    showDetail = false,
                )
            } else {
                val cardItem = remember(item, localizedBackdrop.url) {
                    localizedBackdrop.url?.let { item.copy(banner = it) } ?: item
                }
                val savedAs = rememberSavedAs(item, libraryTitles)
                val year = remember(item.releaseInfo) { Regex("""(?:19|20)\d{2}""").find(item.releaseInfo.orEmpty())?.value }
                val stars = item.imdbRating?.toDoubleOrNull()?.takeIf { it > 0.0 }
                if (LocalTicketLook.current && !landscape && item.posterShape == PosterShape.Poster && (year != null || stars != null)) Column(
                    Modifier.width(posterCardStyle.widthDp.dp), verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    PosterTicket(
                        left = year.orEmpty(), right = stars?.let { "★ " + formatOneDecimal(it) }.orEmpty(),
                        onClick = onPosterClick?.let { { it(item) } },
                        onLongClick = onPosterLongClick?.let { open -> { open(savedAs?.let { item.copy(id = it.id, type = it.type) } ?: item) } },
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                            AsyncImage(item.poster ?: item.rawPosterUrl, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            NuvioPosterWatchedOverlay(
                                isWatched = WatchingState.isPosterWatched(watchedKeys = watchedKeys, item = item, fullyWatchedSeriesKeys = fullyWatchedSeriesKeys),
                                isInLibrary = showsLibraryBadge && savedAs != null,
                            )
                        }
                    }
                    if (!posterCardStyle.hideLabelsEnabled) Text(
                        item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                } else HomePosterCard(
                    item = cardItem,
                    useLandscapeBackdropMode = landscape,
                    showLandscapeOverlay = false,
                    isWatched = WatchingState.isPosterWatched(
                        watchedKeys = watchedKeys,
                        item = item,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    ),
                    isInLibrary = showsLibraryBadge && savedAs != null,
                    onClick = onPosterClick?.let { { it(item) } },
                    onLongClick = onPosterLongClick?.let { open ->
                        // With the id it is saved under, so that the menu offers to remove it, not to add it twice.
                        { open(savedAs?.let { item.copy(id = it.id, type = it.type) } ?: item) }
                    },
                )
            }
        }

        sourceLabel
            ?.takeIf { it.isNotBlank() }
            ?.let { label ->
                Text(
                    text = label,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = headerHorizontalPadding, top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
    }
}

@Composable
private fun rememberDetailBackdrop(item: MetaPreview, language: String, enabled: Boolean): DetailBackdrop {
    var backdrop by remember(item.id, item.type, language, enabled) {
        mutableStateOf(DetailBackdrop(isLoading = enabled))
    }
    LaunchedEffect(item.id, item.type, language, enabled) {
        if (enabled) {
            backdrop = DetailBackdrop(
                url = TmdbMetadataService.fetchLocalizedBackdrop(item.id, item.type, language),
                isLoading = false,
            )
        }
    }
    return backdrop
}

private data class DetailBackdrop(val url: String? = null, val isLoading: Boolean)
