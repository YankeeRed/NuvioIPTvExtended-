package com.nuvio.app.features.home.ticket

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioProgressBar
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.home.HomeChannelEntry
import com.nuvio.app.features.livetv.home.HomeLiveRow
import com.nuvio.app.features.livetv.home.HomeLiveRowActions
import com.nuvio.app.features.livetv.home.HomeLiveRows
import com.nuvio.app.features.livetv.home.HomeLiveRowsData
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.Side
import com.nuvio.app.features.livetv.sports.Sport
import com.nuvio.app.features.livetv.sports.SportsCatalog
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.sports.SportsWatchController
import com.nuvio.app.features.livetv.sports.SportsWatchGame
import com.nuvio.app.features.livetv.ui.ChannelLogo
import com.nuvio.app.features.livetv.ui.sports.LeagueMark
import com.nuvio.app.features.livetv.ui.sports.TeamLogo
import com.nuvio.app.features.livetv.ui.sports.eventHeadline
import com.nuvio.app.features.livetv.ui.sports.progressOf
import com.nuvio.app.features.livetv.ui.sports.teamColor
import com.nuvio.app.features.livetv.ui.sports.whenLabel
import com.nuvio.app.features.profiles.ProfileRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.iptv_rec_watch
import nuvio.composeapp.generated.resources.livetv_header_guide
import nuvio.composeapp.generated.resources.ticket_game_page
import nuvio.composeapp.generated.resources.ticket_left
import nuvio.composeapp.generated.resources.ticket_page_live
import nuvio.composeapp.generated.resources.ticket_to_start
import org.jetbrains.compose.resources.stringResource

/** Dark enough for white letters. */
private fun shirt(side: Side): Color = teamColor(side.team).let { Color(it.red * 0.62f, it.green * 0.62f, it.blue * 0.62f) }

/** What is on a channel now, with the time it has left on the stub. */
@Composable
internal fun ChannelTicket(entry: HomeChannelEntry, now: Long, onClick: () -> Unit, onLongClick: (() -> Unit)?, /** Shows what comes next in place of what is on. */ later: Boolean = false) {
    val colors = MaterialTheme.nuvio.colors
    val program = if (later) entry.next else entry.now
    val minutes = program?.let { (((if (later) it.startMs else it.stopMs) - now) / 60_000L).toInt() }?.takeIf { it > 0 }
    Column(Modifier.width(ContinueTicketWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TicketFrame(
            width = ContinueTicketWidth, height = 112.dp, stubWidth = 86.dp, onClick = onClick, onLongClick = onLongClick,
            stub = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (minutes != null) StubNumber(ticketMinutes(minutes), stringResource(if (later) Res.string.ticket_to_start else Res.string.ticket_left), size = if (minutes < 60) 34.sp else 24.sp, color = colors.accent)
                    else TicketTag(stringResource(Res.string.ticket_page_live), size = 15.sp)
                }
            },
        ) {
            Box(Modifier.fillMaxSize().background(colors.surface), Alignment.Center) { ChannelLogo(entry.channel, width = 150.dp, height = 74.dp) }
            if (program != null && !later) NuvioProgressBar(
                progress = ((now - program.startMs).toFloat() / (program.stopMs - program.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f),
                height = 5.dp, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
            )
        }
        TicketCaption(program?.title?.takeIf { it.isNotBlank() } ?: entry.channel.name, entry.channel.name.takeIf { !program?.title.isNullOrBlank() })
    }
}

