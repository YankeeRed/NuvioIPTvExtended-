package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.SlantedShape
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.livetv.sports.ChannelMatch
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.SportsMatcher
import com.nuvio.app.features.livetv.sports.SportsRecordings
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.TeamInfo
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.iptv_rec_watch
import nuvio.composeapp.generated.resources.iptv_sports_live
import nuvio.composeapp.generated.resources.livetv_calendar_cancel_reminder
import nuvio.composeapp.generated.resources.livetv_sports_highlights
import nuvio.composeapp.generated.resources.livetv_sports_in_days
import nuvio.composeapp.generated.resources.livetv_sports_not_on_channels
import nuvio.composeapp.generated.resources.livetv_sports_on_now
import nuvio.composeapp.generated.resources.livetv_sports_recording_set
import nuvio.composeapp.generated.resources.livetv_sports_remind
import nuvio.composeapp.generated.resources.livetv_sports_reminded
import nuvio.composeapp.generated.resources.livetv_sports_week
import nuvio.composeapp.generated.resources.livetv_sports_you_follow_team
import nuvio.composeapp.generated.resources.ticket_in_hours
import nuvio.composeapp.generated.resources.ticket_on_channels
import nuvio.composeapp.generated.resources.ticket_time_not_set
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val LEAN = 0.09f

/** The strong colors of two teams that meet. Two that look alike are told apart by the second color of one of them. */
internal fun clashColors(first: TeamInfo?, second: TeamInfo?): Pair<Color, Color> {
    val a = bandBase(first)
    val b = bandBase(second)
    if (!alike(a, b)) return clashShade(a) to clashShade(b)
    val otherB = second?.altColor?.let { Color(it) }?.takeIf { it.luminance() in 0.02f..0.7f && !alike(a, it) }
    if (otherB != null) return clashShade(a) to clashShade(otherB)
    val otherA = first?.altColor?.let { Color(it) }?.takeIf { it.luminance() in 0.02f..0.7f && !alike(it, b) }
    if (otherA != null) return clashShade(otherA) to clashShade(b)
    // Nothing to tell them apart with: the second one is a good deal darker.
    return clashShade(a) to lerp(clashShade(b), Color.Black, 0.45f)
}

private fun alike(a: Color, b: Color): Boolean {
    val red = a.red - b.red
    val green = a.green - b.green
    val blue = a.blue - b.blue
    return red * red + green * green + blue * blue < 0.035f
}

/** A team's color that white letters stand on. */
internal fun clashShade(color: Color): Color = when {
    color.luminance() > 0.45f -> lerp(color, Color(0xFF0B0E14), 0.42f)
    color.luminance() > 0.24f -> lerp(color, Color(0xFF0B0E14), 0.2f)
    else -> color
}

private fun light(color: Color) = lerp(color, Color.White, 0.08f)
private fun deep(color: Color) = lerp(color, Color.Black, 0.38f)

/** One color all over, brighter where it starts. */
internal fun Modifier.teamShade(color: Color, end: Color = deep(color)): Modifier = background(Brush.linearGradient(listOf(light(color), color, end)))

/** Two colors beside each other, torn apart along a slanted line. */
internal fun Modifier.clashWide(first: Color, second: Color, gap: Color, stitch: Color): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val top = w * (0.5f + LEAN)
    val bottom = w * (0.5f - LEAN)
    drawRect(Brush.linearGradient(listOf(deep(second), light(second)), Offset(w * 0.45f, 0f), Offset(w, h)))
    drawPath(
        Path().apply { moveTo(0f, 0f); lineTo(top, 0f); lineTo(bottom, h); lineTo(0f, h); close() },
        Brush.linearGradient(listOf(light(first), deep(first)), Offset.Zero, Offset(w * 0.55f, h)),
    )
    drawLine(gap, Offset(top, 0f), Offset(bottom, h), 6.dp.toPx(), StrokeCap.Square)
    drawLine(stitch, Offset(top, 0f), Offset(bottom, h), 1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
}

