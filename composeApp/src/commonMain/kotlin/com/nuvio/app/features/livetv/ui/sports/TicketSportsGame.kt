package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.TicketFrame
import com.nuvio.app.features.livetv.sports.ChannelMatch
import com.nuvio.app.features.livetv.sports.GameExtras
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsChannelRowInfo
import com.nuvio.app.features.livetv.sports.SportsDates
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.Standings
import com.nuvio.app.features.livetv.sports.TeamInfo
import com.nuvio.app.features.livetv.sports.measured
import com.nuvio.app.features.livetv.sports.rateBadge
import com.nuvio.app.features.livetv.sports.tier
import com.nuvio.app.features.livetv.ui.ChannelLogo
import kotlin.math.roundToInt
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.iptv_sports_maybe_label
import nuvio.composeapp.generated.resources.iptv_sports_postponed
import nuvio.composeapp.generated.resources.iptv_sports_showing_it_label
import nuvio.composeapp.generated.resources.iptv_sports_win_chance_short
import nuvio.composeapp.generated.resources.livetv_sports_match_your_pick
import nuvio.composeapp.generated.resources.livetv_sports_not_on_channels
import nuvio.composeapp.generated.resources.livetv_sports_used_backup
import nuvio.composeapp.generated.resources.sports_channel_best
import nuvio.composeapp.generated.resources.sports_channel_check_checking
import nuvio.composeapp.generated.resources.ticket_find_channel_help
import nuvio.composeapp.generated.resources.ticket_find_one
import nuvio.composeapp.generated.resources.ticket_hours_short
import nuvio.composeapp.generated.resources.ticket_time_not_set
import org.jetbrains.compose.resources.stringResource

private val nameSeams = Regex("""\s*[•|·]\s*""")

/**
 * The channels of a game often share most of a long name ("Provider • List • USA | CBS Miami").
 * For each name: the part that tells it from the others, and then the rest.
 */
internal fun tellApart(names: List<String>): Map<String, Pair<String, String?>> {
    val split = names.distinct().associateWith { name -> name.split(nameSeams).filter { it.isNotBlank() } }
    val often = HashMap<String, Int>()
    split.values.forEach { parts -> parts.map(String::lowercase).distinct().forEach { often[it] = (often[it] ?: 0) + 1 } }
    return split.mapValues { (name, parts) ->
        val fit = parts.withIndex().filter { it.value.length >= 3 }
        if (parts.size < 2 || fit.isEmpty()) name to null
        else {
            // The rarest part; of equally rare ones the last, where the channel itself is named.
            val own = fit.minWith(compareBy<IndexedValue<String>> { often[it.value.lowercase()] ?: 0 }.thenByDescending { it.index })
            own.value to parts.filterIndexed { index, _ -> index != own.index }.joinToString(" · ")
        }
    }
}

/** The game's big ticket: when it is, the teams with their place and last results, and where it stands. */
@Composable
internal fun ScoreTicket(
    ev: SportsEvent,
    sides: List<Side>,
    follows: SportsFollows,
    table: Standings?,
    extras: GameExtras?,
    matches: List<ChannelMatch>,
    now: Long,
    use24h: Boolean,
    hide: Boolean,
    onTeam: (TeamInfo) -> Unit,
) {
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val plate = when {
        ev.hasScore && !hide -> "${sides[0].score}–${sides[1].score}"
        ev.state == GameState.PRE && ev.hasTime -> startLabel(ev, use24h)
        else -> if (sport.homeFirst) "v" else "at"
    }
    val networks = (listOfNotNull(matches.firstOrNull()?.channel?.name?.takeIf { it.isNotBlank() && ev.state == GameState.PRE && ev.broadcasts.isEmpty() }) + ev.broadcasts).distinct().take(3)
    val detail = listOfNotNull(
        ev.situation?.takeIf { !hide }, ev.displaySubtitle()?.takeIf { sides.size == 2 }, extras?.venue?.takeIf { venue -> ev.subtitle?.contains(venue, ignoreCase = true) != true },
        networks.joinToString(", ").ifBlank { null },
    ).joinToString(" · ")
    ClashCard(
        ev, sides, follows, hide, "${SportsDates.weekdayName(ev.startMs)} ${SportsDates.dayLabel(ev.startMs).substringAfter(' ')}", plate, mark = false, height = 208.dp, onTeam = onTeam,
        about = { side ->
            val row = table?.find(side.team.id)?.second
            val win = if (side.home) extras?.homeWin else extras?.awayWin
            val line = if (hide) "" else listOfNotNull(
                side.record?.takeIf { it.isNotBlank() } ?: row?.let { table?.recordOf(it) }, row?.pos?.let { Standings.ordinal(it) },
                win?.takeIf { ev.state == GameState.PRE }?.let { stringResource(Res.string.iptv_sports_win_chance_short, it.roundToInt()) },
            ).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val form = extras?.form?.firstOrNull { it.teamId == side.team.id || it.team.equals(side.team.name, true) }?.results?.mapNotNull { it.firstOrNull() } ?: row?.form?.toList()
            if (!hide && !form.isNullOrEmpty()) { Spacer(Modifier.height(7.dp)); FormTiles(form.map(Char::uppercaseChar)) }
        },
    ) {
        val minutes = (ev.startMs - now) / 60_000L
        when {
            ev.state == GameState.PRE && !ev.hasTime -> ClashStubText(if (ev.noteCode == "tbc") stringResource(Res.string.ticket_time_not_set) else ev.displayNote() ?: startLabel(ev, use24h), null, detail)
            ev.state == GameState.PRE && minutes >= 24 * 60 -> ClashStubText(shortCountdown(ev.startMs, now), stringResource(Res.string.ticket_hours_short, (minutes / 60 % 24).toInt()), detail)
            ev.state == GameState.PRE -> ClashStubText(countdownLabel(ev.startMs, now), null, detail)
            ev.state == GameState.OFF -> ClashStubText(ev.displayStatus() ?: stringResource(Res.string.iptv_sports_postponed), null, detail)
            else -> { val (first, second) = stateWords(ev, now, use24h, hide); ClashStubText(first, second, detail) }
        }
    }
}

