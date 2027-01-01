package com.nuvio.app.features.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_remove
import nuvio.composeapp.generated.resources.download_limit_confirm
import nuvio.composeapp.generated.resources.download_limit_free
import nuvio.composeapp.generated.resources.download_limit_nothing
import nuvio.composeapp.generated.resources.download_limit_over
import nuvio.composeapp.generated.resources.download_limit_watched
import org.jetbrains.compose.resources.stringResource

private const val LIMIT_GB = 1_073_741_824L

/** How many bytes the movies and shows on the phone are over the limit; 0 with room left or without a limit. */
internal fun SmartDownloadSettings.bytesOverLimit(items: List<DownloadItem>): Long =
    if (storageLimitGb <= 0) 0L else (items.sumOf { it.sizeOnDiskBytes } - storageLimitGb * LIMIT_GB).coerceAtLeast(0L)

/**
 * What can go to get below the limit again: watched, not locked, the one watched longest ago first, and no
 * more than needed. [watchedAt] as in [removable]: something watched before it was downloaded stays.
 */
internal fun SmartDownloadSettings.toMakeRoom(items: List<DownloadItem>, watchedAt: (DownloadItem) -> Long?): List<DownloadItem> {
    var over = bytesOverLimit(items)
    if (over <= 0L) return emptyList()
    return items
        .filter { it.status == DownloadStatus.Completed && !it.isFile && it.folder == null && !isLocked(it) }
        .mapNotNull { item -> watchedAt(item)?.takeIf { item.smart || it >= item.createdAtEpochMs }?.let { item to it } }
        .sortedBy { it.second }
        .map { it.first }
        .takeWhile { item -> (over > 0L).also { over -= item.sizeOnDiskBytes } }
}

/** On the Downloads page while the limit is passed: says so, and offers to remove what was watched. */
@Composable
internal fun StorageLimitCard(limitGb: Int, usedBytes: Long, toRemove: List<DownloadItem>, onRemove: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    var asking by remember { mutableStateOf(false) }
    val size = formatBytes(toRemove.sumOf { it.sizeOnDiskBytes })
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (toRemove.isEmpty()) 12.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(Res.string.download_limit_over, formatBytes(usedBytes), limitGb),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary,
        )
        Text(
            if (toRemove.isEmpty()) stringResource(Res.string.download_limit_nothing) else stringResource(Res.string.download_limit_watched, toRemove.size, size),
            style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary,
        )
        if (toRemove.isNotEmpty()) TextButton(onClick = { asking = true }) { Text(stringResource(Res.string.download_limit_free, size)) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(Res.string.download_limit_free, size)) },
        text = { Text(stringResource(Res.string.download_limit_confirm) + "\n\n" + toRemove.take(SHOWN).joinToString("\n") { it.nameWithCode() } + if (toRemove.size > SHOWN) "\n+${toRemove.size - SHOWN}" else "") },
        confirmButton = { TextButton(onClick = { asking = false; onRemove() }) { Text(stringResource(Res.string.action_remove)) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

private const val SHOWN = 8
