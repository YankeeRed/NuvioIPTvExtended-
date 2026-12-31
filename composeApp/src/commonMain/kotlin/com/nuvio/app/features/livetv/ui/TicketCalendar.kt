package com.nuvio.app.features.livetv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.i18n.localizedShortWeekdayName
import com.nuvio.app.core.ui.PartOfTicket
import com.nuvio.app.core.ui.PartsTicket
import com.nuvio.app.core.ui.SlantedShape
import com.nuvio.app.core.ui.TicketPart
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.core.ui.partsTicket
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.livetv.calendar.CalendarEntry
import com.nuvio.app.features.livetv.calendar.CalendarFollow
import com.nuvio.app.features.livetv.calendar.CalendarFollowing
import com.nuvio.app.features.livetv.calendar.CalendarGuide
import com.nuvio.app.features.livetv.calendar.CalendarItem
import com.nuvio.app.features.livetv.calendar.CalendarKind
import com.nuvio.app.features.livetv.calendar.CalendarReason
import com.nuvio.app.features.livetv.calendar.CalendarTag
import com.nuvio.app.features.livetv.calendar.calendarEntriesOf
import com.nuvio.app.features.livetv.data.CivilTime
import com.nuvio.app.features.livetv.data.LiveTvTimeZones
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.ui.sports.TicketGame
import com.nuvio.app.features.livetv.ui.sports.use24h
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_next
import nuvio.composeapp.generated.resources.action_previous
import nuvio.composeapp.generated.resources.calendar_episode_count
import nuvio.composeapp.generated.resources.calendar_today
import nuvio.composeapp.generated.resources.livetv_calendar_airing_empty
import nuvio.composeapp.generated.resources.livetv_calendar_following_empty
import nuvio.composeapp.generated.resources.livetv_calendar_following_tab
import nuvio.composeapp.generated.resources.livetv_calendar_last
import nuvio.composeapp.generated.resources.livetv_calendar_looking
import nuvio.composeapp.generated.resources.livetv_calendar_news_talk
import nuvio.composeapp.generated.resources.livetv_calendar_next
import nuvio.composeapp.generated.resources.livetv_calendar_nothing_scheduled
import nuvio.composeapp.generated.resources.livetv_calendar_open
import nuvio.composeapp.generated.resources.livetv_calendar_rec_badge
import nuvio.composeapp.generated.resources.livetv_calendar_recent_empty
import nuvio.composeapp.generated.resources.livetv_calendar_reminder_badge
import nuvio.composeapp.generated.resources.livetv_calendar_streaming
import nuvio.composeapp.generated.resources.livetv_calendar_unwatched_only
import nuvio.composeapp.generated.resources.livetv_calendar_watched
import nuvio.composeapp.generated.resources.ticket_day_empty
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The corner a mark sits on: straight at the edges of the picture, slanted at the end. */
private val CornerShape = GenericShape { size, _ ->
    lineTo(size.width, 0f)
    lineTo(size.width - size.height * 0.22f, size.height)
    lineTo(0f, size.height)
    close()
}

private val StubWidth = 64.dp
private val PageEdge = 16.dp

@Composable
private fun ticketScale() = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

@Composable
private fun pagePadding(top: Dp = 0.dp) = PaddingValues(start = PageEdge, end = PageEdge, top = top, bottom = nuvioSafeBottomPadding(PageEdge))

// ---- The top ----

internal class CalendarViewChoice(val icon: ImageVector, val label: String, val selected: Boolean, val onPick: () -> Unit)

/** What to show, and as an agenda, a week or a month: one ticket in four parts. */
@Composable
internal fun CalendarViewsTicket(show: TicketPart, views: List<CalendarViewChoice>) {
    val colors = MaterialTheme.nuvio.colors
    val shares = remember(views.size) { listOf(0.31f) + List(views.size) { 0.69f / views.size } }
    Row(Modifier.padding(horizontal = PageEdge, vertical = 7.dp).fillMaxWidth().height(60.dp * ticketScale()).partsTicket(shares).selectableGroup()) {
        PartOfTicket(show, shares[0], thin = false)
        views.forEachIndexed { index, view ->
            val color = if (view.selected) colors.accent else colors.textMuted
            Column(
                Modifier.weight(shares[index + 1]).fillMaxHeight().selectable(view.selected, role = Role.Tab, onClick = view.onPick).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(view.icon, null, Modifier.size(19.dp), tint = color)
                TicketTitle(view.label.uppercase(), 17.sp, color = color)
            }
        }
    }
}

