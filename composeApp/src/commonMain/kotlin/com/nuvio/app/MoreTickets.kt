package com.nuvio.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.livetv.record.LiveTvRecorder
import com.nuvio.app.features.livetv.sports.GameState
import com.nuvio.app.features.livetv.sports.SportsEvent
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.ui.MediaPages
import com.nuvio.app.features.livetv.ui.sports.DashedLine
import com.nuvio.app.features.livetv.ui.sports.dayWord
import com.nuvio.app.features.profiles.ProfileRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_settings_root_switch_profile_title
import nuvio.composeapp.generated.resources.more_calendar
import nuvio.composeapp.generated.resources.more_curio
import nuvio.composeapp.generated.resources.more_downloading
import nuvio.composeapp.generated.resources.more_downloads
import nuvio.composeapp.generated.resources.more_edit
import nuvio.composeapp.generated.resources.more_edit_sub
import nuvio.composeapp.generated.resources.more_home
import nuvio.composeapp.generated.resources.more_library
import nuvio.composeapp.generated.resources.more_live
import nuvio.composeapp.generated.resources.more_music
import nuvio.composeapp.generated.resources.more_on_demand
import nuvio.composeapp.generated.resources.more_playing
import nuvio.composeapp.generated.resources.more_playing_now
import nuvio.composeapp.generated.resources.more_profile
import nuvio.composeapp.generated.resources.more_recordings
import nuvio.composeapp.generated.resources.more_saved
import nuvio.composeapp.generated.resources.more_search
import nuvio.composeapp.generated.resources.more_settings
import nuvio.composeapp.generated.resources.more_sports
import nuvio.composeapp.generated.resources.more_team_day
import nuvio.composeapp.generated.resources.more_videos
import nuvio.composeapp.generated.resources.more_videos_left
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The next game of a team you follow, or the one that is on: the team's name and the game. */
internal fun nextOwnGame(events: List<SportsEvent>, follows: SportsFollows, now: Long): Pair<String, SportsEvent>? = events
    .filter { it.state == GameState.LIVE || (it.state == GameState.PRE && it.startMs > now) }
    .sortedWith(compareBy({ it.state != GameState.LIVE }, { it.startMs }))
    .firstNotNullOfOrNull { game ->
        listOfNotNull(game.home, game.away).firstOrNull { side -> follows.teams.any { it.leagueId == game.leagueId && it.teamId == side.team.id } }?.let { it.team.name to game }
    }

/** One line about what is going on there now; what the page is for when nothing is. */
@Composable
private fun MenuPage.now(): String = when (this) {
    MenuPage.Sports -> {
        val events by SportsRepository.known.collectAsStateWithLifecycle()
        val follows by SportsRepository.follows.collectAsStateWithLifecycle()
        val now = com.nuvio.app.features.livetv.model.LiveTvClock.nowMs()
        val next = remember(events, follows, now / 60_000L) { nextOwnGame(events, follows, now) }
        when {
            next == null -> stringResource(Res.string.more_sports)
            next.second.state == GameState.LIVE -> stringResource(Res.string.more_playing_now, next.first)
            else -> stringResource(Res.string.more_team_day, next.first, dayWord(next.second.startMs, now))
        }
    }
    MenuPage.Downloads -> {
        val state by DownloadsRepository.uiState.collectAsStateWithLifecycle()
        val coming = state.items.count { it.status == DownloadStatus.Downloading }
        val saved = state.completedItems.size
        when {
            coming > 0 -> stringResource(Res.string.more_downloading, coming)
            saved > 0 -> stringResource(Res.string.more_saved, saved)
            else -> stringResource(Res.string.more_downloads)
        }
    }
    MenuPage.Recordings -> {
        val all by LiveTvRecorder.recordings.collectAsStateWithLifecycle()
        if (all.isEmpty()) stringResource(Res.string.more_recordings) else stringResource(Res.string.more_saved, all.size)
    }
    MenuPage.NuTube -> {
        val begun = MediaPages.unfinished?.invoke().orEmpty().count { !it.podcast }
        if (begun > 0) stringResource(Res.string.more_videos_left, begun) else stringResource(Res.string.more_videos)
    }
    MenuPage.Music -> stringResource(if (MediaPages.musicPlaying?.invoke() == true) Res.string.more_playing else Res.string.more_music)
    MenuPage.Curio -> stringResource(Res.string.more_curio)
    MenuPage.Calendar -> stringResource(Res.string.more_calendar)
    MenuPage.LiveTv -> stringResource(Res.string.more_live)
    MenuPage.OnDemand -> stringResource(Res.string.more_on_demand)
    MenuPage.Library -> stringResource(Res.string.more_library)
    MenuPage.Search -> stringResource(Res.string.more_search)
    MenuPage.Home -> stringResource(Res.string.more_home)
    MenuPage.Settings -> stringResource(Res.string.more_settings)
}

/** The pages under More as tickets, two beside each other. */
@Composable
internal fun MorePageTickets(pages: List<MenuPage>, onOpen: (MenuPage) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    pages.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { page -> MoreTicket(page, Modifier.weight(1f)) { onOpen(page) } }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MoreTicket(page: MenuPage, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 8.dp, cut = 74.dp, horizontal = true)
    Column(
        modifier.height(112.dp).clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            val drawn = page.drawable
            if (drawn != null) Icon(painterResource(drawn), null, Modifier.size(30.dp), tint = colors.accent) else Icon(page.vector, null, Modifier.size(30.dp), tint = colors.accent)
            TicketTitle(page.label().uppercase(), 25.sp)
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 14.dp), Alignment.CenterStart) {
            Text(page.now(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Settings, Switch profile and Edit the bottom bar on one ticket. */
@Composable
internal fun MoreAppTicket(settings: (() -> Unit)?, switchProfile: (() -> Unit)?, editMenu: () -> Unit) {
    val profile by ProfileRepository.state.collectAsStateWithLifecycle()
    val name = profile.activeProfile?.name?.takeIf { it.isNotBlank() }
    val rows = listOfNotNull(
        settings?.let { MoreRow(MenuPage.Settings.vector, MenuPage.Settings.label(), MenuPage.Settings.now(), it) },
        switchProfile?.let { MoreRow(Icons.Filled.People, stringResource(Res.string.compose_settings_root_switch_profile_title), name?.let { who -> stringResource(Res.string.more_profile, who) }, it) },
        MoreRow(Icons.Filled.Edit, stringResource(Res.string.more_edit), stringResource(Res.string.more_edit_sub), editMenu),
    )
    val colors = MaterialTheme.nuvio.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) DashedLine(Modifier.padding(horizontal = 14.dp))
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = row.open).heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Icon(row.icon, null, Modifier.size(24.dp), tint = colors.accent)
                Column(Modifier.weight(1f)) {
                    Text(row.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    row.about?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = colors.textMuted)
            }
        }
    }
}

private class MoreRow(val icon: ImageVector, val title: String, val about: String?, val open: () -> Unit)
