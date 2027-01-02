package com.nuvio.app.features.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.ServerConfigurationRepository
import com.nuvio.app.features.settings.AppBrandWordmark
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.auth.AuthSecondaryButton
import com.nuvio.app.features.auth.HomeServerAnswer
import com.nuvio.app.features.auth.ServerConnectionController
import com.nuvio.app.features.settings.SettingsSecretTextField
import com.nuvio.app.tv.rememberTvFirstFocus
import com.nuvio.app.tv.tvFocus
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The very first page of a fresh install. */
@Composable
internal fun FirstStartPage(fromPhone: Boolean, modifier: Modifier = Modifier, onChoose: (FirstStep) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Column(
        modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppBrandWordmark(contentDescription = null, modifier = Modifier.height(72.dp))
        Spacer(Modifier.height(28.dp))
        Text(stringResource(Res.string.first_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(Res.string.first_text), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(26.dp))
        Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val first = Modifier.tvFocus(rememberTvFirstFocus())
            if (fromPhone) Choice(Icons.Rounded.PhoneAndroid, stringResource(Res.string.first_copy), stringResource(Res.string.first_copy_text), first) { onChoose(FirstStep.COPY) }
            Choice(Icons.Rounded.CloudDownload, stringResource(Res.string.first_restore), stringResource(Res.string.first_restore_text), if (fromPhone) Modifier else first) { onChoose(FirstStep.RESTORE) }
            Choice(Icons.Rounded.AutoAwesome, stringResource(Res.string.first_new), stringResource(Res.string.first_new_text)) { onChoose(FirstStep.NEW) }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceCard).clickable(role = Role.Button, onClick = onClick).padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(colors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
    }
}

/** On the sign-in page, in a build that knows its server: asks for the code, by itself on the first start. */
@Composable
internal fun HomeServerButton(enabled: Boolean, height: Dp, scale: Float) {
    val server by ServerConfigurationRepository.active.collectAsStateWithLifecycle()
    if (!HomeServer.available || server.isCustom) return
    var asking by rememberSaveable { mutableStateOf(FirstStart.load().let { it == FirstStep.RESTORE || it == FirstStep.NEW }) }
    AuthSecondaryButton(text = stringResource(Res.string.home_code_button), enabled = enabled, height = height, scale = scale, onClick = { asking = true })
    Spacer(Modifier.height(14.dp * scale))
    if (asking) HomeCodeDialog(onDismiss = { asking = false }, open = ServerConnectionController::openHome)
}

@Composable
internal fun HomeCodeDialog(onDismiss: () -> Unit, open: suspend (String) -> HomeServerAnswer) {
    val scope = rememberCoroutineScope()
    // Like a password, it has no place in saved screens.
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    DialogSurface(onDismissRequest = { if (!busy) onDismiss() }, title = stringResource(Res.string.home_code_title), message = stringResource(Res.string.home_code_text)) {
        SettingsSecretTextField(code, { code = it; problem = null }, stringResource(Res.string.home_code), Modifier.fillMaxWidth(), enabled = !busy)
        if (busy) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NuvioLoadingIndicator(size = 28.dp) }
        problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        DialogButtons {
            DialogButton(text = stringResource(Res.string.home_code_without), enabled = !busy, onClick = onDismiss, style = DialogButtonStyle.Secondary)
            DialogButton(
                text = stringResource(Res.string.home_code_open), enabled = !busy && HomeServer.plain(code).isNotEmpty(),
                onClick = {
                    busy = true
                    scope.launch {
                        val answer = open(code)
                        busy = false
                        when (answer) {
                            HomeServerAnswer.OPENED -> onDismiss()
                            HomeServerAnswer.WRONG_CODE -> problem = getString(Res.string.home_code_wrong)
                            HomeServerAnswer.UNREACHABLE -> problem = getString(Res.string.home_code_unreachable)
                        }
                    }
                },
                style = DialogButtonStyle.Primary,
            )
        }
    }
}
