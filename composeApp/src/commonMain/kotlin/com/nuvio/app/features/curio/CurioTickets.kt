package com.nuvio.app.features.curio

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.core.ui.ticketPalette
import com.nuvio.app.features.curio.engine.CurioPick
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.curio_dice_open
import nuvio.composeapp.generated.resources.curio_different
import org.jetbrains.compose.resources.stringResource

/** The page in the colors of the mood that is chosen, while the ticket look is on. */
@Composable
internal fun MoodThemed(mood: Color, content: @Composable () -> Unit) {
    if (LocalTicketLook.current) TicketThemed(remember(mood) { ticketPalette(intArrayOf(mood.toArgb())) }, content) else content()
}

/** A heading on a card: tall letters in the ticket look, as before without it. */
@Composable
internal fun CurioHeading(text: String) {
    if (LocalTicketLook.current) TicketTitle(text, 25.sp, maxLines = 2)
    else Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
}

/** One of the first picks as a big ticket: the picture tears off from what is said about it. [buttons] rate it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TicketDeckCard(pick: CurioPick, place: String?, onOpen: () -> Unit, onMore: () -> Unit, modifier: Modifier, buttons: @Composable () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val picture = maxWidth * 0.66f
        val shape = TicketShape(corner = 4.dp, notch = 11.dp, cut = picture, horizontal = true)
        Column(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent).combinedClickable(onClick = onOpen, onLongClick = onMore)) {
            Box(Modifier.fillMaxWidth().height(picture)) {
                AsyncImage(pick.backdrop ?: pick.poster, null, Modifier.fillMaxSize().background(colors.background), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to colors.surfaceCard.copy(alpha = 0.95f))))
                if (place != null) TicketTitle(
                    place, 17.sp, Modifier.align(Alignment.TopEnd).padding(12.dp).clip(RoundedCornerShape(3.dp)).background(colors.accent).padding(start = 8.dp, end = 8.dp, top = 5.dp, bottom = 3.dp), colors.onAccent,
                )
                // The name stays when the logo can't be loaded.
                var hasLogo by remember(pick.key) { mutableStateOf(false) }
                if (!hasLogo) TicketTitle(pick.title, 38.sp, Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 12.dp), maxLines = 2)
                if (pick.logo != null) AsyncImage(
                    pick.logo, pick.title, Modifier.align(Alignment.BottomStart).padding(16.dp).size(width = 210.dp, height = 64.dp),
                    contentScale = ContentScale.Fit, alignment = Alignment.BottomStart, onSuccess = { hasLogo = true }, onError = { hasLogo = false },
                )
            }
            Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 17.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(listOfNotNull(pick.facts(), pick.certification?.takeIf { it.isNotBlank() }).joinToString("  ·  "), style = MaterialTheme.typography.labelLarge, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (pick.reasonPoster != null) AsyncImage(pick.reasonPoster, null, Modifier.size(width = 26.dp, height = 39.dp).clip(RoundedCornerShape(2.dp)), contentScale = ContentScale.Crop)
                    Text(
                        if (pick.isDiscovery) stringResource(Res.string.curio_different, pick.reason) else pick.reason, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                // The same height for every card, or the page would jump while swiping.
                Text(pick.overview.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.textMuted, minLines = 4, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.fillMaxHeight(0.88f).clip(RoundedCornerShape(3.dp)).background(colors.accent).clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 24.dp),
                        Alignment.Center,
                    ) { TicketTitle(stringResource(Res.string.curio_dice_open), 21.sp, Modifier.padding(top = 2.dp), colors.onAccent) }
                    Spacer(Modifier.weight(1f))
                    buttons()
                }
            }
        }
    }
}
