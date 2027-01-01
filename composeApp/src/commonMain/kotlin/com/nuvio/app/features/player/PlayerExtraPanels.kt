package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.components.RatingPanel
import com.nuvio.app.features.details.components.rememberRatingState
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingRatingState
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The panels the buttons in [PlayerExtraControls] open. One at a time. */
internal enum class PlayerExtraPanel { QUALITY, RATING, BUTTONS, ANIME, SLEEP }

internal fun PlayerScreenRuntime.openExtraPanel(panel: PlayerExtraPanel) {
    extraPanel = panel
    showChaptersPanel = false
    showSourcesPanel = false
    showEpisodesPanel = false
    controlsVisible = false
}

@Composable
internal fun PlayerScreenRuntime.rememberPlayerRating(): Pair<TrackingMediaReference, TrackingRatingState> {
    val media = remember(activeVideoId, activeSeasonNumber, activeEpisodeNumber, playerMeta) { currentTrackingMedia() }
    val state by rememberRatingState(media)
    return media to state
}

@Composable
internal fun PlayerScreenRuntime.RenderExtraPanels() {
    val close: () -> Unit = {
        extraPanel = null
        controlsVisible = true
    }
    ExtraPanel(PlayerExtraPanel.QUALITY, stringResource(Res.string.player_quality), close) { QualityContent(close) }
    ExtraPanel(PlayerExtraPanel.RATING, stringResource(Res.string.rating_your_rating), close) {
        val (media, state) = rememberPlayerRating()
        val code = localizedSeasonEpisodeCode(activeSeasonNumber, activeEpisodeNumber)
        PanelText(listOfNotNull(title, code, activeEpisodeTitle?.takeIf { it.isNotBlank() }).joinToString(" · "))
        RatingPanel(media = media, state = state, onFinished = close)
    }
    ExtraPanel(PlayerExtraPanel.ANIME, stringResource(Res.string.anime_enhancement_title), close) { AnimeContent() }
    ExtraPanel(PlayerExtraPanel.SLEEP, stringResource(Res.string.sleep_timer), close) { SleepTimerContent(close) }
    ExtraPanel(
        panel = PlayerExtraPanel.BUTTONS,
        title = stringResource(Res.string.player_toolbar_title),
        onClose = close,
        onReset = { PlayerSettingsRepository.setToolbarLayout(PlayerToolbarLayout.Default) },
    ) {
        PanelText(stringResource(Res.string.player_toolbar_hint))
        ToolbarContent(playerSettingsUiState.toolbarLayout)
    }
}

