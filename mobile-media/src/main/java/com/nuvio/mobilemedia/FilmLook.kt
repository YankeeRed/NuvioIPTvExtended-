package com.nuvio.mobilemedia

import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.size
import kotlin.math.sin
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import kotlin.math.cos
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import com.nuvio.mobilemedia.youtube.YtItem
import com.nuvio.mobilemedia.youtube.YouTubeProgress
import com.nuvio.mobilemedia.youtube.YouTubeHistoryItem
import com.nuvio.mobilemedia.youtube.VideoMenuButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment

// Free-Tube's film: frames with holes beside them, strips, reels for channels, and the Search page's first screen.

private val HoleWidth = 12.dp
private val HoleHeight = 15.dp
private val SidePitch = 27.dp
private val EdgePitch = 24.dp
/** The room beside a frame for the holes. */
internal val FilmSide = 28.dp
/** The room above and under a strip for the holes. */
internal val FilmEdge = 27.dp
private val ReelBody = Color(0xFF3A3029)
private val ReelRing = Color(0xFF5B4C41)

/** Film running down the page: holes along both sides. [ground] shows through them. */
internal fun Modifier.filmSides(side: Dp = FilmSide, ground: Color = SkinGround): Modifier = drawBehind {
    drawRect(FilmBrown)
    val hole = Size(HoleWidth.toPx(), HoleHeight.toPx())
    val inset = (side.toPx() - hole.width) / 2f
    val count = (size.height / SidePitch.toPx()).toInt().coerceAtLeast(1)
    // Spread evenly, so a frame under this one goes on with the same step.
    val pitch = size.height / count
    repeat(count) { i ->
        val y = pitch * i + (pitch - hole.height) / 2f
        drawRoundRect(ground, Offset(inset, y), hole, CornerRadius(3.dp.toPx()))
        drawRoundRect(ground, Offset(size.width - inset - hole.width, y), hole, CornerRadius(3.dp.toPx()))
    }
}

/** Film running across the page: holes along the top and the bottom, moved along by [shift] while the strip scrolls. */
internal fun Modifier.filmEdges(ground: Color = SkinGround, small: Boolean = false, shift: () -> Float = { 0f }): Modifier = drawBehind {
    drawRect(FilmBrown)
    val scale = if (small) .72f else 1f
    val hole = Size(HoleWidth.toPx() * scale, HoleHeight.toPx() * scale)
    val pitch = EdgePitch.toPx() * scale
    val inset = (FilmEdge.toPx() * scale - hole.height) / 2f
    var x = -(shift() % pitch) + (pitch - hole.width) / 2f
    clipRect {
        while (x < size.width) {
            drawRoundRect(ground, Offset(x, inset), hole, CornerRadius(3.dp.toPx() * scale))
            drawRoundRect(ground, Offset(x, size.height - inset - hole.height), hole, CornerRadius(3.dp.toPx() * scale))
            x += pitch
        }
    }
}

/** What the line above a video says from what YouTube sent: "Channel • 1.2M views • 3 days ago". */
internal fun filmWords(author: String?, meta: String?, live: Boolean): String {
    val parts = (meta?.takeIf { it.isNotBlank() } ?: author?.substringAfter(" • ", "")).orEmpty()
        .split(" • ", " · ").map { it.trim() }.filter { it.isNotEmpty() }
    return parts.joinToString(" · ").uppercase().ifEmpty { if (live) "LIVE" else "" }
}

/** Whole minutes left of a video that is [percent] watched, from its length ("14:20", "1:05:23"). Null when there is nothing to tell. */
internal fun minutesLeft(length: String?, percent: Int): Int? {
    if (percent !in 1..95) return null
    val parts = length?.trim()?.split(":")?.map { it.toIntOrNull() ?: return null } ?: return null
    if (parts.size !in 2..3) return null
    val seconds = parts.fold(0) { sum, part -> sum * 60 + part }
    return (seconds * (100 - percent) / 100 / 60).coerceAtLeast(1)
}

/** The orange letters printed along the edge of the film. */
@Composable
internal fun FilmEdgeLine(frame: Int, words: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Letters(text: String, modifier: Modifier) = Text(text, modifier, color = FilmOrange, fontFamily = BarlowFont, fontSize = 14.sp, lineHeight = 17.sp,
            letterSpacing = .5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Letters(if (words.isEmpty()) "$frame" else "$frame ▸ $words", Modifier.weight(1f))
        Letters("${frame}A", Modifier)
    }
}

/** A video's length, or how much of it is left. */
@Composable
internal fun FilmLength(length: String?, percent: Int, live: Boolean, modifier: Modifier = Modifier, size: TextUnit = 19.sp) {
    val left = minutesLeft(length, percent)
    val text = when {
        live -> stringResource(R.string.watch_live)
        left != null -> stringResource(R.string.nutube_cw_left, left)
        else -> length?.takeIf { it.isNotBlank() } ?: return
    }
    Text(text, modifier, color = if (live || left != null) FilmOrange else MaterialTheme.colorScheme.onSurface, fontFamily = AntonFont, fontSize = size,
        lineHeight = size * 1.3f, maxLines = 1)
}

