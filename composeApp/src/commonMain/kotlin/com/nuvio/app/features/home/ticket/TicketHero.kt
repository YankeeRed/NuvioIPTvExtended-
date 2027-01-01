package com.nuvio.app.features.home.ticket

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.core.ui.TicketFont
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.details.components.formatOneDecimal
import com.nuvio.app.features.details.formatRuntimeForDisplay
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.tv.TvMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.ticket_imdb
import nuvio.composeapp.generated.resources.ticket_my_list
import org.jetbrains.compose.resources.stringResource

private const val NEXT_AFTER_MS = 8_000L
private val StubHeight = 176.dp
internal val TicketMargin = 16.dp
private val WidestTicket = 620.dp

/** How high the picture of the big ticket is on a screen [viewport] high. */
internal fun ticketPictureHeight(viewport: Dp): Dp = (viewport * 0.32f).coerceIn(150.dp, 270.dp)

/** The picture a title's big ticket is made of. */
internal val MetaPreview.ticketPicture: String?
    get() = listOf(banner, landscapePoster, poster).firstOrNull { !it.isNullOrBlank() }

/**
 * The featured titles as big tickets, one after the other. They change by themselves and can be swiped. [onShown] says
 * which one is in front once it has come to rest.
 */
@Composable
internal fun TicketHero(
    items: List<MetaPreview>,
    screenWidth: Dp,
    pictureHeight: Dp,
    inList: (MetaPreview) -> Boolean,
    onShown: (MetaPreview) -> Unit,
    onOpen: (MetaPreview) -> Unit,
    onPlay: (MetaPreview) -> Unit,
    onToggleList: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val many = items.size > 1
    // Starts far from both ends, so it goes round in either direction.
    val middle = 1000 * items.size
    val pager = rememberPagerState(initialPage = if (many) middle else 0) { if (many) 2 * middle else 1 }
    val front = items[pager.settledPage % items.size]
    LaunchedEffect(front) { onShown(front) }
    // With a remote on it, it stays: OK must open what was looked at.
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ScreenActivityEffect(pager.settledPage, many && !held) { active ->
        if (!active || !many || held) return@ScreenActivityEffect
        delay(NEXT_AFTER_MS)
        if (!pager.isScrollInProgress) pager.animateScrollToPage(pager.currentPage + 1)
    }
    HorizontalPager(
        state = pager,
        modifier = modifier.fillMaxWidth().onFocusChanged { held = it.hasFocus },
        contentPadding = PaddingValues(horizontal = maxOf(TicketMargin, (screenWidth - WidestTicket) / 2)),
        pageSpacing = 10.dp,
        beyondViewportPageCount = if (many) 1 else 0,
        key = { if (many) "${items[it % items.size].stableKey()}#$it" else items[0].stableKey() },
    ) { page ->
        val item = items[page % items.size]
        // The one the remote goes to comes to the middle.
        Box(Modifier.onFocusChanged { if (TvMode.on && it.hasFocus && page != pager.targetPage) scope.launch { pager.animateScrollToPage(page) } }) {
            TitleTicket(item, pictureHeight, inList(item), { onOpen(item) }, { onPlay(item) }, onToggleList?.let { toggle -> { toggle(item) } })
        }
    }
}

