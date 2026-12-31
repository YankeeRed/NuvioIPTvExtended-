package com.nuvio.app.features.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.NuvioDropdown
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.TicketShelfHeader
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.home.ticket.HomePage
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.watchprogress.rememberShowProgress
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_search_clear
import nuvio.composeapp.generated.resources.compose_search_placeholder
import nuvio.composeapp.generated.resources.compose_search_remove_recent_search
import nuvio.composeapp.generated.resources.everything_scope
import nuvio.composeapp.generated.resources.everything_scope_titles
import nuvio.composeapp.generated.resources.everything_source_live
import nuvio.composeapp.generated.resources.media_anime
import nuvio.composeapp.generated.resources.media_movie
import nuvio.composeapp.generated.resources.media_series
import nuvio.composeapp.generated.resources.ticket_best_match
import nuvio.composeapp.generated.resources.ticket_episodes
import nuvio.composeapp.generated.resources.ticket_searched_before
import nuvio.composeapp.generated.resources.ticket_watched_all
import nuvio.composeapp.generated.resources.ticket_you_are_on
import org.jetbrains.compose.resources.stringResource

// ---- The box at the top ----

private val FieldHeight = 54.dp

/** What the box takes at the top of Search, under the status bar. */
internal val SearchBarHeight = 6.dp + FieldHeight + 9.dp

/** The search box. It stays at the top; [pinned] joins it once what it repeats has scrolled away. */
@Composable
internal fun TicketSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    focusRequester: FocusRequester,
    focused: Boolean,
    onFocus: (Boolean) -> Unit,
    topPadding: Dp,
    scrolled: Boolean,
    showPinned: Boolean,
    pinned: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    // A touch beside the box must not land on what scrolls under it.
    Column(modifier.fillMaxWidth().background(colors.background).pointerInput(Unit) {}.padding(top = topPadding)) {
        Column(Modifier.padding(LocalVerticalBarPadding.current)) {
            TicketSearchField(query, onQuery, focusRequester, focused, onFocus, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 9.dp))
            AnimatedVisibility(showPinned, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { pinned() }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).then(if (scrolled) Modifier.background(colors.accent) else Modifier))
    }
}

@Composable
private fun TicketSearchField(query: String, onQuery: (String) -> Unit, focusRequester: FocusRequester, focused: Boolean, onFocus: (Boolean) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val focus = LocalFocusManager.current
    val lit = focused || query.isNotEmpty()
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { onFocus(it.isFocused) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { text ->
            Row(
                Modifier.fillMaxWidth().height(FieldHeight).clip(RoundedCornerShape(5.dp)).background(colors.surfaceCard).drawWithContent {
                    drawContent()
                    val line = 3.dp.toPx()
                    drawRect(if (lit) colors.accent else colors.textPrimary.copy(alpha = 0.13f), Offset(0f, size.height - line), Size(size.width, line))
                }.padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(23.dp), tint = if (lit) colors.accent else colors.textMuted)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(stringResource(Res.string.compose_search_placeholder), style = MaterialTheme.typography.bodyLarge, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    text()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Rounded.Close, stringResource(Res.string.compose_search_clear), tint = colors.textMuted)
                }
            }
        },
    )
}

/** Titles, or everything. */
@Composable
internal fun TicketScope(everything: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceCard).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(false to Res.string.everything_scope_titles, true to Res.string.everything_scope).forEach { (value, label) ->
            val on = value == everything
            Box(
                Modifier.weight(1f).fillMaxHeight().ticketChip(on, outlined = false).selectable(on, role = Role.Tab) { onChange(value) },
                Alignment.Center,
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (on) colors.accent else colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Modifier.ticketChip(on: Boolean, outlined: Boolean): Modifier {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(4.dp)
    return clip(shape).then(
        when {
            on -> Modifier.background(colors.accent.copy(alpha = 0.15f)).border(1.5.dp, colors.accent, shape)
            outlined -> Modifier.border(1.dp, colors.textPrimary.copy(alpha = 0.16f), shape)
            else -> Modifier
        },
    )
}

@Composable
internal fun TicketChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Box(Modifier.height(48.dp).selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick), Alignment.Center) {
        Text(
            label, Modifier.ticketChip(selected, outlined = true).padding(horizontal = 13.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge, color = if (selected) colors.accent else colors.textMuted, maxLines = 1,
        )
    }
}

/** What the results show. */
@Composable
internal fun SearchPageTabs(pages: List<HomePage>, picked: HomePage, onPick: (HomePage) -> Unit, modifier: Modifier = Modifier) =
    SlantedTabs(pages, picked, onPick, modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp)) { page ->
        stringResource(if (page == HomePage.Live) Res.string.everything_source_live else page.label)
    }