/** A channel: its picture in the middle of a film reel. [lit]: it has something new, or is the picked one. */
@Composable
internal fun FilmReel(image: String?, size: Dp, modifier: Modifier = Modifier, lit: Boolean = false, ground: Color = SkinGround, middle: @Composable BoxScope.() -> Unit = {}) {
    Box(
        modifier.size(size).drawBehind {
            drawCircle(ReelBody)
            drawCircle(ReelRing, this.size.minDimension / 2f - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            val reach = this.size.minDimension * .37f
            repeat(6) { i ->
                val angle = Math.toRadians(60.0 * i - 90.0)
                drawCircle(ground, this.size.minDimension * .085f, Offset(center.x + reach * cos(angle).toFloat(), center.y + reach * sin(angle).toFloat()))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size * .52f).border(2.dp, if (lit) FilmOrange else ReelRing, CircleShape).padding(2.dp).clip(CircleShape).background(FilmKey),
            contentAlignment = Alignment.Center,
        ) {
            middle()
            if (!image.isNullOrBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** A small video of a list: a piece of film with its title, channel and length beside it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FilmRow(item: YtItem, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val watched = remember(item.videoId) { maxOf(item.percentWatched, YouTubeProgress.localPercent(app, item.videoId)) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(bottom = 8.dp).background(FilmBrown).combinedClickable(onClick = onClick, onLongClick = onHold).padding(6.dp),
    ) {
        Box(Modifier.width(154.dp).filmEdges(small = true).padding(vertical = 19.dp)) {
            AsyncImage(item.thumbnail, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(FilmKey), contentScale = ContentScale.Crop)
            if (watched > 0) FilmProgress(watched / 100f, Modifier.align(Alignment.BottomStart))
        }
        Column(Modifier.weight(1f).padding(start = 11.dp, top = 8.dp)) {
            Text(item.title, color = colors.onSurface, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val channel = item.author?.substringBefore(" • ")?.trim()
            val rest = item.meta?.takeIf { it.isNotBlank() } ?: item.postTime ?: item.author?.substringAfter(" • ", "")
            val under = listOfNotNull(channel, rest).map { it.replace(" • ", " · ") }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
            if (under.isNotEmpty()) Text(under, Modifier.padding(top = 2.dp), color = colors.onSurfaceVariant, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FilmLength(item.badge, watched, item.isLive, Modifier.padding(top = 2.dp))
        }
        if (onHold != null) VideoMenuButton(item)
    }
}

/** How far a video was watched, along the bottom of its picture. */
@Composable
internal fun FilmProgress(at: Float, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = .45f))) {
    Box(Modifier.fillMaxWidth(at.coerceIn(0f, 1f)).fillMaxHeight().background(FilmOrange))
}

/** Pictures on a strip of film that scrolls sideways, from edge to edge of the page. */
@Composable
internal fun <T> FilmStrip(
    items: List<T>, itemWidth: Dp, height: Dp, key: (T) -> Any, modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), item: @Composable (T) -> Unit,
) {
    val gap = 7.dp
    val density = LocalDensity.current
    val pitch = with(density) { (itemWidth + gap).toPx() }
    LazyRow(
        state = state,
        modifier = modifier.bleed(16.dp).fillMaxWidth()
            .filmEdges(shift = { state.firstVisibleItemIndex * pitch + state.firstVisibleItemScrollOffset }).padding(vertical = FilmEdge).height(height),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) { items(items, key = key) { item(it) } }
}

/** "Keep watching": videos you didn't finish, with the time left. */
@Composable
internal fun KeepWatchingStrip(items: List<YouTubeHistoryItem>, onAll: (() -> Unit)?, onItem: (YouTubeHistoryItem) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
    HiFiHeading(stringResource(R.string.film_keep_watching), Modifier.padding(bottom = 8.dp), if (onAll != null) stringResource(R.string.film_see_all) else null) { onAll?.invoke() }
    FilmStrip(items, 190.dp, 107.dp, { it.videoId }) { video ->
        Box(Modifier.size(190.dp, 107.dp).clip(RoundedCornerShape(3.dp)).background(FilmKey).clickable(onClickLabel = video.title) { onItem(video) }) {
            AsyncImage(video.posterOrStill, video.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val left = ((video.durationMs - video.positionMs) / 60_000L).toInt().coerceAtLeast(1)
            Text(stringResource(R.string.nutube_cw_left, left), Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = .72f)).padding(start = 7.dp, end = 7.dp, top = 2.dp, bottom = 6.dp),
                color = FilmOrange, fontFamily = BarlowFont, fontSize = 15.sp, lineHeight = 18.sp)
            FilmProgress(video.positionMs.toFloat() / video.durationMs.coerceAtLeast(1L), Modifier.align(Alignment.BottomStart))
        }
    }
}

/** What Free-Tube's Search shows before you type: what you looked for before, and what your channels put up. */
@Composable
internal fun FilmSearchStart(
    recent: List<String>, fresh: List<YtItem>, onSearch: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit, onHold: (YtItem) -> Unit, onItem: (YtItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp)) {
        if (recent.isNotEmpty()) {
            item(key = "recent") { HiFiHeading(stringResource(R.string.film_recent_searches), action = stringResource(R.string.look_clear), onAction = onClear) }
            items(recent, key = { "r:$it" }) { words ->
                HorizontalDivider(color = Color.White.copy(alpha = .08f))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSearch(words) }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, null, Modifier.size(22.dp), tint = FilmOrange)
                    Text(words, Modifier.weight(1f).padding(start = 14.dp), color = colors.onBackground, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton({ onRemove(words) }) { Icon(Icons.Default.Close, stringResource(R.string.film_forget_search, words), Modifier.size(20.dp), tint = colors.onSurfaceVariant) }
                }
            }
        }
        if (fresh.isNotEmpty()) {
            item(key = "fresh") { HiFiHeading(stringResource(R.string.film_new_from_channels), Modifier.padding(top = 18.dp, bottom = 8.dp)) }
            itemsIndexed(fresh, key = { i, it -> "f:$i:${it.videoId}" }) { _, video -> FilmRow(video, onHold = { onHold(video) }) { onItem(video) } }
        }
        if (recent.isEmpty() && fresh.isEmpty()) item(key = "hint") {
            MediaNotice(MediaIcons.Search, stringResource(R.string.film_search_title), stringResource(R.string.film_search_sub))
        }
    }
}