/** Two colors above each other with a slanted border. */
internal fun Modifier.clashTall(first: Color, second: Color, gap: Color): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val from = h * 0.61f
    val to = h * 0.39f
    drawRect(Brush.linearGradient(listOf(deep(second), light(second)), Offset(0f, h), Offset(w, h * 0.5f)))
    drawPath(
        Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, to); lineTo(0f, from); close() },
        Brush.linearGradient(listOf(light(first), deep(first)), Offset.Zero, Offset(w, h * 0.4f)),
    )
    drawLine(gap, Offset(0f, from), Offset(w, to), 3.dp.toPx(), StrokeCap.Square)
}

/** LIVE on red, or how many are. */
@Composable
internal fun LiveTicketTag(text: String = stringResource(Res.string.iptv_sports_live), size: TextUnit = 15.sp) =
    TicketTitle(text.uppercase(), size, Modifier.clip(SlantedShape).background(SportsLiveRed).padding(horizontal = 9.dp, vertical = 3.dp), Color.White)

/** The last results as squares, the newest last. */
@Composable
internal fun FormTiles(results: List<Char>, size: Dp = 18.dp) {
    val colors = MaterialTheme.nuvio.colors
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        results.takeLast(5).forEach { result ->
            val won = result == 'W'
            Box(Modifier.size(size).clip(RoundedCornerShape(3.dp)).background(if (won) colors.accent else Color.Black.copy(alpha = if (result == 'L') 0.42f else 0.2f)), Alignment.Center) {
                TicketTitle(result.toString(), (size.value * 0.78f).sp, Modifier.padding(top = 1.dp), if (won) colors.onAccent else Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

/** "in 3 days", "in 21 h" or "in 12 min": short enough for a stub. */
@Composable
internal fun shortCountdown(startMs: Long, now: Long): String {
    val minutes = ((startMs - now) / 60_000L).toInt()
    return when {
        minutes >= 24 * 60 -> pluralStringResource(Res.plurals.livetv_sports_in_days, minutes / (24 * 60), minutes / (24 * 60))
        minutes >= 60 -> stringResource(Res.string.ticket_in_hours, minutes / 60)
        else -> countdownLabel(startMs, now)
    }
}

private fun loserOf(ev: SportsEvent, sides: List<Side>, showScore: Boolean): Side? =
    if (showScore && ev.state == GameState.POST && sides.any { it.winner }) sides.firstOrNull { !it.winner } else null

/** One team of a small ticket: logo, name, and what there is to say about it. */
@Composable
private fun ColumnScope.ClashTeam(ev: SportsEvent, side: Side, sport: Sport, followed: Boolean, dim: Boolean, showScore: Boolean, hideScores: Boolean) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        Modifier.weight(1f).fillMaxWidth().alpha(if (dim) 0.6f else 1f).padding(start = 11.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TeamLogo(side.team, 28.dp)
        TicketTitle(side.rankedName.uppercase(), 23.sp, Modifier.weight(1f, fill = false).padding(top = 2.dp), Color.White)
        if (followed) Icon(Icons.Filled.Star, stringResource(Res.string.livetv_sports_you_follow_team), Modifier.size(14.dp), tint = colors.accent)
        val record = side.record?.takeIf { !hideScores && it.isNotBlank() && (sport == Sport.AMERICAN_FOOTBALL && ev.state != GameState.POST || ev.state == GameState.PRE) }
        if (record != null) Text(record, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        OffenseMarker(side, sport, !hideScores && ev.state == GameState.LIVE, 16.dp)
        if (showScore) {
            Spacer(Modifier.weight(0.01f))
            TicketTitle(side.score ?: "–", 26.sp, Modifier.padding(top = 2.dp), Color.White)
        }
    }
}

/** The stub of a game: how it stands, or when it starts and the bell. */
@Composable
private fun GameStub(ev: SportsEvent, reminded: Boolean, now: Long, use24h: Boolean, hideScores: Boolean, day: Boolean, playable: Boolean, onHighlights: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    Column(Modifier.fillMaxSize().padding(horizontal = 3.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        when (ev.state) {
            GameState.LIVE -> {
                LiveTicketTag()
                Spacer(Modifier.height(5.dp))
                val clock = if (ev.hasScore && !hideScores) cornerStatus(ev, use24h, hideScores).replace(" · ", " ") else stringResource(Res.string.livetv_sports_on_now)
                if (clock.length <= 10) TicketTitle(clock.uppercase(), 17.sp) else StubLine(clock, colors.textPrimary, maxLines = 2)
                if (playable) Icon(Icons.Filled.PlayArrow, null, Modifier.padding(top = 3.dp).size(22.dp), tint = colors.accent)
            }
            GameState.PRE -> {
                if (day) TicketTitle(SportsDates.shortDayLabel(ev.startMs).uppercase(), 16.sp, color = colors.textMuted)
                if (ev.hasTime) {
                    TicketTitle(startLabel(ev, use24h), if (use24h) 24.sp else 20.sp, Modifier.padding(top = 3.dp))
                    if (!day) StubLine(shortCountdown(ev.startMs, now), colors.textMuted, maxLines = 2)
                    StubBell(ev, reminded)
                } else StubLine(if (ev.noteCode == "tbc") stringResource(Res.string.ticket_time_not_set) else startLabel(ev, use24h), colors.textMuted, maxLines = 3)
            }
            else -> {
                StubLine(cornerStatus(ev, use24h, hideScores), colors.textMuted, maxLines = 2)
                if (day) TicketTitle(SportsDates.dayLabel(ev.startMs).substringAfter(' ').uppercase(), 20.sp, Modifier.padding(top = 3.dp))
                if (onHighlights != null && ev.state == GameState.POST) {
                    val label = stringResource(Res.string.livetv_sports_highlights)
                    Column(Modifier.fillMaxWidth().heightIn(min = 38.dp).clickable(onClickLabel = label, role = Role.Button, onClick = onHighlights), Arrangement.Center, Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp), tint = colors.accent)
                        StubLine(label, colors.accent)
                    }
                } else if (day) ev.week?.let { StubLine(stringResource(Res.string.livetv_sports_week, it), colors.textMuted) }
            }
        }
    }
}

@Composable
private fun StubBell(ev: SportsEvent, reminded: Boolean) {
    val colors = MaterialTheme.nuvio.colors
    Box(
        Modifier.fillMaxWidth().height(38.dp).clickable(
            onClickLabel = stringResource(if (reminded) Res.string.livetv_calendar_cancel_reminder else Res.string.livetv_sports_remind), role = Role.Button,
        ) { SportsRepository.toggleReminder(ev) },
        Alignment.Center,
    ) {
        Icon(
            if (reminded) Icons.Filled.Notifications else Icons.Outlined.NotificationsNone, stringResource(if (reminded) Res.string.livetv_sports_reminded else Res.string.livetv_sports_remind),
            Modifier.size(21.dp), tint = if (reminded) colors.accent else colors.textMuted,
        )
    }
}

internal val ClashTicketWidth = 306.dp

/** A game as a small ticket: the teams above each other on their colors, with the time and the bell on the stub. */
@Composable
internal fun ClashTicket(
    ev: SportsEvent,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    /** Whether the stub names the day too; not needed under the name of a day. */
    day: Boolean = true,
    /** A tap plays it. */
    playable: Boolean = false,
    onHighlights: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val showScore = ev.hasScore && !hideScores
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = width, height = 98.dp * scale, stubWidth = 76.dp, modifier = if (width == Dp.Unspecified) modifier.fillMaxWidth() else modifier, onClick = onClick, onLongClick = onLongClick,
        stub = { GameStub(ev, follows.reminders.any { it.eventId == ev.id }, now, use24h, hideScores, day, playable, onHighlights) },
    ) {
        if (sides.size == 2) {
            val (first, second) = clashColors(sides[0].team, sides[1].team)
            val loser = loserOf(ev, sides, showScore)
            Column(Modifier.fillMaxSize().clashTall(first, second, colors.background).padding(vertical = 2.dp)) {
                sides.forEach { ClashTeam(ev, it, sport, follows.followsTeam(ev.leagueId, it.team.id), it === loser, showScore, hideScores) }
            }
        } else {
            Column(
                Modifier.fillMaxSize().teamShade(clashShade(leagueColor(league))).padding(horizontal = 13.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                TicketTitle(eventHeadline(ev, league).uppercase(), 23.sp, color = Color.White, maxLines = 2)
                val about = if (ev.standings.isNotEmpty() && !hideScores) {
                    ev.standings.take(3).joinToString("   ") { listOf(it.pos, it.name).filter(String::isNotBlank).joinToString(" ") }
                } else ev.displaySubtitle() ?: ev.displayNote()
                if (about != null) Text(about, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (ev.state == GameState.LIVE) TicketProgress(progressOf(ev, now), Modifier.align(Alignment.BottomStart))
        if (ev.state != GameState.POST && ev.hasTime && SportsRecordings.forEvent(ev) != null) {
            Icon(Icons.Filled.FiberManualRecord, stringResource(Res.string.livetv_sports_recording_set), Modifier.align(Alignment.TopEnd).padding(5.dp).size(13.dp), tint = SportsLiveRed)
        }
    }
}

/** What is said under a game's ticket: a small mark, then its league and where it can be seen. */
@Composable
internal fun ClashCaption(text: String, modifier: Modifier = Modifier, mark: @Composable () -> Unit) {
    if (text.isBlank()) return
    Row(modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        mark()
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.nuvio.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun channelsText(channels: Int?): String? = when {
    channels == null -> null
    channels == 0 -> stringResource(Res.string.livetv_sports_not_on_channels)
    else -> pluralStringResource(Res.plurals.ticket_on_channels, channels, channels)
}

/** A game's small ticket with its line under it. */
@Composable
internal fun GameTicket(
    ev: SportsEvent,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    channels: Int?,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    day: Boolean = true,
    showLeague: Boolean = true,
    onHighlights: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val league = SportsCatalog.league(ev.leagueId)
    val known = channels.takeIf { ev.state != GameState.POST }
    val situation = ev.situation?.takeIf { !hideScores && ev.state == GameState.LIVE }
    Column(if (width == Dp.Unspecified) modifier.fillMaxWidth() else modifier.width(width)) {
        ClashTicket(ev, follows, now, use24h, hideScores, width = width, day = day, onHighlights = onHighlights, onClick = onClick)
        ClashCaption(listOfNotNull(league?.short.takeIf { showLeague }, channelsText(known), situation).joinToString(" · ")) {
            if (showLeague) LeagueMark(league, 17.dp)
            else if (known != null) Icon(Icons.Filled.LiveTv, null, Modifier.size(15.dp), tint = MaterialTheme.nuvio.colors.let { if (known > 0) it.accent else it.textMuted })
        }
    }
}

/** A game as the big ticket: the teams' colors torn apart, [plate] in the middle, and [stub] under the tear. */
@Composable
internal fun ClashCard(
    ev: SportsEvent,
    sides: List<Side>,
    follows: SportsFollows,
    hideScores: Boolean,
    top: String,
    plate: String,
    modifier: Modifier = Modifier,
    mark: Boolean = true,
    height: Dp = 178.dp,
    onTeam: ((TeamInfo) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    about: @Composable ColumnScope.(Side) -> Unit,
    stub: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val foot = 60.dp * scale
    val shape = TicketShape(corner = 4.dp, notch = 9.dp, cut = -foot, horizontal = true)
    val showScore = ev.hasScore && !hideScores
    val two = sides.size == 2
    val ground = if (two) clashColors(sides[0].team, sides[1].team).let { (first, second) -> Modifier.clashWide(first, second, colors.background, colors.accent) }
        else Modifier.teamShade(clashShade(leagueColor(league)))
    Column(modifier.fillMaxWidth().clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Box(Modifier.fillMaxWidth().height(height * scale).then(ground)) {
            if (two) {
                val loser = loserOf(ev, sides, showScore)
                Row(Modifier.fillMaxSize().padding(top = 40.dp)) {
                    sides.forEach { side ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight().then(if (onTeam != null) Modifier.clickable(onClickLabel = side.team.name) { onTeam(side.team) } else Modifier)
                                .alpha(if (side === loser) 0.65f else 1f).padding(horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            TeamLogo(side.team, 70.dp)
                            Spacer(Modifier.height(9.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                TicketTitle(side.rankedName.uppercase(), if (side.rankedName.length > 16) 20.sp else 26.sp, Modifier.weight(1f, fill = false), Color.White)
                                if (follows.followsTeam(ev.leagueId, side.team.id)) Icon(Icons.Filled.Star, stringResource(Res.string.livetv_sports_you_follow_team), Modifier.size(15.dp), tint = colors.accent)
                                OffenseMarker(side, sport, !hideScores && ev.state == GameState.LIVE, size = 18.dp)
                            }
                            about(side)
                        }
                    }
                }
                TicketTitle(
                    plate.uppercase(), if (showScore) 36.sp else 29.sp,
                    Modifier.align(Alignment.TopCenter).padding(top = if (showScore) 48.dp else 54.dp).clip(SlantedShape).background(colors.background).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Column(Modifier.align(Alignment.Center).padding(start = 16.dp, end = 16.dp, top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TicketTitle(eventHeadline(ev, league).uppercase(), 30.sp, color = Color.White, maxLines = 2)
                    (ev.about ?: ev.displaySubtitle())?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mark) LeagueMark(league, 21.dp)
                Text(top, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ev.state == GameState.LIVE) LiveTicketTag()
            }
            if (ev.state == GameState.LIVE) TicketProgress(progressOf(ev, now = LiveTvClock.nowMs()), Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp).height(3.dp))
        }
        Row(Modifier.fillMaxWidth().height(foot).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = stub)
    }
}

/** Two words in tall letters, the second in the accent color, with a line under them. */
@Composable
internal fun RowScope.ClashStubText(first: String, second: String?, detail: String?) {
    val colors = MaterialTheme.nuvio.colors
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TicketTitle(first.uppercase(), 23.sp, Modifier.weight(1f, fill = false))
            if (!second.isNullOrBlank()) TicketTitle(second.uppercase(), 23.sp, color = colors.accent)
        }
        if (!detail.isNullOrBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The state of a game in two parts: "3rd" and "10:18", or the day and the time. */
@Composable
internal fun stateWords(ev: SportsEvent, now: Long, use24h: Boolean, hideScores: Boolean): Pair<String, String?> = when (ev.state) {
    GameState.PRE -> "${dayWord(ev.startMs, now)}${if (ev.hasTime) " ·" else ""}" to if (ev.hasTime) startLabel(ev, use24h) else null
    GameState.LIVE -> cornerStatus(ev, use24h, hideScores).let { text -> if (" · " in text) "${text.substringBefore(" · ")} ·" to text.substringAfter(" · ") else text to null }
    else -> "${cornerStatus(ev, use24h, hideScores)} ·" to dayWord(ev.startMs, now)
}

@Composable
internal fun TicketButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = Icons.Filled.PlayArrow, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        modifier.clip(RoundedCornerShape(4.dp)).background(colors.accent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), tint = colors.onAccent)
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onAccent, maxLines = 1)
    }
}

/** The games that matter most, a big ticket at a time. */
@Composable
internal fun FeaturedTickets(
    games: List<SportsEvent>,
    matches: Map<String, List<ChannelMatch>>,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    onOpen: (SportsEvent) -> Unit,
    onWatch: ((SportsEvent) -> Unit)?,
    modifier: Modifier,
    label: String?,
) {
    val colors = MaterialTheme.nuvio.colors
    val pager = rememberPagerState { games.size }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, pageSpacing = 8.dp, key = { games.getOrNull(it)?.id ?: it }) { page ->
            val ev = games.getOrNull(page) ?: return@HorizontalPager
            FeaturedTicket(ev, matches[ev.id], follows, now, use24h, hideScores, label, { onOpen(ev) }, onWatch?.let { watch -> { watch(ev) } })
        }
        if (games.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            repeat(games.size) { index ->
                val here = index == pager.currentPage
                Box(Modifier.size(if (here) 20.dp else 7.dp, 7.dp).clip(CircleShape).background(if (here) colors.accent else colors.textPrimary.copy(alpha = 0.22f)))
            }
        }
    }
}

@Composable
private fun FeaturedTicket(
    ev: SportsEvent,
    found: List<ChannelMatch>?,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    label: String?,
    onClick: () -> Unit,
    onWatch: (() -> Unit)?,
) {
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val channels = found?.let { SportsMatcher.groupCopies(it).size }
    val where = if (ev.state == GameState.POST) null else if (channels != null && channels > 0) channelsText(channels) else ev.broadcasts.take(2).joinToString(", ").ifBlank { channelsText(channels) }
    val (first, second) = stateWords(ev, now, use24h, hideScores)
    ClashCard(
        ev, sides, follows, hideScores, listOfNotNull(label, league?.name).joinToString(" · "), if (ev.hasScore && !hideScores) "${sides[0].score}–${sides[1].score}" else if (sport.homeFirst) "v" else "at",
        onClick = onClick,
        about = { side -> if (!hideScores) side.record?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1) } },
    ) {
        ClashStubText(first, second, listOfNotNull(where, if (ev.state == GameState.PRE && ev.hasTime) shortCountdown(ev.startMs, now) else ev.displayNote()).joinToString(" · "))
        if (ev.state == GameState.LIVE && onWatch != null && !found.isNullOrEmpty()) TicketButton(stringResource(Res.string.iptv_rec_watch), Modifier.height(42.dp), onClick = onWatch)
        else if (ev.state == GameState.PRE && ev.hasTime) ReminderBell(ev, follows.reminders.any { it.eventId == ev.id }, 42.dp)
    }
}

/** The day's other games in a row; the open one has an accent stub. */
@Composable
internal fun MiniClashTicket(ev: SportsEvent, current: Boolean, use24h: Boolean, hideScores: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val league = SportsCatalog.league(ev.leagueId)
    val sides = ev.ordered(league?.sport ?: Sport.OTHER)
    val showScore = ev.hasScore && !hideScores
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val ink = if (current) colors.onAccent else colors.textPrimary
    TicketFrame(
        width = if (sides.size == 2) 150.dp else 210.dp, height = 58.dp * scale, stubWidth = 58.dp, modifier = Modifier.semantics { selected = current },
        stubColor = if (current) colors.accent else colors.surfaceCard, onClick = if (current) null else onClick,
        stub = {
            val status = cornerStatus(ev, use24h, hideScores)
            Column(Modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (ev.state == GameState.LIVE) LiveTicketTag(size = 13.sp)
                val words = if (ev.state == GameState.LIVE && !showScore) null else status.replace(" · ", " ")
                if (words != null) { if (words.length <= 8) TicketTitle(words.uppercase(), if (ev.state == GameState.LIVE) 14.sp else 18.sp, color = ink) else StubLine(words, ink, maxLines = 2) }
            }
        },
    ) {
        if (sides.size == 2) {
            val (first, second) = clashColors(sides[0].team, sides[1].team)
            val loser = loserOf(ev, sides, showScore)
            Column(Modifier.fillMaxSize().clashTall(first, second, colors.background).padding(vertical = 1.dp)) {
                sides.forEach { side ->
                    Row(Modifier.weight(1f).fillMaxWidth().alpha(if (side === loser) 0.65f else 1f).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        TicketTitle(side.team.abbr.ifBlank { side.team.name.take(3) }.uppercase(), 18.sp, color = Color.White)
                        if (showScore) TicketTitle(side.score ?: "–", 18.sp, color = Color.White)
                    }
                }
            }
        } else Box(Modifier.fillMaxSize().teamShade(clashShade(leagueColor(league))).padding(horizontal = 10.dp), Alignment.CenterStart) {
            TicketTitle(eventHeadline(ev, league).uppercase(), 17.sp, color = Color.White, maxLines = 2)
        }
    }
}
