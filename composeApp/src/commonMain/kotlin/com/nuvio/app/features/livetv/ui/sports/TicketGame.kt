package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.iptv_sports_live
import nuvio.composeapp.generated.resources.livetv_sports_coming_up
import nuvio.composeapp.generated.resources.livetv_sports_on_now
import nuvio.composeapp.generated.resources.livetv_sports_you_follow_team
import org.jetbrains.compose.resources.stringResource

/** A game on a ticket: when and in which league, and the two teams in tall letters on their colors. */
@Composable
internal fun TicketGame(
    ev: SportsEvent,
    follows: SportsFollows,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    /** How many of your channels show it (null: not looked yet). */
    channels: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val showScore = ev.hasScore && !hideScores
    val live = ev.state == GameState.LIVE
    Row(
        modifier.fillMaxWidth().heightIn(min = 98.dp).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val said = @Composable { text: String, color: Color, modifier: Modifier ->
                    Text(text, modifier, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                when (ev.state) {
                    GameState.LIVE -> {
                        SportsBadge(stringResource(Res.string.iptv_sports_live), SportsLiveRed)
                        said(if (showScore) cornerStatus(ev, use24h, hideScores) else stringResource(Res.string.livetv_sports_on_now), colors.textPrimary, Modifier.weight(1f, fill = false))
                    }
                    GameState.PRE -> {
                        said(startLabel(ev, use24h), colors.accent, Modifier)
                        said(if (ev.hasTime) countdownLabel(ev.startMs, now) else ev.displayNote() ?: stringResource(Res.string.livetv_sports_coming_up), colors.textSecondary, Modifier.weight(1f, fill = false))
                    }
                    else -> said(cornerStatus(ev, use24h, hideScores), colors.textSecondary, Modifier.weight(1f, fill = false))
                }
                LeagueMark(league, 16.dp)
                said(league?.short.orEmpty(), colors.textSecondary, Modifier)
            }
            if (sides.size == 2) {
                val loser = if (showScore && ev.state == GameState.POST && sides.any { it.winner }) sides.firstOrNull { !it.winner } else null
                val (first, second) = clashColors(sides[0].team, sides[1].team)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).clashTall(first, second, colors.surfaceCard)) { sides.forEach { side ->
                    val color = if (side === loser) Color.White.copy(alpha = 0.6f) else Color.White
                    Row(Modifier.fillMaxWidth().height(37.dp).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TeamLogo(side.team, 26.dp)
                        TicketTitle(side.rankedName.uppercase(), 21.sp, Modifier.weight(1f, fill = false).padding(top = 2.dp), color)
                        if (follows.followsTeam(ev.leagueId, side.team.id)) {
                            Icon(Icons.Filled.Star, stringResource(Res.string.livetv_sports_you_follow_team), Modifier.size(14.dp), tint = colors.accent)
                        }
                        if (!hideScores && !showScore) side.record?.takeIf { it.isNotBlank() }?.let { record ->
                            Text(record, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        if (live && !hideScores) OffenseMarker(side, sport, true)
                        if (showScore) {
                            Spacer(Modifier.weight(0.01f))
                            TicketTitle(side.score ?: "–", 24.sp, Modifier.padding(top = 2.dp), color)
                        }
                    }
                } }
            } else {
                Text(eventHeadline(ev, league), color = colors.textPrimary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val about = if (ev.standings.isNotEmpty() && !hideScores) {
                    ev.standings.take(3).joinToString("   ") { listOf(it.pos, it.name).filter(String::isNotBlank).joinToString(" ") }
                } else ev.displaySubtitle()
                if (about != null) Text(about, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val bell = ev.state == GameState.PRE && ev.hasTime
        val shown = channels.takeIf { ev.state != GameState.POST && it != null && it > 0 }
        if (bell || shown != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (shown != null) ChannelsBadge(shown)
            if (bell) ReminderBell(ev, follows.reminders.any { it.eventId == ev.id }, 44.dp)
        }
    }
}
