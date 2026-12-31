package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.partsTicket
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.StubNumber
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.livetv.data.CivilTime
import com.nuvio.app.features.livetv.data.LiveTvTimeZones
import com.nuvio.app.features.livetv.sports.League
import com.nuvio.app.features.livetv.sports.NetworkTile
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.Standings
import com.nuvio.app.features.livetv.sports.StandingsKind
import com.nuvio.app.features.livetv.sports.StandingsRow
import com.nuvio.app.features.livetv.sports.TeamInfo
import com.nuvio.app.features.livetv.ui.ChannelLogo
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.livetv_sports_follow
import nuvio.composeapp.generated.resources.livetv_sports_live_count
import nuvio.composeapp.generated.resources.livetv_sports_n_more
import nuvio.composeapp.generated.resources.livetv_sports_open_name
import nuvio.composeapp.generated.resources.livetv_sports_place_in
import nuvio.composeapp.generated.resources.livetv_sports_table
import nuvio.composeapp.generated.resources.livetv_sports_today
import nuvio.composeapp.generated.resources.livetv_sports_tomorrow
import nuvio.composeapp.generated.resources.livetv_sports_unfollow
import nuvio.composeapp.generated.resources.livetv_sports_yesterday
import nuvio.composeapp.generated.resources.livetv_sports_you_follow_team
import nuvio.composeapp.generated.resources.ticket_choose
import nuvio.composeapp.generated.resources.ticket_games_on_channels
import nuvio.composeapp.generated.resources.ticket_games_word
import nuvio.composeapp.generated.resources.ticket_in_playoffs
import nuvio.composeapp.generated.resources.ticket_leagues_word
import nuvio.composeapp.generated.resources.ticket_out_of_playoffs
import nuvio.composeapp.generated.resources.ticket_won_division
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What a followed team's record is in the table ("13-2", "8-7-1"); null for tables that count points. */
internal fun Standings.recordOf(row: StandingsRow): String? {
    if (kind != StandingsKind.RECORD && kind != StandingsKind.HOCKEY) return null
    val wins = row.values["wins"] ?: return null
    val losses = row.values["losses"] ?: return null
    val third = row.values["otLosses"].takeIf { kind == StandingsKind.HOCKEY } ?: row.values["ties"]?.takeIf { it.isNotBlank() && it != "0" }
    return listOfNotNull(wins, losses, third).joinToString("-")
}

/** "13-2 · 1st in AFC East", as far as the table knows. */
@Composable
internal fun placeLine(table: Standings?, teamId: String): String? {
    val row = table?.find(teamId)?.second ?: return null
    val place = table.placeParts(teamId)?.let { (place, where) -> stringResource(Res.string.livetv_sports_place_in, place, where) }
    return listOfNotNull(table.recordOf(row), place).joinToString(" · ").ifBlank { null }
}

@Composable
internal fun TicketHeading(text: String, modifier: Modifier = Modifier, size: TextUnit = 25.sp) =
    TicketTitle(text.uppercase(), size, modifier.semantics { heading() })

/** A team on its colors. [stub] is what a tap on the end of the ticket does. */
@Composable
internal fun TeamTicket(
    team: TeamInfo?,
    title: String,
    about: String?,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    logo: Dp = 42.dp,
    form: List<Char> = emptyList(),
    base: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    stubWidth: Dp = 62.dp,
    onClick: (() -> Unit)? = null,
    stub: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val shade = base ?: team?.let { clashShade(bandBase(it)) }
    TicketFrame(width = Dp.Unspecified, height = height * scale, stubWidth = stubWidth, modifier = modifier.fillMaxWidth(), onClick = onClick, stub = stub) {
        Row(
            Modifier.fillMaxSize().then(if (shade != null) Modifier.teamShade(shade, end = lerp(shade, colors.surfaceCard, 0.72f)) else Modifier).padding(start = 12.dp, end = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) leading() else TeamLogo(team, logo)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TicketTitle(title.uppercase(), if (title.length > 20) 20.sp else 24.sp, color = if (shade != null) Color.White else colors.textPrimary)
                if (!about.isNullOrBlank()) Text(
                    about, style = MaterialTheme.typography.bodySmall, color = if (shade != null) Color.White.copy(alpha = 0.8f) else colors.textMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (form.isNotEmpty()) FormTiles(form)
            trailing?.invoke()
        }
    }
}

/** A star for the stub: filled for what you follow. */
@Composable
internal fun BoxScope.StarStub(followed: Boolean, onToggle: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    val label = stringResource(if (followed) Res.string.livetv_sports_unfollow else Res.string.livetv_sports_follow)
    Box(Modifier.fillMaxSize().then(if (onToggle != null) Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onToggle) else Modifier), Alignment.Center) {
        Icon(if (followed) Icons.Filled.Star else Icons.Filled.StarBorder, if (onToggle != null) label else null, Modifier.size(25.dp), tint = if (followed) colors.accent else colors.textMuted)
    }
}

