package com.nuvio.app.features.curio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioInputField
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.tmdb.buildTmdbUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal enum class TmdbKeyCheck { Works, Refused, Unreachable }

/** The page offers two: the long "read access token" is not the key the app uses. */
internal fun isTmdbAccessToken(entered: String): Boolean = entered.trim().let { it.startsWith("eyJ") || it.length > 60 }

private suspend fun checkTmdbKey(key: String): TmdbKeyCheck = try {
    val status = httpRequestRaw(
        method = "GET",
        url = buildTmdbUrl(endpoint = "configuration", apiKey = key),
        headers = mapOf("Accept" to "application/json"),
        body = "",
    ).status
    when (status) {
        in 200..299 -> TmdbKeyCheck.Works
        401, 403 -> TmdbKeyCheck.Refused
        else -> TmdbKeyCheck.Unreachable
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    TmdbKeyCheck.Unreachable
}

private const val KEY_PAGE = "https://www.themoviedb.org/settings/api"

/** Curio asks TMDB for everything it picks from, and that takes the user's own free key. */
@Composable
internal fun CurioKeyCard(onSaved: () -> Unit) {
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<StringResource?>(null) }
    NuvioSurfaceCard {
        Text(stringResource(Res.string.curio_key_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Note(stringResource(Res.string.curio_key_desc))
        TextButton(onClick = { runCatching { links.openUri(KEY_PAGE) } }) { Text(stringResource(Res.string.curio_key_get)) }
        NuvioInputField(value = entered, onValueChange = { entered = it; problem = null }, placeholder = stringResource(Res.string.curio_key_enter))
        problem?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                enabled = entered.isNotBlank() && !checking,
                onClick = {
                    val key = entered.trim()
                    if (isTmdbAccessToken(key)) {
                        problem = Res.string.curio_key_token
                        return@TextButton
                    }
                    checking = true
                    scope.launch {
                        val answer = try { checkTmdbKey(key) } finally { checking = false }
                        if (answer == TmdbKeyCheck.Refused) {
                            problem = Res.string.curio_key_refused
                            return@launch
                        }
                        val message = getString(if (answer == TmdbKeyCheck.Works) Res.string.curio_key_works else Res.string.curio_key_unchecked)
                        TmdbSettingsRepository.setApiKey(key)
                        NuvioToastController.show(message)
                        onSaved()
                    }
                },
            ) { Text(stringResource(if (checking) Res.string.curio_key_checking else Res.string.action_save)) }
        }
    }
}