/** A game: the teams in their colors, and on the stub whether it is on or when it starts. */
@Composable
internal fun GameTicket(game: SportsWatchGame, now: Long, use24h: Boolean, hideScores: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val event = game.event
    val league = SportsCatalog.league(event.leagueId)
    val sides = event.ordered(league?.sport ?: Sport.OTHER)
    val live = event.state == GameState.LIVE
    Column(Modifier.width(ContinueTicketWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TicketFrame(
            width = ContinueTicketWidth, height = 112.dp, stubWidth = 92.dp, onClick = onClick, onLongClick = onLongClick,
            stub = {
                Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (live) TicketTag(stringResource(Res.string.ticket_page_live), size = 16.sp) else LeagueMark(league, 26.dp)
                    StubLine(whenLabel(event, now, use24h, hideScores), if (live) colors.textPrimary else colors.accent, maxLines = 3)
                }
            },
        ) {
            if (sides.size == 2) Column(Modifier.fillMaxSize()) {
                sides.forEach { side ->
                    Row(
                        Modifier.fillMaxWidth().weight(1f).background(shirt(side)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TeamLogo(side.team, 30.dp)
                        Text(side.team.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (event.hasScore && !hideScores) TicketTitle(side.score.orEmpty(), 30.sp, color = Color.White)
                    }
                }
            } else Box(Modifier.fillMaxSize().padding(14.dp), Alignment.CenterStart) { TicketTitle(eventHeadline(event, league), 25.sp, maxLines = 3) }
            if (live) NuvioProgressBar(progress = progressOf(event, now), height = 5.dp, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth())
        }
        TicketCaption(
            game.channels.firstOrNull()?.channel?.name ?: event.broadcasts.take(2).joinToString(", ").ifBlank { league?.name.orEmpty() },
            league?.name?.takeIf { game.channels.isNotEmpty() || event.broadcasts.isNotEmpty() },
        )
    }
}

/** What the Live page puts on its big ticket. */
internal sealed interface LivePick {
    data class Game(val game: SportsWatchGame) : LivePick
    data class Channel(val entry: HomeChannelEntry) : LivePick
}

/** A game that is on and can be watched, else one that is on, else what a channel shows now, else the next game. */
internal fun livePick(games: List<SportsWatchGame>, others: List<SportsWatchGame>, channels: List<HomeChannelEntry>): LivePick? {
    fun live(list: List<SportsWatchGame>) = list.firstOrNull { it.event.state == GameState.LIVE && it.event.sides.size == 2 }
    (live(games) ?: live(others))?.let { return LivePick.Game(it) }
    channels.firstOrNull { !it.now?.title.isNullOrBlank() }?.let { return LivePick.Channel(it) }
    return (games + others).firstOrNull { it.event.state == GameState.PRE && it.event.sides.size == 2 }?.let(LivePick::Game)
}

@Composable
internal fun rememberLivePick(): LivePick? {
    val controller = remember { SportsWatchController(ProfileRepository.state.value.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId) }
    DisposableEffect(controller) { onDispose { controller.close() } }
    val games by controller.games.collectAsStateWithLifecycle()
    val rows by HomeLiveRows.dataRows.collectAsStateWithLifecycle()
    val others by HomeLiveRowsData.sportsFallback.collectAsStateWithLifecycle()
    val channels by HomeLiveRowsData.channelEntries.collectAsStateWithLifecycle()
    return remember(games, rows, others, channels) {
        val sports = rows.filter { it.kind == HomeLiveRow.KIND_SPORTS }
        livePick(
            sports.flatMap { HomeLiveRowsData.rowGames(games, it) },
            sports.flatMap { others[it.id].orEmpty() }.map { SportsWatchGame(it, emptyList()) },
            rows.filter { it.kind == HomeLiveRow.KIND_CHANNELS }.flatMap { channels[it.id].orEmpty() },
        )
    }
}

@Composable
internal fun LiveHero(pick: LivePick, pictureHeight: Dp, modifier: Modifier = Modifier) {
    val now by HomeLiveRowsData.now.collectAsStateWithLifecycle()
    when (pick) {
        is LivePick.Game -> {
            val hideScores = SportsRepository.settings.collectAsStateWithLifecycle().value.hideScores
            val use24h = LiveTvPreferences.settings.collectAsStateWithLifecycle().value.use24HourClock || com.nuvio.app.core.format.phoneUses24HourClock()
            GameHero(pick.game, now, use24h, hideScores, pictureHeight, modifier)
        }
        is LivePick.Channel -> ChannelHero(pick.entry, now, pictureHeight, modifier)
    }
}

@Composable
internal fun GameHero(game: SportsWatchGame, now: Long, use24h: Boolean, hideScores: Boolean, pictureHeight: Dp, modifier: Modifier = Modifier) {
    val colors = TicketPalette.Live
    val event = game.event
    val league = SportsCatalog.league(event.leagueId)
    val sides = event.ordered(league?.sport ?: Sport.OTHER)
    val live = event.state == GameState.LIVE
    val band = sides.map(::shirt).let { if (it.size == 2) it else listOf(colors.card, colors.card) }
    val open = { HomeLiveRowActions.openGame?.invoke(event); Unit }
    TicketHeroFrame(
        colors, pictureHeight, open, modifier,
        picture = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(0f to band[0], 0.49f to band[0], 0.51f to band[1], 1f to band[1])))
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                sides.forEach { side ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TeamLogo(side.team, 72.dp)
                        Text(side.team.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (event.hasScore && !hideScores) TicketTitle(side.score.orEmpty(), 62.sp, color = Color.White)
                    }
                }
            }
            if (live) {
                TicketTag(stringResource(Res.string.ticket_page_live), Modifier.align(Alignment.TopStart).padding(14.dp), 18.sp)
                NuvioProgressBar(progress = progressOf(event, now), height = 5.dp, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
            }
        },
        behindStub = {},
    ) {
        TicketHeroTitle(eventHeadline(event, league), colors)
        TicketHeroLine(listOfNotNull(league?.name, whenLabel(event, now, use24h, hideScores), game.channels.firstOrNull()?.channel?.name).joinToString(" · "), colors)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val channel = game.channels.firstOrNull()?.channel
            if (channel != null) TicketButton(stringResource(Res.string.iptv_rec_watch), Icons.Rounded.PlayArrow, colors, filled = true) { HomeLiveRowActions.playChannel?.invoke(channel, null) }
            else TicketButton(stringResource(Res.string.ticket_game_page), null, colors, filled = true, onClick = open)
            TicketButton(stringResource(Res.string.livetv_header_guide), null, colors, filled = false) { HomeLiveRowActions.openGuide?.invoke() }
        }
    }
}