// ---- Searched before ----

@Composable
internal fun TicketRecentSearches(searches: List<String>, onSearch: (String) -> Unit, onRemove: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        TicketShelfHeader(stringResource(Res.string.ticket_searched_before))
        searches.forEach { search ->
            TicketFrame(
                width = Dp.Unspecified, height = 54.dp, stubWidth = 56.dp, modifier = Modifier.fillMaxWidth(), onClick = { onSearch(search) },
                stub = {
                    Box(Modifier.fillMaxSize().clickable(role = Role.Button) { onRemove(search) }, Alignment.Center) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.compose_search_remove_recent_search), Modifier.size(19.dp), tint = colors.textMuted)
                    }
                },
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = colors.textMuted)
                    Text(
                        search, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---- Discover ----

private val PartWidths = listOf(0.27f, 0.43f, 0.3f)

/** A ticket that tears in several places; [cuts] say where, as parts of the width. */
private data class PartsShape(val cuts: List<Float>, val notch: Dp) : Shape {
    fun places(width: Float, direction: LayoutDirection) = cuts.map { if (direction == LayoutDirection.Rtl) width * (1f - it) else width * it }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(4.dp.toPx()))) }
        val bites = Path().apply {
            places(size.width, layoutDirection).forEach { at ->
                addOval(Rect(Offset(at, 0f), notch.toPx()))
                addOval(Rect(Offset(at, size.height), notch.toPx()))
            }
        }
        Outline.Generic(Path().apply { op(card, bites, PathOperation.Difference) })
    }
}

private val DiscoverShape = PartsShape(listOf(PartWidths[0], PartWidths[0] + PartWidths[1]), 8.dp)

/** Type, catalog and genre on one ticket. The [thin] one stays at the top while Discover scrolls. */
@Composable
internal fun DiscoverTicket(filters: List<DiscoverFilter>, modifier: Modifier = Modifier, thin: Boolean = false) {
    val colors = MaterialTheme.nuvio.colors
    val line = colors.accent.copy(alpha = 0.75f)
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(
        modifier.fillMaxWidth().height((if (thin) 48.dp else 70.dp) * scale).clip(DiscoverShape).background(colors.surfaceCard).drawWithContent {
            drawContent()
            val gap = DiscoverShape.notch.toPx() + 4.dp.toPx()
            val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
            DiscoverShape.places(size.width, layoutDirection).forEach { at ->
                drawLine(line, Offset(at, gap), Offset(at, size.height - gap), strokeWidth = 1.5.dp.toPx(), pathEffect = dashes)
            }
        },
    ) {
        filters.forEachIndexed { index, filter -> DiscoverPart(filter, PartWidths[index], thin) }
    }
}

@Composable
private fun RowScope.DiscoverPart(filter: DiscoverFilter, share: Float, thin: Boolean) {
    val colors = MaterialTheme.nuvio.colors
    NuvioDropdown(filter.title, filter.selectedKey, filter.options, filter.onSelected) { open ->
        Column(
            Modifier.weight(share).fillMaxHeight().clickable(enabled = filter.enabled, onClickLabel = filter.title, role = Role.DropdownList, onClick = open).padding(start = 12.dp, end = 7.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (!thin) Text(filter.name, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(filter.label, if (thin) 19.sp else 21.sp, Modifier.weight(1f).padding(top = 2.dp), if (filter.enabled) colors.textPrimary else colors.textMuted)
                if (filter.enabled) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(17.dp), tint = colors.textMuted)
            }
        }
    }
}

// ---- Results ----