/** A channel among the search results. */
@Composable
internal fun FilmChannelCard(item: YtItem, subscribed: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(5.dp)).background(FilmBrown).clickable(onClick = onClick).padding(12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    FilmReel(item.thumbnail, 92.dp, lit = true)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(item.title, fontFamily = AntonFont, fontSize = 20.sp, lineHeight = 26.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.author?.takeIf { it.isNotBlank() } ?: stringResource(R.string.film_channel), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subscribed) Text(stringResource(R.string.touch_youtube_ui_subscribed), Modifier.padding(top = 4.dp).clip(RoundedCornerShape(5.dp)).background(FilmKey).padding(horizontal = 12.dp, vertical = 6.dp),
            color = Color(0xFFE9DFD7), fontFamily = BarlowFont, fontSize = 16.sp)
    }
}

/** One of the tabs over a page of Free-Tube. */
@Composable
internal fun FilmTab(label: String, on: Boolean, onClick: () -> Unit) = Text(
    label,
    Modifier.selectable(on, role = Role.Tab, onClick = onClick).drawBehind {
        if (on) drawRect(FilmOrange, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx()))
    }.padding(top = 7.dp, bottom = 9.dp),
    color = if (on) FilmOrange else Color(0xFF968D86), fontFamily = AntonFont, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = .3.sp, maxLines = 1,
)

/** One of several choices on a settings page. */
@Composable
internal fun FilmChoice(label: String, on: Boolean, onClick: () -> Unit) = Text(
    label,
    Modifier.clip(RoundedCornerShape(5.dp)).background(if (on) FilmOrange else FilmKey).selectable(on, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    color = if (on) Color(0xFF1A0F07) else Color(0xFFE9DFD7), fontFamily = BarlowFont, fontSize = 17.sp, lineHeight = 20.sp, maxLines = 1,
)

/** One place of Free-Tube's bottom row. */
@Composable
internal fun FilmBarItem(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (on) FilmOrange else Color(0xFF968D86)
    Column(
        modifier.fillMaxHeight().selectable(on, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = ink)
        Text(label, Modifier.drawBehind { if (on) drawRect(FilmOrange, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }.padding(bottom = 5.dp),
            color = ink, fontFamily = BarlowFont, fontSize = 15.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The bottom bar while Free-Tube or Music is open: the song on top, the section's places under it, in the section's look. */
@Composable
internal fun SectionBar(video: Boolean, tabs: List<SectionTab>, pick: (String) -> Unit, room: PaddingValues, modifier: Modifier = Modifier, player: @Composable () -> Unit) {
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    Column(modifier.fillMaxWidth().clip(shape).then(if (video) Modifier.background(FilmBarGround) else Modifier.background(HiFiBarGround)).pointerInput(Unit) {}) {
        player()
        Row(
            Modifier.fillMaxWidth().padding(room).height(if (video) 66.dp else 70.dp).padding(horizontal = if (video) 6.dp else 10.dp, vertical = if (video) 0.dp else 8.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (video) 0.dp else 7.dp),
        ) {
            tabs.forEach { tab ->
                if (video) FilmBarItem(tab.icon, tab.label, tab.selected, Modifier.weight(1f)) { pick(tab.id) }
                else HiFiBarKey(tab.icon, tab.label, tab.selected, Modifier.weight(1f)) { pick(tab.id) }
            }
        }
    }
}

internal val FilmBarGround = Color(0xFF181512)