/** A channel that shows the game. What tells it from the others comes first. */
@Composable
internal fun GameChannelTicket(
    row: SportsChannelRowInfo,
    shown: Pair<String, String?>,
    tags: List<String>,
    line: Pair<Color, String>?,
    detail: String?,
    problem: Boolean,
    best: Boolean,
    checking: Boolean,
    onPlay: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val match = row.match
    val quality = row.quality
    TicketFrame(
        width = Dp.Unspecified, height = 82.dp * scale, stubWidth = 68.dp, modifier = Modifier.fillMaxWidth().alpha(if (problem) 0.6f else 1f), onClick = onPlay, onLongClick = onLongPress,
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                quality?.let { TicketTitle((it.tier ?: it.rateBadge ?: it.label).uppercase(), if (it.tier != null) 20.sp else 15.sp, color = if (it.measured) colors.textPrimary else colors.textMuted) }
                Icon(Icons.Filled.PlayArrow, stringResource(Res.string.action_play), Modifier.size(23.dp), tint = colors.accent)
                if (quality?.tier != null) quality.rateBadge?.let { StubLine(it, colors.textMuted) }
            }
        },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            ChannelLogo(match.channel, size = 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    TicketTitle(shown.first.uppercase(), if (shown.first.length > 24) 17.sp else 21.sp, Modifier.weight(1f, fill = false))
                    if (best) TicketTag(stringResource(Res.string.sports_channel_best), size = 13.sp)
                    if (row.copies > 1) Text("+${row.copies - 1}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                }
                Text(
                    listOfNotNull(tags.joinToString(" ").ifBlank { null }, shown.second, match.channel.sourceName.takeIf { it.isNotBlank() && shown.second?.contains(it, ignoreCase = true) != true }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val state = when {
                    checking -> stringResource(Res.string.sports_channel_check_checking)
                    row.usedBackup -> stringResource(Res.string.livetv_sports_used_backup)
                    match.score >= 150 -> stringResource(Res.string.livetv_sports_match_your_pick)
                    !match.sure -> stringResource(Res.string.iptv_sports_maybe_label)
                    line == null -> stringResource(Res.string.iptv_sports_showing_it_label)
                    else -> null
                }
                val color = line?.first ?: if (match.sure) Color(0xFF5FD38D) else colors.textMuted
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                    Text(
                        listOfNotNull(line?.second, state).joinToString(" · ").ifBlank { detail.orEmpty() }, Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (detail != null && (line != null || state != null)) Text(detail, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** No channel shows the game: a way to look for one by name. */
@Composable
internal fun FindChannelTicket(onFind: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 82.dp * scale, stubWidth = 82.dp, modifier = Modifier.fillMaxWidth(), onClick = onFind,
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.Search, null, Modifier.size(23.dp), tint = colors.accent)
                TicketTitle(stringResource(Res.string.ticket_find_one).uppercase(), 16.sp, color = colors.accent)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(start = 15.dp, end = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            TicketTitle(stringResource(Res.string.livetv_sports_not_on_channels).uppercase(), 22.sp)
            Text(stringResource(Res.string.ticket_find_channel_help), style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A replay, a recording or a highlight of a finished game. */
@Composable
internal fun AgainTicket(title: String, about: String, tag: String?, full: Boolean, sides: List<Side>, onPlay: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    TicketFrame(
        width = Dp.Unspecified, height = 74.dp * scale, stubWidth = 78.dp, modifier = Modifier.fillMaxWidth(), onClick = onPlay,
        stub = {
            Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Filled.PlayArrow, stringResource(Res.string.action_play), Modifier.size(25.dp), tint = colors.accent)
                if (tag != null) StubLine(tag, if (full) colors.accent else colors.textMuted, maxLines = 2)
            }
        },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (sides.size == 2) {
                val (first, second) = clashColors(sides[0].team, sides[1].team)
                Box(Modifier.width(14.dp).fillMaxHeight().clashTall(first, second, colors.background))
            }
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(about, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How many channels showed a finished game; a tap lists them. */
@Composable
internal fun ChannelsFoldTicket(count: Int, title: String, about: String, open: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val ink = if (open) colors.accent else colors.textPrimary
    TicketFrame(
        width = Dp.Unspecified, height = 62.dp * scale, stubWidth = 68.dp, modifier = Modifier.fillMaxWidth(), onClick = onToggle,
        stub = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TicketTitle(count.toString(), 25.sp, color = ink)
                Icon(Icons.Filled.ExpandMore, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), tint = ink)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 15.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, style = MaterialTheme.typography.labelSmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