/** The title whose name fits [query] best, or null when no name has it. Add-ons put the likeliest first, so that decides between equals. */
internal fun bestMatch(query: String, sections: List<HomeCatalogSection>): MetaPreview? {
    val wanted = words(query)
    if (wanted.length < 2) return null
    fun fit(item: MetaPreview): Int {
        val name = words(item.name.replace(yearInName, ""))
        return when {
            name == wanted -> 3
            name.startsWith("$wanted ") -> 2
            name.contains(wanted) -> 1
            else -> 0
        }
    }
    return sections.asSequence().flatMap { it.items }.filter { it.picture != null }.map { it to fit(it) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
}

private val yearInName = Regex("""\((?:19|20)\d{2}\)""")
private val notInWords = Regex("""[^\p{L}\p{N}]+""")

private fun words(text: String): String = text.lowercase().replace(notInWords, " ").trim()

private val MetaPreview.picture: String? get() = listOf(banner, landscapePoster, poster, rawPosterUrl).firstOrNull { !it.isNullOrBlank() }

/** The best match as a big ticket: how many episodes it has and which one comes next, or the year and rating of a movie. */
@Composable
internal fun BestMatchTicket(
    item: MetaPreview,
    /** The results it came with: the other seasons of an anime are among them. */
    among: List<MetaPreview>,
    page: HomePage?,
    watchedKeys: Set<String>,
    onClick: ((MetaPreview) -> Unit)?,
    onLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.nuvio.colors
    val show = rememberAnimeShows(among).firstOrNull { show -> show.seasons.any { it.item.stableKey() == item.stableKey() } }?.takeIf { it.seasons.size > 1 }
    var choosing by remember(item.stableKey()) { mutableStateOf(false) }
    val kind = when (page) {
        HomePage.Movies -> stringResource(Res.string.media_movie)
        HomePage.Series -> stringResource(Res.string.media_series)
        HomePage.Anime -> stringResource(Res.string.media_anime)
        else -> null
    }
    val year = yearOf(item.releaseInfo)
    val isMovie = item.type.contains("movie", ignoreCase = true)
    val progress = if (isMovie) null else rememberShowProgress(item.type, item.id, watchedKeys)
    TicketFrame(
        width = Dp.Unspecified, height = 176.dp, stubWidth = 112.dp, modifier = modifier.fillMaxWidth(),
        onClick = { if (show != null) choosing = true else onClick?.invoke(item) },
        onLongClick = onLongClick?.let { { it(item) } },
        stub = {
            Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val rating = item.imdbRating?.takeIf { it.isNotBlank() }
                val second = progress != null && progress.watched > 0 || progress == null && rating != null
                when {
                    progress != null -> StubNumber(progress.total.toString(), stringResource(Res.string.ticket_episodes))
                    year != null -> StubNumber(year, kind.orEmpty())
                    kind != null -> TicketTitle(kind, 24.sp)
                }
                if (second) {
                    Spacer(Modifier.height(9.dp))
                    Box(Modifier.width(46.dp).height(1.dp).background(colors.textPrimary.copy(alpha = 0.28f)))
                    Spacer(Modifier.height(9.dp))
                }
                when {
                    progress != null && progress.at != null -> StubNumber(progress.at.toString(), stringResource(Res.string.ticket_you_are_on), 26.sp, colors.accent)
                    progress != null && progress.watched > 0 -> StubLine(stringResource(Res.string.ticket_watched_all), colors.accent, maxLines = 2)
                    progress == null && rating != null -> StubNumber(rating, "IMDb", 26.sp, colors.accent)
                }
            }
        },
    ) {
        AsyncImage(item.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to colors.background.copy(alpha = 0.95f))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 10.dp, bottom = 12.dp)) {
            Text(stringResource(Res.string.ticket_best_match), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.accent)
            TicketTitle(item.name, 33.sp, maxLines = 2)
            Text(
                listOfNotNull(kind, year.takeIf { progress != null }, show?.sizeLabel(), item.genres.firstOrNull().takeIf { progress == null }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = colors.textPrimary.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (choosing && show != null) SeasonsSheet(show, onDismiss = { choosing = false }) { season ->
        choosing = false
        onClick?.invoke(season)
    }
}

// ---- Search all ----

/** A file that was found. The stub has [number], and under it in [unit] what it counts or what a tap does. */
@Composable
internal fun FileTicket(icon: ImageVector, title: String, about: String, number: String, unit: String, bright: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 84.dp * scale, stubWidth = 88.dp, modifier = Modifier.fillMaxWidth(), onClick = onClick, onLongClick = onLongClick,
        stub = {
            Column(Modifier.padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val color = if (bright) colors.accent else colors.textPrimary
                TicketTitle(number, 23.sp, color = color)
                StubLine(unit, color.copy(alpha = 0.85f), maxLines = 2)
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, Modifier.size(26.dp), tint = colors.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (about.isNotBlank()) Text(about, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
