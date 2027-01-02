package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.datause.DataUsePlatform
import com.nuvio.app.features.livetv.ui.MediaPages
import com.nuvio.app.features.profiles.ActiveProfileMiniAvatar
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.BadSources
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The big tickets of Settings and what each of them says it holds. */
private val SETTINGS_TICKETS: List<Pair<SettingsPage, StringResource>> = listOf(
    SettingsPage.GroupWatching to Res.string.settings_ticket_watching_desc,
    SettingsPage.GroupSections to Res.string.settings_ticket_sections_desc,
    SettingsPage.GroupLooks to Res.string.settings_ticket_looks_desc,
    SettingsPage.GroupAccounts to Res.string.settings_ticket_accounts_desc,
    SettingsPage.GroupPhone to Res.string.settings_ticket_phone_desc,
    SettingsPage.About to Res.string.settings_ticket_about_desc,
)

/** What a ticket of Settings opens to: its pages, each with one line about it. Pages this phone hasn't got are left out. */
internal fun SettingsPage.ticketPages(): List<Pair<SettingsPage, StringResource>> = when (this) {
    SettingsPage.GroupWatching -> listOfNotNull(
        SettingsPage.Playback to Res.string.settings_playback_subtitle,
        SettingsPage.ContentDiscovery to Res.string.compose_settings_root_content_discovery_description,
        (SettingsPage.Downloads to Res.string.dlp_settings_desc).takeIf { !com.nuvio.app.isIos },
    )
    SettingsPage.GroupSections -> listOfNotNull(
        SettingsPage.LiveTv to Res.string.compose_settings_root_livetv_description,
        SettingsPage.Sports to Res.string.settings_root_sports_description,
        (SettingsPage.Music to Res.string.settings_root_music_description).takeIf { MediaPages.available },
        (SettingsPage.NuTube to Res.string.settings_root_nutube_description).takeIf { MediaPages.videosAvailable },
    )
    SettingsPage.GroupLooks -> listOfNotNull(
        SettingsPage.Appearance to Res.string.settings_appearance_description,
        SettingsPage.Layout to Res.string.compose_settings_root_layout_description,
        (SettingsPage.PhoneMenu to Res.string.phone_menu_description).takeIf { com.nuvio.app.PhoneMenu.supported },
    )
    SettingsPage.GroupAccounts -> listOfNotNull(
        SettingsPage.Account to Res.string.compose_settings_root_account_description,
        (SettingsPage.Sharing to Res.string.settings_sharing_description).takeIf { com.nuvio.app.features.sharing.SharingPlatform.available },
        SettingsPage.Integrations to Res.string.compose_settings_root_integrations_description,
        SettingsPage.TraktAuthentication to Res.string.compose_settings_root_tracking_description,
    )
    SettingsPage.GroupPhone -> listOfNotNull(
        SettingsPage.Notifications to Res.string.compose_settings_root_notifications_description,
        SettingsPage.Setup to Res.string.setup_desc,
        (SettingsPage.TvLink to Res.string.tvlink_desc).takeIf { com.nuvio.app.tv.link.TvLinkNet.available },
        SettingsPage.Health to Res.string.health_desc,
        (SettingsPage.Backup to Res.string.backup_desc).takeIf { com.nuvio.app.features.backup.BackupLock.available },
        (SettingsPage.DataUsage to Res.string.data_use_desc).takeIf { DataUsePlatform.available },
        SettingsPage.Advanced to Res.string.compose_settings_root_advanced_description,
    )
    else -> emptyList()
}

/** Settings in the ticket look: who is watching, then six big tickets that open. */
internal fun LazyListScope.settingsTicketsContent(onPageClick: (SettingsPage) -> Unit, onSwitchProfile: (() -> Unit)?) {
    item(key = "settings-ticket-profile") { ProfileTicket({ onPageClick(SettingsPage.Account) }, onSwitchProfile) }
    item(key = "settings-tickets") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SETTINGS_TICKETS.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (page, about) -> SettingsTicket(page, stringResource(about), Modifier.weight(1f)) { onPageClick(page) } }
                }
            }
        }
    }
    settingsFooterContent(isTablet = false)
}

/** An opened ticket. */
internal fun LazyListScope.settingsTicketContent(group: SettingsPage, isTablet: Boolean, onPageClick: (SettingsPage) -> Unit, onWatchParty: (() -> Unit)?) {
    item(key = group.name) {
        SettingsGroup(isTablet = isTablet) {
            group.ticketPages().forEachIndexed { i, (page, about) ->
                if (i > 0) SettingsGroupDivider(isTablet)
                SettingsPageRow(page, about, isTablet, onPageClick)
            }
            if (group == SettingsPage.GroupWatching && onWatchParty != null) {
                SettingsGroupDivider(isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.party_title),
                    description = stringResource(Res.string.party_settings_description),
                    icon = Icons.Rounded.Groups,
                    isTablet = isTablet,
                    onClick = onWatchParty,
                )
            }
            if (group == SettingsPage.GroupWatching) {
                val bad by BadSources.marked.collectAsStateWithLifecycle()
                if (bad.isNotEmpty()) {
                    SettingsGroupDivider(isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.source_bad_clear),
                        description = stringResource(Res.string.source_bad_clear_desc),
                        icon = Icons.Rounded.Block,
                        isTablet = isTablet,
                        onClick = BadSources::clear,
                    )
                }
            }
            if (group == SettingsPage.GroupPhone) PlatformVpnProfilesRow(isTablet)
        }
    }
}

@Composable
private fun SettingsTicket(page: SettingsPage, about: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val shape = TicketShape(corner = 4.dp, notch = 8.dp, cut = 80.dp, horizontal = true)
    Column(modifier.height(142.dp).clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent).clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Icon(page.icon, null, Modifier.size(32.dp), tint = colors.accent)
            TicketTitle(stringResource(page.titleRes).uppercase(), 26.sp)
        }
        Text(
            about, Modifier.padding(horizontal = 14.dp, vertical = 11.dp), color = colors.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ProfileTicket(onOpen: () -> Unit, onSwitch: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    val profile by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    val auth by AuthRepository.state.collectAsStateWithLifecycle()
    val signedIn = (auth as? AuthState.Authenticated)?.isAnonymous == false
    val shape = TicketShape(corner = 4.dp, notch = 8.dp, cut = (-96).dp, horizontal = false)
    Row(Modifier.fillMaxWidth().height(74.dp).then(if (onSwitch == null) Modifier.clip(MaterialTheme.shapes.extraSmall).background(colors.surfaceCard) else Modifier.clip(shape).background(colors.surfaceCard).tearLine(shape, colors.accent))) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActiveProfileMiniAvatar(profile.activeProfile, avatars, selected = false, size = 46)
            Spacer(Modifier.width(13.dp))
            Column {
                Text(
                    profile.activeProfile?.name?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.compose_nav_profile),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(if (signedIn) Res.string.settings_ticket_signed_in else Res.string.settings_ticket_signed_out),
                    style = MaterialTheme.typography.bodySmall, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onSwitch != null) Column(
            Modifier.width(96.dp).fillMaxHeight().clickable(role = Role.Button, onClickLabel = stringResource(Res.string.compose_settings_root_switch_profile_title), onClick = onSwitch),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.People, null, Modifier.size(22.dp), tint = colors.accent)
            Spacer(Modifier.height(4.dp))
            TicketTitle(stringResource(Res.string.settings_ticket_switch).uppercase(), 17.sp)
        }
    }
}