@Composable
internal fun ChannelHero(entry: HomeChannelEntry, now: Long, pictureHeight: Dp, modifier: Modifier = Modifier) {
    val colors = TicketPalette.Live
    val program = entry.now
    val play = { HomeLiveRowActions.playChannel?.invoke(entry.channel, program?.title); Unit }
    TicketHeroFrame(
        colors, pictureHeight, play, modifier,
        picture = {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.card, colors.background))), Alignment.Center) { ChannelLogo(entry.channel, width = 210.dp, height = 120.dp) }
            TicketTag(stringResource(Res.string.ticket_page_live), Modifier.align(Alignment.TopStart).padding(14.dp), 18.sp)
            if (program != null) NuvioProgressBar(
                progress = ((now - program.startMs).toFloat() / (program.stopMs - program.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f),
                height = 5.dp, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )
        },
        behindStub = {},
    ) {
        TicketHeroTitle(program?.title?.takeIf { it.isNotBlank() } ?: entry.channel.name, colors)
        val minutes = program?.let { ((it.stopMs - now) / 60_000L).toInt() }?.takeIf { it > 0 }
        TicketHeroLine(listOfNotNull(entry.channel.name, minutes?.let { ticketMinutes(it) + " " + stringResource(Res.string.ticket_left) }).joinToString(" · "), colors)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TicketButton(stringResource(Res.string.iptv_rec_watch), Icons.Rounded.PlayArrow, colors, filled = true, onClick = play)
            TicketButton(stringResource(Res.string.livetv_header_guide), null, colors, filled = false) { HomeLiveRowActions.openGuide?.invoke() }
        }
    }
}