@Composable
private fun LabelledSwitch(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, color = MaterialTheme.nuvio.colors.textMuted, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Switch(on, onCheckedChange = null)
    }
}

@Composable
private fun EmptyText(text: String) =
    Text(text, Modifier.padding(vertical = 24.dp), color = MaterialTheme.nuvio.colors.textMuted, style = MaterialTheme.typography.bodyMedium)

// ---- The days ----

/** The days one under the other, each a ticket. [top] goes above them. */
@Composable
internal fun CalendarDays(
    days: List<Pair<Long, List<CalendarItem>>>, today: Long, empty: String?,
    open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit, top: (@Composable () -> Unit)? = null,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(3.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (top != null) item(key = "top") { top() }
        if (days.isEmpty() && empty != null) item(key = "empty") { EmptyText(empty) }
        items(days, key = { it.first }) { (day, list) -> DayTicket(day, list, today, open, hold) }
    }
}

/** What aired, newest first, with the switch for what you have not watched. */
@Composable
internal fun RecentDays(
    days: List<Pair<Long, List<CalendarItem>>>, today: Long, show: TicketPart, unwatchedOnly: Boolean, onUnwatchedOnly: (Boolean) -> Unit,
    open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit,
) = CalendarDays(days, today, stringResource(Res.string.livetv_calendar_recent_empty), open, hold) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.width(136.dp)) { PartsTicket(listOf(show), listOf(1f), thin = true) }
        LabelledSwitch(stringResource(Res.string.livetv_calendar_unwatched_only), unwatchedOnly, onUnwatchedOnly)
    }
}

/** A day: its date is the stub, and beside it is everything that comes out. */
@Composable
internal fun DayTicket(day: Long, items: List<CalendarItem>, today: Long, open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 9.dp, cut = StubWidth, horizontal = false)
    Box(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent.copy(alpha = 0.75f))) {
        Column(Modifier.fillMaxWidth().padding(start = StubWidth).heightIn(min = 104.dp), verticalArrangement = Arrangement.Center) {
            if (items.isEmpty()) {
                Text(stringResource(Res.string.ticket_day_empty), Modifier.padding(horizontal = 16.dp), color = colors.textMuted, style = MaterialTheme.typography.bodyMedium)
            }
            items.forEachIndexed { index, item ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(2.dp).background(colors.background))
                if (item.entry.kind == CalendarKind.GAME) GameOnDay(item.entry, open) else EntryOnDay(item, open, hold)
            }
        }
        // With a lot on one day the date stays at the top, where the day begins.
        Box(Modifier.matchParentSize()) {
            DateStub(day, today, Modifier.width(StubWidth).align(if (items.size > 3) Alignment.TopStart else Alignment.CenterStart).padding(vertical = 14.dp))
        }
    }
}

@Composable
private fun DateStub(day: Long, today: Long, modifier: Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val isToday = day == today
    Column(modifier.alpha(if (day < today) 0.6f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
        TicketTitle((if (isToday) stringResource(Res.string.calendar_today) else SportsDates.weekdayLabel(day)).uppercase(), 16.sp, color = if (isToday) colors.accent else colors.textMuted)
        TicketTitle(CivilTime.at(day, LiveTvTimeZones.SYSTEM).day.toString(), 40.sp, Modifier.padding(top = 3.dp), if (isToday) colors.accent else colors.textPrimary)
        TicketTitle(SportsDates.monthLabel(day).uppercase(), 16.sp, color = colors.textMuted)
    }
}

/** On a slanted chip, such as Season premiere. */
@Composable
private fun SlantedTag(text: String) {
    val colors = MaterialTheme.nuvio.colors
    TicketTitle(text.uppercase(), 15.sp, Modifier.clip(SlantedShape).background(colors.accent).padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 3.dp), colors.onAccent)
}