/** The way to a table, on a stub. */
@Composable
internal fun BoxScope.TableStub(onClick: () -> Unit) {
    val label = stringResource(Res.string.livetv_sports_table)
    Box(Modifier.fillMaxSize().clickable(onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.Center) {
        TicketTitle("› $label".uppercase(), 17.sp, color = MaterialTheme.nuvio.colors.accent)
    }
}

/** The days of Games as one long ticket, each its own part. */
@Composable
internal fun DayTicket(days: List<Int>, picked: Int, dayStart: (Int) -> Long, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val density = LocalDensity.current
    val scale = density.fontScale.coerceIn(1f, 1.5f)
    val part = 84.dp * scale
    val scroll = rememberScrollState(with(density) { (part * (days.indexOf(picked) - 1).coerceAtLeast(0)).roundToPx() })
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp, vertical = 5.dp)) {
        Row(Modifier.width(part * days.size).height(60.dp * scale).partsTicket(remember(days.size) { List(days.size) { 1f / days.size } })) {
            days.forEach { day ->
                val on = day == picked
                val noon = dayStart(day) + 12 * 3_600_000L
                val name = when (day) {
                    -1 -> stringResource(Res.string.livetv_sports_yesterday)
                    0 -> stringResource(Res.string.livetv_sports_today)
                    1 -> stringResource(Res.string.livetv_sports_tomorrow)
                    else -> SportsDates.weekdayLabel(noon)
                }
                val ink = if (on) colors.onAccent else if (day < 0) colors.textMuted.copy(alpha = 0.7f) else colors.textPrimary
                Column(
                    Modifier.width(part).fillMaxHeight().then(if (on) Modifier.background(colors.accent) else Modifier).selectable(on, role = Role.Tab) { onPick(day) },
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TicketTitle(name.uppercase(), 15.sp, color = ink.copy(alpha = ink.alpha * 0.85f))
                    TicketTitle(CivilTime.at(noon, LiveTvTimeZones.SYSTEM).day.toString(), 26.sp, color = ink)
                }
            }
        }
    }
}

/** Two or three choices, each on its part of a ticket. */
@Composable
internal fun <T> ChoiceTicket(options: List<T>, picked: T, onPick: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(modifier.fillMaxWidth().height(46.dp * scale).partsTicket(List(options.size) { 1f / options.size })) {
        options.forEach { option ->
            val on = option == picked
            Box(Modifier.weight(1f).fillMaxHeight().then(if (on) Modifier.background(colors.accent) else Modifier).selectable(on, role = Role.Tab) { onPick(option) }.padding(horizontal = 8.dp), Alignment.Center) {
                TicketTitle(label(option).uppercase(), 19.sp, color = if (on) colors.onAccent else colors.textMuted)
            }
        }
    }
}

/** Something to press on a ticket that has [icon]s and words. */
@Composable
internal fun FollowTicket(actions: List<Triple<Boolean, String, () -> Unit>>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(modifier.fillMaxWidth().height(52.dp * scale).partsTicket(List(actions.size) { 1f / actions.size })) {
        actions.forEach { (on, name, onClick) ->
            Row(
                Modifier.weight(1f).fillMaxHeight().toggleable(on, role = Role.Checkbox) { onClick() }.padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (on) Icons.Filled.Star else Icons.Filled.StarBorder, null, Modifier.size(19.dp), tint = if (on) colors.accent else colors.textMuted)
                TicketTitle(name.uppercase(), if (name.length > 16) 16.sp else 19.sp, Modifier.weight(1f, fill = false), if (on) colors.accent else colors.textPrimary, maxLines = 2)
            }
        }
    }
}

