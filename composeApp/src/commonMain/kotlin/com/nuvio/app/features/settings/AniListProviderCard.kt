package com.nuvio.app.features.settings

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.anilist.AniListAccounts
import com.nuvio.app.features.anilist.AniListNews
import com.nuvio.app.features.anilist.AniListProgress
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.profiles.ProfileRepository
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AniListProviderCard(modifier: Modifier = Modifier) {
    val profiles by ProfileRepository.state.collectAsStateWithLifecycle()
    val profileId = profiles.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    val accounts by remember(profileId) { AniListAccounts.load(profileId); AniListAccounts.accounts }.collectAsStateWithLifecycle()
    val news by AniListProgress.news.collectAsStateWithLifecycle()
    var settingUp by remember { mutableStateOf(false) }
    val links = LocalUriHandler.current
    val stored = accounts[profileId]
    val account = stored?.takeIf { it.expiresAtMs > LiveTvClock.nowMs() }
    TrackingProviderCard(
        brand = TrackingBrand.ANILIST,
        mode = if (account != null) TrackingConnectionCardMode.CONNECTED else TrackingConnectionCardMode.DISCONNECTED,
        credentialsConfigured = true,
        isLoading = false,
        connectedLabel = account?.name?.let { stringResource(Res.string.anilist_connected_as, it) } ?: stringResource(Res.string.anilist_connected),
        connectedDescription = stringResource(Res.string.anilist_connected_desc),
        signInDescription = stringResource(Res.string.anilist_sign_in_desc),
        finishSignInLabel = "",
        approvalDescription = "",
        connectLabel = stringResource(Res.string.anilist_connect),
        openLoginLabel = stringResource(Res.string.anilist_connect),
        disconnectLabel = stringResource(Res.string.anilist_disconnect),
        missingCredentialsMessage = "",
        statusMessage = news?.takeIf { it.profileId == profileId }?.let { last ->
            val what = if (last.episode > 0) stringResource(Res.string.anilist_episode, last.title, last.episode) else last.title
            stringResource(
                when (last.kind) {
                    AniListNews.Kind.Sent -> Res.string.anilist_sent
                    AniListNews.Kind.NotFound -> Res.string.anilist_not_found
                    AniListNews.Kind.Failed -> Res.string.anilist_failed
                },
                what,
            )
        },
        errorMessage = if (stored != null && account == null) stringResource(Res.string.anilist_expired) else null,
        websiteLabel = stringResource(Res.string.anilist_visit),
        websiteUrl = "https://anilist.co",
        onConnectRequested = { settingUp = true; null },
        onResumeAuthorization = { settingUp = true; null },
        onCancelAuthorization = {},
        onDisconnect = { AniListAccounts.signOut(profileId) },
        modifier = modifier,
    )
    if (settingUp) {
        var id by remember { mutableStateOf(AniListAccounts.appId.value.orEmpty()) }
        DialogSurface(onDismissRequest = { settingUp = false }, title = stringResource(Res.string.anilist_connect)) {
            Text(
                stringResource(Res.string.anilist_setup),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.nuvio.colors.textMuted,
            )
            SelectionContainer {
                Text(AniListAccounts.REDIRECT, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            NuvioInputField(value = id, onValueChange = { id = it.filter(Char::isDigit) }, placeholder = stringResource(Res.string.anilist_app_id))
            DialogButtons {
                DialogButton(
                    text = stringResource(Res.string.anilist_open_page),
                    onClick = { runCatching { links.openUri(AniListAccounts.DEVELOPER_PAGE) } },
                )
                DialogButton(
                    text = stringResource(Res.string.anilist_sign_in),
                    enabled = id.isNotEmpty(),
                    onClick = {
                        AniListAccounts.saveAppId(id)
                        AniListAccounts.startSignIn(profileId)?.let { url -> runCatching { links.openUri(url) } }
                        settingUp = false
                    },
                )
            }
        }
    }
}