@Composable
private fun TitleTicket(item: MetaPreview, pictureHeight: Dp, listed: Boolean, onOpen: () -> Unit, onPlay: () -> Unit, onToggleList: (() -> Unit)?) {
    val picture = item.ticketPicture
    val scope = rememberCoroutineScope()
    val colors = HomeTicketColors.of(picture) ?: TicketPalette.Amber
    TicketHeroFrame(
        colors, pictureHeight, onOpen,
        picture = {
            AsyncImage(
                picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                onSuccess = { state -> if (picture != null) scope.launch { HomeTicketColors.learn(picture, state.result.image) } },
            )
        },
        // The picture goes on below the line, upside down and out of focus.
        behindStub = {
            AsyncImage(
                picture, null, Modifier.fillMaxSize().graphicsLayer { scaleY = -1f }.blur(26.dp), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
            )
        },
    ) {
        TicketHeroTitle(item.name, colors)
        val rating = item.imdbRating?.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { stringResource(Res.string.ticket_imdb, formatOneDecimal(it)) }
        TicketHeroLine(
            listOfNotNull(
                item.genres.firstOrNull(),
                formatRuntimeForDisplay(item.runtime) ?: item.releaseInfo,
                item.ageRating,
                rating,
            ).filter { it.isNotBlank() }.joinToString(" · "),
            colors,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TicketButton(stringResource(Res.string.action_play), Icons.Rounded.PlayArrow, colors, filled = true, onClick = onPlay)
            if (onToggleList != null) TicketButton(
                stringResource(Res.string.ticket_my_list), if (listed) Icons.Rounded.Check else Icons.Rounded.Add, colors, filled = false, onClick = onToggleList,
            )
        }
    }
}

/** The big ticket: [picture] above the tear line, and what it is about below it. */
@Composable
internal fun TicketHeroFrame(
    colors: TicketPalette,
    pictureHeight: Dp,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    picture: @Composable BoxScope.() -> Unit,
    behindStub: @Composable BoxScope.() -> Unit,
    stub: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember(pictureHeight) { TicketShape(corner = 8.dp, notch = 13.dp, cut = pictureHeight, horizontal = true) }
    Column(
        modifier.fillMaxWidth().height(pictureHeight + StubHeight).clip(shape).background(colors.card)
            .tearLine(shape, colors.accent.copy(alpha = 0.85f))
            .border(1.5.dp, colors.accent.copy(alpha = 0.4f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(Modifier.fillMaxWidth().height(pictureHeight), content = picture)
        Box(Modifier.fillMaxWidth().height(StubHeight)) {
            behindStub()
            Box(Modifier.fillMaxSize().background(colors.card.copy(alpha = 0.76f)))
            Column(
                Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween, content = stub,
            )
        }
    }
}

/** A name in tall letters, on one line when it is short. Always takes the same room. */
@Composable
internal fun TicketHeroTitle(name: String, colors: TicketPalette) {
    val short = name.length <= 18
    Box(Modifier.fillMaxWidth().height(62.dp), contentAlignment = Alignment.CenterStart) {
        BasicText(
            name,
            style = TextStyle(color = colors.text, fontFamily = TicketFont, lineHeight = 1.em, letterSpacing = 0.02.em),
            maxLines = if (short) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = if (short) 52.sp else 31.sp, stepSize = 1.sp),
        )
    }
}

@Composable
internal fun TicketHeroLine(text: String, colors: TicketPalette) = Text(
    text, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

@Composable
internal fun TicketButton(label: String, icon: ImageVector?, colors: TicketPalette, filled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val ink = if (filled) colors.onAccent else colors.text
    Row(
        Modifier.height(48.dp).clip(shape)
            .then(if (filled) Modifier.background(colors.accent) else Modifier.border(1.5.dp, colors.text.copy(alpha = 0.42f), shape))
            .clickable(onClick = onClick).padding(start = if (icon == null) 20.dp else 14.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
    }
}

/** Keeps the room of the big ticket while what goes on it is still being looked up. */
@Composable
internal fun TicketHeroPlace(screenWidth: Dp, pictureHeight: Dp) {
    val colors = MaterialTheme.nuvio.colors
    val shape = remember(pictureHeight) { TicketShape(corner = 8.dp, notch = 13.dp, cut = pictureHeight, horizontal = true) }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = maxOf(TicketMargin, (screenWidth - WidestTicket) / 2)).height(pictureHeight + StubHeight)
            .clip(shape).background(colors.surfaceCard).tearLine(shape, colors.textMuted.copy(alpha = 0.4f)),
    )
}
