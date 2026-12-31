package com.nuvio.app.features.home.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioPosterWatchedOverlay
import com.nuvio.app.core.ui.PosterTicket
import com.nuvio.app.core.ui.TicketMark
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.library.LocalLibraryMembershipLookup
import com.nuvio.app.core.ui.SkeletonPoster
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.nuvioCardDepth
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.details.components.PosterRatings
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.watching.application.WatchingState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.downloads_locked
import org.jetbrains.compose.resources.stringResource

internal fun posterGridColumnCountForWidth(screenWidth: Dp): Int =
    when {
        screenWidth >= 1400.dp -> 7
        screenWidth >= 1200.dp -> 6
        screenWidth >= 1000.dp -> 5
        screenWidth >= 840.dp -> 4
        else -> 3
    }

@Composable
internal fun PosterGridRow(
    items: List<MetaPreview>,
    columns: Int,
    modifier: Modifier = Modifier,
    watchedKeys: Set<String> = emptySet(),
    fullyWatchedSeriesKeys: Set<String> = emptySet(),
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    isWatched: ((MetaPreview) -> Boolean)? = null,
    isLocked: ((MetaPreview) -> Boolean)? = null,
    secondaryDetail: (@Composable (MetaPreview) -> String?)? = null,
    /** A few letters on the corner of a poster, such as how far you are (ticket look). */
    badge: (@Composable (MetaPreview) -> String?)? = null,
    /** Makes a poster a ticket, with these two on its stub (ticket look). */
    stub: (@Composable (MetaPreview) -> Pair<String, String>?)? = null,
    /** Ratings along the bottom of a poster. */
    ratings: ((MetaPreview) -> List<MetaExternalRating>?)? = null,
) {
    val posterCardStyle = rememberPosterCardStyleUiState()
    val ticket = LocalTicketLook.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        items.forEach { item ->
            PosterGridTile(
                item = item,
                badge = badge?.invoke(item),
                stub = stub?.invoke(item),
                ratings = ratings?.invoke(item),
                cornerRadiusDp = if (ticket) 4 else posterCardStyle.cornerRadiusDp,
                hideLabels = posterCardStyle.hideLabelsEnabled,
                modifier = Modifier.weight(1f),
                secondaryDetail = secondaryDetail?.invoke(item),
                isWatched = isWatched?.invoke(item) ?: WatchingState.isPosterWatched(
                    watchedKeys = watchedKeys,
                    item = item,
                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                ),
                isLocked = isLocked?.invoke(item) == true,
                onClick = onPosterClick?.let { { it(item) } },
                onLongClick = onPosterLongClick?.let { { it(item) } },
            )
        }
        repeat(columns - items.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun PosterGridSkeletonRow(
    columns: Int,
    modifier: Modifier = Modifier,
) {
    val posterCardStyle = rememberPosterCardStyleUiState()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(columns) {
            SkeletonPoster(
                modifier = Modifier.weight(1f),
                cornerRadius = if (LocalTicketLook.current) 4.dp else posterCardStyle.cornerRadiusDp.dp,
                showLabels = !posterCardStyle.hideLabelsEnabled,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterGridTile(
    item: MetaPreview,
    cornerRadiusDp: Int,
    hideLabels: Boolean,
    modifier: Modifier = Modifier,
    isWatched: Boolean = false,
    isLocked: Boolean = false,
    secondaryDetail: String? = null,
    badge: String? = null,
    stub: Pair<String, String>? = null,
    ratings: List<MetaExternalRating>? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val picture = @Composable { Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(item.posterShape.posterGridAspectRatio())
                .then(if (stub == null) Modifier.clip(RoundedCornerShape(cornerRadiusDp.dp)) else Modifier)
                .background(MaterialTheme.colorScheme.surface)
                .then(
                    // A ticket is tapped as a whole, its stub included.
                    if (stub != null) Modifier else Modifier.nuvioCardDepth(
                        shape = RoundedCornerShape(cornerRadiusDp.dp),
                        surface = NuvioCardDepthSurface.Posters,
                    ).posterCardClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        zoomImageUrl = item.poster,
                        zoomCornerRadius = cornerRadiusDp.dp,
                    ),
                ),
        ) {
            if (item.poster != null) {
                val platformContext = coil3.compose.LocalPlatformContext.current
                val hasFallback = !item.rawPosterUrl.isNullOrBlank() && item.rawPosterUrl != item.poster
                val imageModel = remember(item.poster, item.rawPosterUrl, platformContext) {
                    if (hasFallback) {
                        coil3.request.ImageRequest.Builder(platformContext)
                            .data(item.poster)
                            .memoryCacheKeyExtras(
                                mapOf(com.nuvio.app.core.poster.CustomPosterFallbackInterceptor.FALLBACK_URL_KEY to item.rawPosterUrl!!)
                            )
                            .build()
                    } else {
                        item.poster
                    }
                }
                AsyncImage(
                    model = imageModel,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.Center).size(36.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!ratings.isNullOrEmpty()) PosterRatings(ratings, Modifier.align(Alignment.BottomCenter))
            NuvioPosterWatchedOverlay(
                isWatched = isWatched,
                isInLibrary = LocalLibraryMembershipLookup.current.contains(item.id, item.type),
            )
            if (badge != null) TicketTag(badge, Modifier.align(Alignment.TopStart).padding(6.dp), 15.sp)
            if (isLocked && LocalTicketLook.current) TicketMark(Icons.Rounded.Lock, stringResource(Res.string.downloads_locked), Modifier.align(Alignment.TopStart).padding(6.dp))
            else if (isLocked) Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = stringResource(Res.string.downloads_locked),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                    .padding(5.dp)
                    .size(14.dp),
                tint = Color.White,
            )
        } }
        if (stub != null) PosterTicket(stub.first, stub.second, onClick = onClick, onLongClick = onLongClick, picture = picture) else picture()
        if (!hideLabels) {
            Text(
                text = item.name,
                style = (if (LocalTicketLook.current) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium).copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = item.releaseInfo?.let { formatReleaseDateForDisplay(it) }
            if (detail != null) {
                Text(
                    text = detail,
                    style = if (LocalTicketLook.current) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (secondaryDetail.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (!secondaryDetail.isNullOrBlank()) {
                Text(
                    text = secondaryDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun PosterShape.posterGridAspectRatio(): Float =
    when (this) {
        PosterShape.Poster -> 0.68f
        PosterShape.Square -> 1f
        PosterShape.Landscape -> 1.78f
    }