/** A league with its games of the day. The stub counts them and leads to the league's own page. */
@Composable
internal fun LeagueTicket(league: League?, name: String, live: Int, onChannels: Int?, total: Int, open: Boolean, onToggle: () -> Unit, onOpenLeague: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val arrow by animateFloatAsState(if (open) 180f else 0f)
    TicketFrame(
        width = Dp.Unspecified, height = 60.dp * scale, stubWidth = 68.dp,
        modifier = Modifier.fillMaxWidth().semantics { selected = open }, onClick = onToggle,
        stub = {
            val label = stringResource(Res.string.livetv_sports_open_name, name)
            Column(
                Modifier.fillMaxSize().then(if (onOpenLeague != null) Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onOpenLeague) else Modifier),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) { StubNumber(total.toString(), pluralStringResource(Res.plurals.ticket_games_word, total), 25.sp) }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LeagueMark(league, 36.dp)
            TicketTitle(name.uppercase(), if (name.length > 18) 19.sp else 24.sp, Modifier.weight(1f), if (open) colors.accent else colors.textPrimary)
            if (live > 0) LiveTicketTag(stringResource(Res.string.livetv_sports_live_count, live))
            if (onChannels != null && onChannels > 0) {
                val told = pluralStringResource(Res.plurals.ticket_games_on_channels, onChannels, onChannels)
                Row(Modifier.clearAndSetSemantics { contentDescription = told }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.LiveTv, null, Modifier.size(15.dp), tint = colors.accent)
                    TicketTitle(onChannels.toString(), 20.sp, color = colors.accent)
                }
            }
            Icon(Icons.Filled.ExpandMore, null, Modifier.size(20.dp).rotate(arrow), tint = if (open) colors.accent else colors.textMuted)
        }
    }
}

/** A sport to look around in, with the number of its leagues. */
@Composable
internal fun SportTicket(sport: Sport, leagues: Int, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val name = stringResource(sport.labelRes)
    val ink = if (open) colors.accent else colors.textPrimary
    TicketFrame(
        width = Dp.Unspecified, height = 66.dp * scale, stubWidth = 54.dp, modifier = modifier.semantics { selected = open }, onClick = onClick,
        stub = { Column(horizontalAlignment = Alignment.CenterHorizontally) { StubNumber(leagues.toString(), pluralStringResource(Res.plurals.ticket_leagues_word, leagues), 24.sp, ink) } },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sport.icon, fontSize = 20.sp)
            TicketTitle(name.uppercase(), if (name.length > 12) 17.sp else if (name.length > 8) 18.sp else 21.sp, Modifier.weight(1f), ink, maxLines = 2)
        }
    }
}

