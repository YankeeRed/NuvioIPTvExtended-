package com.nuvio.app.features.updater

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.nuvio.app.core.build.AppVersionConfig
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.whats_new_title
import nuvio.composeapp.generated.resources.whats_new_unavailable
import org.jetbrains.compose.resources.stringResource

@Serializable
internal data class SavedReleaseNotes(val version: String, val notes: String)

/** The notes of the version that is installed, to read again after updating. */
internal class WhatsNewNotes(
    private val load: () -> String?,
    private val save: (String) -> Unit,
    private val fetch: suspend () -> String,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Kept when an update is downloaded: it also covers versions that were skipped. */
    fun remember(version: String, notes: String) {
        if (notes.isBlank()) return
        runCatching { save(json.encodeToString(SavedReleaseNotes(version, notes))) }
    }

    /** Null when they aren't kept here and can't be fetched. */
    suspend fun of(version: String): String? {
        val saved = runCatching { load()?.let { json.decodeFromString<SavedReleaseNotes>(it) } }.getOrNull()
        if (saved != null && saved.version == version) return saved.notes
        val notes = try {
            fetch().trim()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return null
        }
        // Test builds are taken down after a while.
        remember(version, notes)
        return notes.ifEmpty { null }
    }
}

internal val WhatsNew = WhatsNewNotes(
    load = { LiveTvFiles.readSmall(LiveTvDirs.STATE, "whats_new.json") },
    save = { LiveTvFiles.writeSmall(LiveTvDirs.STATE, "whats_new.json", it) },
    fetch = AppUpdaterRepository::installedNotes,
)

@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    val result by produceState<Result<String?>?>(null) {
        value = Result.success(WhatsNew.of(AppVersionConfig.VERSION_NAME))
    }
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.whats_new_title, AppVersionConfig.VERSION_NAME)) {
        val notes = result?.getOrNull()
        when {
            result == null -> CircularProgressIndicator()
            notes == null -> Text(stringResource(Res.string.whats_new_unavailable), style = MaterialTheme.typography.bodyMedium)
            else -> ReleaseNotesContent(notes)
        }
        DialogButtons { DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss) }
    }
}
