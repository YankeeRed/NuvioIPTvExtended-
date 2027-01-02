package com.nuvio.app.features.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.backup.BackupLinks
import com.nuvio.app.features.backup.BackupLock
import com.nuvio.app.features.backup.PhoneBackups
import com.nuvio.app.features.backup.SignInStore
import com.nuvio.app.features.backup.TrackerSignIns
import com.nuvio.app.features.backup.signInNames
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.home.sagas.KeyCard
import com.nuvio.app.features.home.sagas.SagaAi
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.ui.MediaPages
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What can be connected, in the order that makes sense. [page] is where; the Gemini key is asked for right here. */
internal enum class SetupStep(val title: StringResource, val about: StringResource, val icon: ImageVector, val page: SettingsPage?) {
    SERVER(Res.string.setup_server, Res.string.setup_server_text, Icons.Rounded.Dns, SettingsPage.Account),
    ADDONS(Res.string.setup_addons, Res.string.setup_addons_text, Icons.Rounded.Extension, SettingsPage.Addons),
    CLOUD(Res.string.setup_cloud, Res.string.setup_cloud_text, Icons.Rounded.CloudQueue, SettingsPage.Debrid),
    GEMINI(Res.string.setup_gemini, Res.string.setup_gemini_text, Icons.Rounded.AutoAwesome, null),
    TRACKING(Res.string.setup_tracking, Res.string.setup_tracking_text, Icons.Rounded.Timeline, SettingsPage.TraktAuthentication),
    YOUTUBE(Res.string.setup_youtube, Res.string.setup_youtube_text, Icons.Rounded.PlayCircle, SettingsPage.NuTube),
    MUSIC(Res.string.setup_music, Res.string.setup_music_text, Icons.Rounded.MusicNote, SettingsPage.Music),
    LIVE_TV(Res.string.setup_live_tv, Res.string.setup_live_tv_text, Icons.Rounded.LiveTv, SettingsPage.LiveTv),
    BACKUP(Res.string.setup_backup, Res.string.setup_backup_text, Icons.Rounded.Backup, SettingsPage.Backup),
    ;

    val isThere: Boolean
        get() = when (this) {
            YOUTUBE -> MediaPages.videosAvailable
            MUSIC -> MediaPages.available
            BACKUP -> BackupLock.available
            else -> true
        }
}

/** The page opened from here, so that Back comes back. */
internal object SetupTrip { var page: SettingsPage? = null }

private val TRACKERS = listOf("trakt", "simkl", "anilist", "mdblist")
private val MUSIC_SIGN_INS = listOf("youtube_music", "spotify", "spotify_app", "lastfm", "navidrome", "webdav", "google_drive")

private suspend fun SignInStore.signedIn(profileId: Int, ids: List<String>): List<String> = signInNames(
    ids.filter { id ->
        try {
            id in this.ids && read(profileId, id) != null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            false
        }
    },
)

/** What is connected, with the names of it where there are several. */
internal suspend fun whatIsSetUp(profileId: Int): Map<SetupStep, String> = withContext(Dispatchers.Default) {
    DebridSettingsRepository.ensureLoaded()
    SagaAi.ensureLoaded()
    PhoneBackups.open(profileId)
    val media = BackupLinks.signIns
    buildMap {
        if ((AuthRepository.state.value as? AuthState.Authenticated)?.isAnonymous == false) put(SetupStep.SERVER, "")
        if (AddonRepository.uiState.value.addons.isNotEmpty()) put(SetupStep.ADDONS, "")
        if (DebridSettingsRepository.uiState.value.hasAnyApiKey) put(SetupStep.CLOUD, "")
        if (!SagaAi.key.value.isNullOrBlank()) put(SetupStep.GEMINI, "")
        TrackerSignIns.signedIn(profileId, TRACKERS).takeIf { it.isNotEmpty() }?.let { put(SetupStep.TRACKING, it.joinToString(", ")) }
        if (media != null) {
            media.signedIn(profileId, listOf("youtube")).takeIf { it.isNotEmpty() }?.let { put(SetupStep.YOUTUBE, "") }
            media.signedIn(profileId, MUSIC_SIGN_INS).takeIf { it.isNotEmpty() }?.let { put(SetupStep.MUSIC, it.joinToString(", ")) }
        }
        if (LiveTvPreferences.currentPlaylists().isNotEmpty()) put(SetupStep.LIVE_TV, "")
        if (PhoneBackups.state.value.hasPassword) put(SetupStep.BACKUP, "")
    }
}

/** Settings › Set up the app: everything that can be connected, and what already is. */
internal fun LazyListScope.setupContent(isTablet: Boolean, onOpen: (SettingsPage) -> Unit) {
    item(key = "setup") {
        val profileId = ProfileRepository.activeProfileId
        var done by remember(profileId) { mutableStateOf<Map<SetupStep, String>?>(null) }
        var askKey by remember { mutableStateOf(false) }
        LaunchedEffect(profileId) {
            SetupTrip.page = null
            // Music and Free-Tube open over this page, so it looks again now and then.
            while (true) {
                done = whatIsSetUp(profileId)
                delay(3_000)
            }
        }
        SetupList(SetupStep.entries.filter { it.isThere }, done, isTablet) { step ->
            val page = step.page
            if (page == null) askKey = true else {
                SetupTrip.page = page
                onOpen(page)
            }
        }
        if (askKey) DialogSurface(onDismissRequest = { askKey = false }) {
            KeyCard(hasKey = !SagaAi.key.value.isNullOrBlank(), onDone = { askKey = false })
        }
    }
}

@Composable
internal fun SetupList(steps: List<SetupStep>, done: Map<SetupStep, String>?, isTablet: Boolean, onOpen: (SetupStep) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (done != null) Text(
                stringResource(Res.string.setup_count, steps.count { it in done }, steps.size),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary,
            )
            Text(stringResource(Res.string.setup_note), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
        SettingsGroup(isTablet = isTablet) {
            steps.forEachIndexed { at, step ->
                if (at > 0) SettingsGroupDivider(isTablet = isTablet)
                val names = done?.get(step)
                SettingsNavigationRow(
                    title = stringResource(step.title),
                    description = when {
                        names == null -> stringResource(step.about)
                        names.isEmpty() -> stringResource(Res.string.setup_connected)
                        else -> stringResource(Res.string.setup_connected_to, names)
                    },
                    icon = step.icon, isTablet = isTablet,
                    trailingContent = {
                        if (names != null) Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(Res.string.setup_connected), tint = colors.accent, modifier = Modifier.size(24.dp))
                        else Text(stringResource(Res.string.setup_connect), style = MaterialTheme.typography.labelLarge, color = colors.accent)
                    },
                    onClick = { onOpen(step) },
                )
            }
        }
    }
}