/** A league's own channel and what is on it now. */
@Composable
internal fun NetworkTicket(tile: NetworkTile, nowText: String, live: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val lead = tile.lead
    TicketFrame(
        width = Dp.Unspecified, height = 76.dp * scale, stubWidth = 76.dp, modifier = modifier.alpha(if (lead != null) 1f else 0.6f), onClick = onClick, onLongClick = onLongClick,
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(if (lead != null) Icons.Filled.PlayArrow else Icons.Filled.Search, null, Modifier.size(23.dp), tint = if (lead != null) colors.accent else colors.textMuted)
                if (lead == null) TicketTitle(stringResource(Res.string.ticket_choose).uppercase(), 16.sp, color = colors.textMuted)
                else if (tile.others.isNotEmpty()) StubLine(pluralStringResource(Res.plurals.livetv_sports_n_more, tile.others.size, tile.others.size), colors.textMuted)
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (lead != null) ChannelLogo(lead, size = 48.dp)
            else Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(Color(tile.network.color)), Alignment.Center) { TicketTitle(tile.network.mark, 16.sp, color = Color.White) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TicketTitle(tile.network.name.uppercase(), 23.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (live) Box(Modifier.size(7.dp).clip(CircleShape).background(SportsLiveRed))
                    Text(nowText, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---- League tables ----

/** The numbers of a table's row. Wins, losses and ties are one ("13-2"), so the names have room. */
internal class TicketColumn(val label: String, val width: Dp, val key: String, val value: (StandingsRow) -> String)

internal fun ticketColumns(table: Standings): List<TicketColumn> {
    val joined = table.kind == StandingsKind.RECORD || table.kind == StandingsKind.HOCKEY
    val anyTies = table.columns.any { it.key == "ties" }
    val parts = if (joined) setOf("wins", "losses", "ties", "otLosses") else emptySet()
    var done = false
    return table.columns.mapNotNull { column ->
        when {
            column.key !in parts -> TicketColumn(
                column.label,
                when (column.key) { "streak" -> 38.dp; "gamesBehind", "winPercent", "behind", "conf" -> 42.dp; "pointDifferential", "points" -> 34.dp; else -> 25.dp },
                column.key,
            ) { it.values[column.key].orEmpty() }
            done -> null
            else -> {
                done = true
                val three = anyTies || table.kind == StandingsKind.HOCKEY
                TicketColumn(if (table.kind == StandingsKind.HOCKEY) "W-L-OT" else if (three) "W-L-T" else "W-L", if (three) 58.dp else 46.dp, "record") { table.recordOf(it).orEmpty() }
            }
        }
    }
}

/** What a team already knows about the end of the season, in words instead of the feed's letter. */
@Composable
internal fun clinchedText(row: StandingsRow): String? {
    val code = row.clincher ?: return null
    val said = row.clincherText?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        code == "e" -> stringResource(Res.string.ticket_out_of_playoffs)
        code == "x" -> stringResource(Res.string.ticket_in_playoffs)
        said != null && said.contains("division", ignoreCase = true) -> stringResource(Res.string.ticket_won_division)
        else -> said ?: code
    }
}

@Composable
internal fun TableHeading(name: String, columns: List<TicketColumn>) {
    val colors = MaterialTheme.nuvio.colors
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 10.dp, top = 14.dp, bottom = 5.dp), verticalAlignment = Alignment.Bottom) {
        TicketHeading(name, Modifier.weight(1f), 22.sp)
        columns.forEach { Text(it.label, Modifier.width(it.width), style = MaterialTheme.typography.labelSmall, color = colors.textMuted, textAlign = TextAlign.End, maxLines = 1, softWrap = false) }
    }
}

@Composable
internal fun TableRowTicket(table: Standings, row: StandingsRow, columns: List<TicketColumn>, mine: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val team = if (row.athlete) null else TeamInfo(table.leagueId, row.id, row.shortName, row.name, row.abbr, null, row.color, row.altColor, row.logo)
    val shade = team?.let { clashShade(bandBase(it)) }
    val ink = if (shade != null) Color.White else colors.textPrimary
    val shape = RoundedCornerShape(4.dp)
    val note = clinchedText(row)
    Row(
        Modifier.fillMaxWidth().height(47.dp * scale).clip(shape).then(if (shade != null) Modifier.teamShade(shade, end = lerp(shade, colors.surfaceCard, 0.6f)) else Modifier.background(colors.surfaceCard))
            .then(if (mine) Modifier.border(1.5.dp, colors.accent, shape) else Modifier).clickable(onClick = onClick).alpha(if (row.clincher == "e") 0.6f else 1f).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(34.dp).fillMaxHeight().background(Color.Black.copy(alpha = 0.34f)), Alignment.Center) {
            row.zone?.let { Box(Modifier.align(Alignment.CenterStart).width(4.dp).fillMaxHeight().background(Color(it.color))) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TicketTitle(row.pos.toString(), 21.sp, color = Color.White)
                row.change?.let { Text(if (it > 0) "▲" else "▼", fontSize = 8.sp, lineHeight = 8.sp, color = if (it > 0) Color(0xFF5BD08A) else Color(0xFFFF7A6B)) }
            }
        }
        if (team != null) { Spacer(Modifier.width(9.dp)); TeamLogo(team, 30.dp) }
        Column(Modifier.weight(1f).padding(horizontal = 9.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TicketTitle(row.shortName.ifBlank { row.name }.uppercase(), 20.sp, Modifier.weight(1f, fill = false), ink)
                if (mine) Icon(Icons.Filled.Star, stringResource(Res.string.livetv_sports_you_follow_team), Modifier.size(13.dp), tint = colors.accent)
            }
            if (note != null) Text(note, fontSize = 10.5.sp, lineHeight = 12.sp, color = ink.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        columns.forEach { column ->
            val value = column.value(row)
            val won = column.key == "streak" && value.startsWith("W")
            Text(
                value, Modifier.width(column.width), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                fontWeight = if (column.key == "points" || column.key == "record" || won) FontWeight.Bold else FontWeight.Normal,
                color = if (won) colors.accent else if (column.key == "points" || column.key == "record") ink else ink.copy(alpha = 0.78f),
            )
        }
    }
}

/** A row of a settings sheet that is torn off from the next. */
@Composable
internal fun DashedLine(modifier: Modifier = Modifier) {
    val color = MaterialTheme.nuvio.colors.textPrimary.copy(alpha = 0.16f)
    Box(modifier.fillMaxWidth().height(1.dp).drawBehind {
        drawLine(color, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
    })
}