private val BigTags = setOf(CalendarTag.SERIES_PREMIERE, CalendarTag.SEASON_PREMIERE, CalendarTag.SEASON_FINALE, CalendarTag.SERIES_FINALE)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryOnDay(item: CalendarItem, open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val e = item.entry
    val hits by CalendarGuide.hits.collectAsStateWithLifecycle()
    val hit = item.episodes.firstNotNullOfOrNull { hits[it.key]?.firstOrNull() }
    val tags = item.episodes.flatMap { it.tags }.distinct()
    val big = if (item.count > 1) null else tags.firstOrNull { it in BigTags }
    val tag = if (item.count > 1) pluralStringResource(Res.plurals.calendar_episode_count, item.count, item.count) else big?.let { stringResource(it.labelRes) }
    val about = listOfNotNull(
        e.airMs?.let { formatClock(it) },
        e.network ?: if (e.streaming && e.kind == CalendarKind.EPISODE) stringResource(Res.string.livetv_calendar_streaming) else null,
    ) + tags.filter { it != big }.map { stringResource(it.labelRes) } + listOfNotNull(if (item.watched) stringResource(Res.string.livetv_calendar_watched) else null)
    val still = if (e.spoiler) null else e.episodeImage
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = { open(e) }, onLongClick = { hold(e) }).alpha(if (item.watched) 0.55f else 1f)) {
        if (tag != null || about.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (tag != null) SlantedTag(tag)
                if (about.isNotEmpty()) Text(about.joinToString(" · "), color = colors.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false).widthIn(max = 230.dp).fillMaxWidth().aspectRatio(16f / 9f).background(colors.background)) {
                WidePicture(still ?: e.background, e.poster)
            }
            Column(Modifier.weight(1f).padding(start = 11.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
                Text(e.title, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                (item.code ?: e.note)?.let { TicketTitle(it.uppercase(), 16.sp, Modifier.padding(top = 5.dp), colors.accent) }
                val name = listOfNotNull(e.episodeTitle.takeIf { !e.spoiler && item.episodes.size == 1 }, e.note.takeIf { item.code != null }).joinToString(" · ")
                if (name.isNotBlank()) {
                    Text(name, Modifier.padding(top = 2.dp), color = colors.textMuted, style = MaterialTheme.typography.bodySmall, maxLines = if (hit == null && e.title.length <= 22) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (hit != null) {
            val onTv = listOfNotNull(
                hit.channelName, formatClock(hit.startMs),
                if (CalendarGuide.isRecording(hit)) stringResource(Res.string.livetv_calendar_rec_badge) else null,
                if (CalendarGuide.isReminder(hit)) stringResource(Res.string.livetv_calendar_reminder_badge) else null,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp), tint = colors.accent)
                Text(onTv.joinToString(" · "), color = colors.accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A wide picture, or the whole poster in front of itself out of focus when that is all there is. */
@Composable
private fun BoxScope.WidePicture(wide: String?, poster: String?) {
    if (wide != null) AsyncImage(wide, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else if (poster != null) {
        AsyncImage(poster, null, Modifier.fillMaxSize().blur(18.dp).alpha(0.5f), contentScale = ContentScale.Crop)
        AsyncImage(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun GameOnDay(e: CalendarEntry, open: (CalendarEntry) -> Unit) {
    val now = LiveTvClock.nowMs()
    val ev = calendarGame(e, now) ?: return
    val follows by SportsRepository.follows.collectAsStateWithLifecycle()
    val settings by SportsRepository.settings.collectAsStateWithLifecycle()
    val matches by SportsRepository.matches.collectAsStateWithLifecycle()
    TicketGame(ev, follows, now, use24h(), settings.hideScores, matches[ev.id]?.size, onClick = { open(e) })
}

// ---- Week and Month ----

/** A grid of days with the picked day's ticket under it. [lead] places stay empty before the first day. */
@Composable
internal fun CalendarGrid(
    label: String, days: List<Long>, lead: Int, firstWeekday: Int, byDay: Map<Long, List<CalendarItem>>, today: Long, selected: Long,
    onPrevious: () -> Unit, onNext: () -> Unit, onPick: (Long) -> Unit,
    open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item(key = "grid") {
            Column(Modifier.fillMaxWidth().widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onPrevious) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(Res.string.action_previous), Modifier.size(30.dp), tint = colors.textPrimary) }
                    Box(Modifier.weight(1f), Alignment.Center) { TicketTitle(label.uppercase(), 25.sp) }
                    IconButton(onNext) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(Res.string.action_next), Modifier.size(30.dp), tint = colors.textPrimary) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(7) { index ->
                        val weekday = (firstWeekday - 1 + index) % 7
                        val isToday = today in days && SportsDates.weekdayIndex(today) == weekday
                        Box(Modifier.weight(1f), Alignment.Center) { TicketTitle(localizedShortWeekdayName(weekday).uppercase(), 16.sp, color = if (isToday) colors.accent else colors.textMuted) }
                    }
                }
                (List<Long?>(lead) { null } + days).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(7) { index ->
                            Box(Modifier.weight(1f)) { week.getOrNull(index)?.let { day -> DayCell(day, byDay[day].orEmpty(), day == today, day == selected) { onPick(day) } } }
                        }
                    }
                }
            }
        }
        item(key = "day") { Box(Modifier.padding(top = 12.dp)) { DayTicket(selected, byDay[selected].orEmpty(), today, open, hold) } }
    }
}

@Composable
private fun DayCell(day: Long, items: List<CalendarItem>, isToday: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(4.dp)
    val top = (items.firstOrNull { it.entry.kind != CalendarKind.GAME } ?: items.firstOrNull())?.entry
    val game = top?.kind == CalendarKind.GAME
    val art = top?.let { e -> if (e.spoiler) e.background ?: e.poster else e.poster ?: e.background }
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.75f).clip(shape).background(colors.surfaceCard)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = SportsDates.dayLabel(day) },
    ) {
        if (art != null) {
            // A game brings a round logo, which has to stay whole.
            AsyncImage(art, null, Modifier.fillMaxSize().then(if (game) Modifier.padding(start = 9.dp, end = 9.dp, top = 16.dp) else Modifier), contentScale = if (game) ContentScale.Fit else ContentScale.Crop)
            if (!game) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.48f to Color.Transparent)))
        }
        TicketTitle(
            CivilTime.at(day, LiveTvTimeZones.SYSTEM).day.toString(), 21.sp,
            (if (selected) Modifier.clip(CornerShape).background(colors.accent) else Modifier).padding(start = 7.dp, end = 11.dp, top = 5.dp, bottom = 2.dp),
            when { selected -> colors.onAccent; isToday -> colors.accent; art != null -> colors.textPrimary; else -> colors.textMuted },
        )
        if (items.size > 1) {
            TicketTitle(
                "+${items.size - 1}", 16.sp,
                Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart = 4.dp)).background(colors.background).padding(start = 6.dp, end = 5.dp, top = 4.dp, bottom = 2.dp), colors.accent,
            )
        }
        // Above the picture, which would cover it.
        if (selected) Box(Modifier.matchParentSize().border(2.dp, colors.accent, shape))
    }
}

