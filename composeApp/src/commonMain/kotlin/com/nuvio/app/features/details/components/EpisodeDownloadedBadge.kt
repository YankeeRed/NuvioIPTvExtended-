package com.nuvio.app.features.details.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.isEpisodeDownloaded
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.downloads_section_downloaded
import org.jetbrains.compose.resources.stringResource

/** Marks an episode that is saved on this device. Shows nothing for the others. */
@Composable
internal fun EpisodeDownloadedBadge(
    parentMetaId: String,
    video: MetaVideo,
    textSize: TextUnit,
    radius: Dp,
    horizontalPadding: Dp,
    verticalPadding: Dp,
    showsText: Boolean,
) {
    val showName = remember(parentMetaId) { MetaDetailsRepository.uiState.value.meta?.takeIf { it.id == parentMetaId }?.name }
    fun isSaved(items: List<DownloadItem>) =
        items.isEpisodeDownloaded(parentMetaId, video.season, video.episode, showName, video.title)
    // A running download changes the list every second; only a different answer redraws the card.
    val saved by remember(parentMetaId, video.season, video.episode) {
        DownloadsRepository.uiState
            .map { isSaved(it.items) }
            .distinctUntilChanged()
    }.collectAsState(isSaved(DownloadsRepository.uiState.value.items))
    if (!saved) return
    val label = stringResource(Res.string.downloads_section_downloaded)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(radius))
            .background(Color(0xE62E7D32))
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.DownloadDone,
            contentDescription = if (showsText) null else label,
            tint = Color.White,
            modifier = Modifier.size(with(LocalDensity.current) { textSize.toDp() } + 3.dp),
        )
        if (showsText) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = textSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp,
                ),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}