@Composable
private fun PlayerScreenRuntime.ExtraPanel(
    panel: PlayerExtraPanel,
    title: String,
    onClose: () -> Unit,
    onReset: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PlayerSidePanel(visible = extraPanel == panel, onDismiss = onClose) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PlayerPanelHeader(title = title) {
                if (onReset != null) PlayerDialogButton(stringResource(Res.string.quality_rules_reset_title), onReset)
                PlayerDialogButton(stringResource(Res.string.action_close), onClose)
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun PlayerScreenRuntime.SleepTimerContent(onClose: () -> Unit) {
    fun choose(choice: SleepTimerChoice?) {
        SleepTimer.set(choice)
        // The next episode may be about to start already.
        if (choice == SleepTimerChoice.EpisodeEnd) cancelNextEpisodeAutoPlay()
        onClose()
    }
    PanelText(stringResource(Res.string.sleep_timer_hint))
    ChoiceRow(stringResource(Res.string.sleep_timer_off), null, selected = SleepTimer.choice == null, onClick = { choose(null) })
    SLEEP_TIMER_MINUTES.forEach { minutes ->
        val choice = SleepTimerChoice.After(minutes)
        val selected = SleepTimer.choice == choice
        ChoiceRow(
            title = stringResource(Res.string.sleep_timer_minutes, minutes),
            subtitle = if (selected) SleepTimer.minutesLeft()?.let { stringResource(Res.string.sleep_timer_left, it) } else null,
            selected = selected,
            onClick = { choose(choice) },
        )
    }
    if (isSeries && !isLiveTv) ChoiceRow(
        title = stringResource(Res.string.sleep_timer_episode_end),
        subtitle = null,
        selected = SleepTimer.choice == SleepTimerChoice.EpisodeEnd,
        onClick = { choose(SleepTimerChoice.EpisodeEnd) },
    )
}

@Composable
private fun PlayerScreenRuntime.QualityContent(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var offered by remember { mutableStateOf<PlayerVideoQualities?>(null) }
    LaunchedEffect(playerController) { offered = playerController?.getVideoQualities() ?: PlayerVideoQualities() }
    val current = offered ?: return
    fun choose(id: String?) {
        playerController?.selectVideoQuality(id)
        scope.launch { offered = current.copy(chosenId = id) }
    }
    val playing = videoSizeLabel(playbackSnapshot.videoWidth, playbackSnapshot.videoHeight)
    if (current.qualities.size > 1) {
        if (current.automatic) ChoiceRow(
            title = stringResource(Res.string.player_quality_auto),
            subtitle = playing.takeIf { current.chosenId == null },
            selected = current.chosenId == null,
            onClick = { choose(null) },
        )
        current.qualities.forEach { quality ->
            val size = videoSizeLabel(quality.width, quality.height)
            val bitrate = bitrateLabel(quality.bitrate)
            ChoiceRow(
                title = size ?: bitrate ?: quality.id,
                subtitle = bitrate.takeIf { size != null },
                selected = current.chosenId == quality.id,
                onClick = { choose(quality.id) },
            )
        }
    } else {
        if (playing != null) ChoiceRow(title = playing, subtitle = null, selected = true, onClick = null)
        PanelText(stringResource(Res.string.player_quality_single))
        if (activeVideoId != null) PlayerDialogButton(
            label = stringResource(Res.string.compose_player_sources),
            onClick = {
                onClose()
                openSourcesPanel()
            },
        )
    }
}

@Composable
private fun PlayerScreenRuntime.AnimeContent() {
    SwitchRow(
        title = stringResource(Res.string.anime_upscaler_title),
        description = stringResource(Res.string.anime_upscaler_desc),
        checked = playerSettingsUiState.animeUpscalerEnabled,
        onCheckedChange = PlayerSettingsRepository::setAnimeUpscalerEnabled,
    )
    SwitchRow(
        title = stringResource(Res.string.anime_sharpener_title),
        description = stringResource(Res.string.anime_sharpener_desc),
        checked = playerSettingsUiState.animeSharpenerEnabled,
        onCheckedChange = PlayerSettingsRepository::setAnimeSharpenerEnabled,
    )
    // Only libmpv runs the shaders.
    if (playerController?.playbackEngine == AndroidPlaybackEngine.ExoPlayer) {
        PanelText(stringResource(Res.string.player_anime_needs_libmpv))
        PlayerDialogButton(
            label = stringResource(Res.string.action_switch),
            onClick = {
                extraPanel = null
                switchPlaybackEngine()
            },
        )
    }
}

@Composable
private fun ToolbarContent(layout: PlayerToolbarLayout) {
    layout.entries.forEachIndexed { index, entry ->
        PanelRow {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(entry.button.labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.nuvio.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerToolbarPlacement.entries.forEach { placement ->
                        PlacementChip(stringResource(placement.labelRes), selected = entry.placement == placement) {
                            PlayerSettingsRepository.setToolbarLayout(layout.withPlacement(entry.button, placement))
                        }
                    }
                }
            }
            MoveButton(Icons.Rounded.KeyboardArrowUp, Res.string.player_toolbar_move_up, enabled = index > 0) {
                PlayerSettingsRepository.setToolbarLayout(layout.moved(index, index - 1))
            }
            MoveButton(Icons.Rounded.KeyboardArrowDown, Res.string.player_toolbar_move_down, enabled = index < layout.entries.lastIndex) {
                PlayerSettingsRepository.setToolbarLayout(layout.moved(index, index + 1))
            }
        }
    }
}

@Composable
private fun PlacementChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textSecondary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun MoveButton(icon: ImageVector, label: StringResource, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp)) {
        Icon(icon, stringResource(label), tint = Color.White.copy(alpha = if (enabled) 0.9f else 0.25f))
    }
}

@Composable
private fun ChoiceRow(title: String, subtitle: String?, selected: Boolean, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.nuvio.colors
    PanelRow(selected = selected, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    PanelRow(onClick = { onCheckedChange(!checked) }) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PanelRow(
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceCard)
            .then(if (selected) Modifier.border(2.dp, tokens.colors.focusRing, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun PanelText(text: String) {
    Box(Modifier.padding(vertical = 4.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.nuvio.colors.textSecondary)
    }
}

private val PlayerToolbarPlacement.labelRes: StringResource
    get() = when (this) {
        PlayerToolbarPlacement.BAR -> Res.string.player_toolbar_bar
        PlayerToolbarPlacement.OVERFLOW -> Res.string.player_toolbar_arrow
        PlayerToolbarPlacement.HIDDEN -> Res.string.player_toolbar_off
    }

private val PlayerToolbarButton.labelRes: StringResource
    get() = when (this) {
        PlayerToolbarButton.NEXT_EPISODE -> Res.string.player_next_episode
        PlayerToolbarButton.SPEED -> Res.string.compose_player_speed
        PlayerToolbarButton.RESIZE -> Res.string.player_toolbar_resize
        PlayerToolbarButton.SUBTITLES -> Res.string.compose_player_subtitles
        PlayerToolbarButton.AUDIO -> Res.string.compose_player_audio
        PlayerToolbarButton.CHAPTERS -> Res.string.compose_player_chapters
        PlayerToolbarButton.QUALITY -> Res.string.player_quality
        PlayerToolbarButton.SOURCES -> Res.string.compose_player_sources
        PlayerToolbarButton.EPISODES -> Res.string.compose_player_episodes
        PlayerToolbarButton.RATE -> Res.string.rating_your_rating
        PlayerToolbarButton.EXTERNAL_PLAYER -> Res.string.streams_open_external_player
        PlayerToolbarButton.PLAYBACK_INFO -> Res.string.cd_stream_info
        PlayerToolbarButton.SWITCH_ENGINE -> Res.string.cd_switch_player_engine
        PlayerToolbarButton.VIDEO_SETTINGS -> Res.string.player_action_video_settings
        PlayerToolbarButton.SUBMIT_INTRO -> Res.string.submit_intro_action
        PlayerToolbarButton.SLEEP_TIMER -> Res.string.sleep_timer
        PlayerToolbarButton.DOWNLOAD_NEXT -> Res.string.download_next
    }