// ---- Airing today and Following ----

/** A poster with one thing said on its stub. */
@Composable
private fun StubPoster(picture: String?, name: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, mark: @Composable BoxScope.() -> Unit = {}, stub: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val height = 40.dp * ticketScale()
    val shape = TicketShape(corner = 4.dp, notch = 7.dp, cut = -height, horizontal = true)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent.copy(alpha = 0.75f))
            .then(if (selected) Modifier.border(2.5.dp, colors.accent, shape) else Modifier)
            .posterCardClickable(onClick = onClick, onLongClick = onLongClick, zoomCornerRadius = 4.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            if (picture != null) AsyncImage(picture, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().padding(8.dp), Alignment.Center) { TicketTitle(name.uppercase(), 19.sp, maxLines = 4) }
            mark()
        }
        Row(Modifier.fillMaxWidth().height(height).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), content = stub)
    }
}

/** What airs today, as posters with the time on the stub. */
@Composable
internal fun AiringPosters(
    entries: List<CalendarEntry>, loading: Boolean, problem: String?, today: Long, newsAndTalk: Boolean, onNewsAndTalk: (Boolean) -> Unit,
    open: (CalendarEntry) -> Unit, hold: (CalendarEntry) -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val whole: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        GridCells.Adaptive(100.dp), Modifier.fillMaxSize(), contentPadding = pagePadding(),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "top", span = whole) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TicketTitle(SportsDates.dayLabel(today).uppercase(), 25.sp, Modifier.weight(1f).padding(top = 3.dp))
                LabelledSwitch(stringResource(Res.string.livetv_calendar_news_talk), newsAndTalk, onNewsAndTalk)
            }
        }
        if (entries.isEmpty()) item(key = "empty", span = whole) {
            EmptyText(if (loading) stringResource(Res.string.livetv_calendar_looking) else problem ?: stringResource(Res.string.livetv_calendar_airing_empty))
        }
        items(entries, key = { it.key }) { e ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StubPoster(e.poster ?: e.background, e.title, selected = false, onClick = { open(e) }, onLongClick = { hold(e) }) {
                    val time = e.airMs?.let { formatClock(it) }
                    if (time != null) TicketTitle(time, 23.sp, Modifier.padding(top = 3.dp), colors.accent)
                    else TicketTitle(stringResource(Res.string.livetv_calendar_streaming).uppercase(), 18.sp, Modifier.padding(top = 3.dp), colors.textMuted)
                }
                Text(e.title, color = colors.textPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The shows and movies you follow. The stub says when the next episode comes, or why it is followed. */
@Composable
internal fun FollowingPosters(following: List<CalendarFollowing>, entries: List<CalendarEntry>, now: Long, today: Long, open: (CalendarFollow) -> Unit, hold: (CalendarFollow) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    if (following.isEmpty()) {
        Box(Modifier.padding(horizontal = PageEdge)) { EmptyText(stringResource(Res.string.livetv_calendar_following_empty)) }
        return
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = (following.firstOrNull { it.follow.id == selectedId } ?: following.first()).follow
    val minute = now / 60_000L
    val nextDays = remember(following, entries, minute) {
        following.associate { f -> f.follow.id to calendarEntriesOf(f.follow, entries).filter { (it.airMs ?: it.dayMs) >= now || (it.airMs == null && it.dayMs == today) }.minOfOrNull { it.dayMs } }
    }
    Column(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(100.dp), Modifier.weight(1f), contentPadding = PaddingValues(horizontal = PageEdge, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(following, key = { it.follow.id }) { f ->
                val follow = f.follow
                StubPoster(
                    follow.poster ?: follow.background, follow.name, follow.id == selected.id, onClick = { selectedId = follow.id }, onLongClick = { hold(follow) },
                    mark = { if (f.bell) BellCorner() },
                ) {
                    val next = nextDays[follow.id]
                    if (next == null) {
                        val why = f.copy(reasons = f.reasons - CalendarReason.BELL).whyRes ?: Res.string.livetv_calendar_following_tab
                        TicketTitle(stringResource(why).uppercase(), 18.sp, Modifier.padding(top = 3.dp), colors.textMuted)
                    } else if (next == today) {
                        TicketTitle(stringResource(Res.string.calendar_today).uppercase(), 23.sp, Modifier.padding(top = 3.dp), colors.accent)
                    } else {
                        TicketTitle(SportsDates.shortDayLabel(next).uppercase(), 23.sp, Modifier.weight(1f, fill = false).padding(top = 3.dp), colors.accent)
                        TicketTitle(SportsDates.monthLabel(next).uppercase(), 15.sp, Modifier.padding(top = 3.dp), colors.textMuted)
                    }
                }
            }
        }
        val mine = remember(selected, entries) { calendarEntriesOf(selected, entries) }
        val next = mine.firstOrNull { (it.airMs ?: it.dayMs) >= now || (it.airMs == null && it.dayMs == today) }
        val last = mine.lastOrNull { it != next && (it.airMs ?: it.dayMs) < now }
        TicketFrame(
            width = Dp.Unspecified, height = 86.dp * ticketScale(), stubWidth = 96.dp,
            modifier = Modifier.padding(start = PageEdge, end = PageEdge, top = 10.dp, bottom = nuvioSafeBottomPadding(PageEdge)).fillMaxWidth(),
            onClick = { open(selected) }, onLongClick = { hold(selected) },
            stub = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(24.dp), tint = colors.accent)
                    TicketTitle(stringResource(Res.string.livetv_calendar_open).uppercase(), 17.sp, color = colors.accent)
                }
            },
        ) {
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                TicketTitle(selected.name.uppercase(), 24.sp)
                val nextLine = next?.let { e ->
                    stringResource(Res.string.livetv_calendar_next) + " " + listOfNotNull(e.episodeCode, SportsDates.dayLabel(e.dayMs), e.airMs?.let { formatClock(it) }, e.network).joinToString(" · ")
                } ?: stringResource(Res.string.livetv_calendar_nothing_scheduled)
                Text(nextLine, color = if (next != null) colors.textPrimary else colors.textMuted, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (last != null) {
                    val lastLine = stringResource(Res.string.livetv_calendar_last) + " " + listOfNotNull(last.episodeCode, SportsDates.dayLabel(last.dayMs)).joinToString(" · ")
                    Text(lastLine, color = colors.textMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.BellCorner() {
    val colors = MaterialTheme.nuvio.colors
    Icon(
        Icons.Filled.Notifications, stringResource(Res.string.livetv_calendar_following_tab),
        Modifier.align(Alignment.TopStart).clip(CornerShape).background(colors.accent).padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp).size(15.dp), tint = colors.onAccent,
    )
}
