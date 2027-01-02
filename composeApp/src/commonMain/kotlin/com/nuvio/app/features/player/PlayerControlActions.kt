package com.nuvio.app.features.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.AppIconResource
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.appIconPainter
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerToolbar(
    isLocked: Boolean,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPartyClick: (() -> Unit)? = null,
    partyActive: Boolean = false,
    onMiniPlayerClick: (() -> Unit)? = null,
    extras: PlayerExtraControls = PlayerExtraControls(),
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (onMiniPlayerClick != null) {
            PlayerAction(
                description = stringResource(Res.string.mini_player_open),
                icon = Icons.Rounded.PictureInPictureAlt,
                onClick = onMiniPlayerClick,
            )
        }
        if (extras.onRotateClick != null) {
            PlayerAction(
                description = extras.rotateLabel(),
                icon = extras.rotateIcon,
                onClick = extras.onRotateClick,
            )
        }
        if (onPartyClick != null) {
            PlayerAction(
                description = stringResource(Res.string.party_title),
                icon = Icons.Rounded.Groups,
                onClick = onPartyClick,
                tint = if (partyActive) MaterialTheme.colorScheme.primary else Color.White,
            )
        }
        if (extras.onTvClick != null) {
            PlayerAction(description = stringResource(Res.string.tvlink_play), icon = Icons.Rounded.Tv, onClick = extras.onTvClick)
        }
        if (extras.onCastClick != null) {
            PlayerAction(
                description = stringResource(Res.string.player_cast),
                icon = extras.castIcon,
                onClick = extras.onCastClick,
                tint = if (extras.casting) MaterialTheme.colorScheme.primary else Color.White,
            )
        }
        if (extras.onCustomizeClick != null) {
            PlayerAction(
                description = stringResource(Res.string.player_toolbar_title),
                icon = Icons.Rounded.Build,
                onClick = extras.onCustomizeClick,
            )
        }
        PlayerAction(
            description = stringResource(
                if (isLocked) Res.string.compose_player_unlock_controls else Res.string.compose_player_lock_controls,
            ),
            icon = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
            onClick = onLockToggle,
        )
        NuvioBackButton(
            onClick = onBack,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            buttonSize = 48.dp,
            iconSize = 24.dp,
            contentDescription = stringResource(Res.string.compose_player_close),
        )
    }
}

@Composable
internal fun PlayerControlActions(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    showRemainingTime: Boolean,
    onRuntimeClick: () -> Unit,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    onSubtitleClick: () -> Unit,
    onSubtitleLongClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onChaptersClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: () -> Unit,
    onResizeModeClick: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
    onInteraction: () -> Unit,
    onSwitchEngineClick: (() -> Unit)? = null,
    extras: PlayerExtraControls = PlayerExtraControls(),
) {
    val available = playerControlActions(
        playbackSnapshot = playbackSnapshot,
        resizeMode = resizeMode,
        onSubtitleClick = onSubtitleClick,
        onSubtitleLongClick = onSubtitleLongClick,
        onAudioClick = onAudioClick,
        onSourcesClick = onSourcesClick,
        onEpisodesClick = onEpisodesClick,
        onChaptersClick = onChaptersClick,
        onNextEpisodeClick = onNextEpisodeClick,
        onSpeedClick = onSpeedClick,
        onResizeModeClick = onResizeModeClick,
        onVideoSettingsClick = onVideoSettingsClick,
        onOpenInExternalPlayer = onOpenInExternalPlayer,
        onStreamInfoClick = onStreamInfoClick,
        onSubmitIntroClick = onSubmitIntroClick,
        onSwitchEngineClick = onSwitchEngineClick,
        extras = extras,
    )
    val bar = available.placedIn(extras.layout, PlayerToolbarPlacement.BAR)
    val overflow = available.placedIn(extras.layout, PlayerToolbarPlacement.OVERFLOW)
    val hasOverflow = overflow.isNotEmpty()
    var expanded by remember(hasOverflow) { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val startOffset = if (bar.firstOrNull()?.button == PlayerToolbarButton.NEXT_EPISODE) (-13).dp else (-12).dp
    LaunchedEffect(expanded, scrollState.maxValue) {
        if (expanded) scrollState.animateScrollTo(scrollState.maxValue) else scrollState.scrollTo(0)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerTimelineContentInset),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).offset(x = startOffset).horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                (if (expanded) bar + overflow else bar).forEach { action ->
                    PlayerAction(
                        description = action.description,
                        onClick = {
                            onInteraction()
                            action.onClick()
                        },
                        icon = action.icon,
                        painter = action.painter,
                        iconSize = action.iconSize,
                        tint = if (action.active) MaterialTheme.colorScheme.primary else Color.White,
                        onLongClick = action.onLongClick?.let { longClick ->
                            {
                                onInteraction()
                                longClick()
                            }
                        },
                    )
                }
                if (hasOverflow) {
                    PlayerAction(
                        description = stringResource(
                            if (expanded) Res.string.compose_player_fewer_actions else Res.string.compose_player_more_actions,
                        ),
                        onClick = {
                            expanded = !expanded
                            onInteraction()
                        },
                        icon = if (expanded) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    )
                }
            }
            Box(
                modifier = Modifier.height(48.dp).widthIn(min = 48.dp).clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(
                        if (showRemainingTime) Res.string.compose_player_show_elapsed_time else Res.string.compose_player_show_remaining_time,
                    ),
                    onClick = {
                        onRuntimeClick()
                        onInteraction()
                    },
                ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = formatPlaybackRuntime(displayedPositionMs, playbackSnapshot.durationMs, showRemainingTime),
                    style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontSize = (metrics.timeSize.value + 2).sp),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerAction(
    description: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null,
    iconSize: Dp = 24.dp,
    tint: Color = Color.White,
    onLongClick: (() -> Unit)? = null,
) {
    if (onLongClick != null) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            PlayerActionIcon(description, icon, painter, iconSize, tint)
        }
        return
    }
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        PlayerActionIcon(description, icon, painter, iconSize, tint)
    }
}

@Composable
private fun PlayerActionIcon(
    description: String,
    icon: ImageVector?,
    painter: Painter?,
    iconSize: Dp,
    tint: Color,
) {
    if (painter != null) {
        Icon(painter, description, tint = tint, modifier = Modifier.size(iconSize))
    } else if (icon != null) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun playerControlActions(
    playbackSnapshot: PlayerPlaybackSnapshot,
    resizeMode: PlayerResizeMode,
    onSubtitleClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onChaptersClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: () -> Unit,
    onResizeModeClick: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
    onSubtitleLongClick: (() -> Unit)? = null,
    onSwitchEngineClick: (() -> Unit)? = null,
    extras: PlayerExtraControls = PlayerExtraControls(),
): List<PlayerControlAction> =
    listOfNotNull(
        onNextEpisodeClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.NEXT_EPISODE,
                stringResource(Res.string.player_next_episode), it,
                icon = Icons.Rounded.SkipNext, iconSize = 40.dp,
            )
        },
        PlayerControlAction(
            PlayerToolbarButton.SUBTITLES,
            stringResource(Res.string.compose_player_subtitles), onSubtitleClick,
            painter = appIconPainter(AppIconResource.PlayerSubtitles),
            onLongClick = onSubtitleLongClick,
        ),
        PlayerControlAction(
            PlayerToolbarButton.AUDIO,
            stringResource(Res.string.compose_player_audio), onAudioClick,
            painter = appIconPainter(AppIconResource.PlayerAudioFilled),
        ),
        onChaptersClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.CHAPTERS,
                stringResource(Res.string.compose_player_chapters), it,
                icon = Icons.AutoMirrored.Rounded.Toc,
            )
        },
        onSourcesClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.SOURCES,
                stringResource(Res.string.compose_player_sources), it,
                painter = appIconPainter(AppIconResource.PlayerSource),
            )
        },
        onEpisodesClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.EPISODES,
                stringResource(Res.string.compose_player_episodes), it,
                painter = appIconPainter(AppIconResource.PlayerEpisodes),
            )
        },
        PlayerControlAction(
            PlayerToolbarButton.SPEED,
            "${stringResource(Res.string.compose_player_speed)} ${formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed)}",
            onSpeedClick, icon = Icons.Rounded.Speed,
        ),
        PlayerControlAction(
            PlayerToolbarButton.RESIZE,
            stringResource(resizeMode.labelRes), onResizeModeClick,
            painter = appIconPainter(AppIconResource.PlayerAspectRatio),
        ),
        onOpenInExternalPlayer?.let {
            PlayerControlAction(
                PlayerToolbarButton.EXTERNAL_PLAYER,
                stringResource(Res.string.streams_open_external_player), it,
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
            )
        },
        PlayerControlAction(
            PlayerToolbarButton.PLAYBACK_INFO,
            stringResource(Res.string.cd_stream_info), onStreamInfoClick,
            icon = Icons.Rounded.Info,
        ),
        onVideoSettingsClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.VIDEO_SETTINGS,
                stringResource(Res.string.player_action_video_settings), it,
                icon = Icons.Rounded.Tune,
            )
        },
        extras.onQualityClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.QUALITY,
                stringResource(Res.string.player_quality), it,
                icon = Icons.Rounded.HighQuality,
            )
        },
        extras.onRateClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.RATE,
                stringResource(Res.string.rating_your_rating), it,
                icon = if (extras.rated) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                active = extras.rated,
            )
        },
        onSwitchEngineClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.SWITCH_ENGINE,
                stringResource(Res.string.cd_switch_player_engine), it,
                icon = Icons.Rounded.SwapHoriz,
            )
        },
        onSubmitIntroClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.SUBMIT_INTRO,
                stringResource(Res.string.submit_intro_action), it,
                icon = Icons.Rounded.Flag,
            )
        },
        extras.onSleepTimerClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.SLEEP_TIMER,
                stringResource(Res.string.sleep_timer), it,
                icon = Icons.Rounded.Bedtime,
                active = extras.sleepTimerOn,
            )
        },
        extras.onDownloadNextClick?.let {
            PlayerControlAction(
                PlayerToolbarButton.DOWNLOAD_NEXT,
                stringResource(Res.string.download_next), it,
                icon = Icons.Rounded.DownloadForOffline,
                active = extras.savingNext,
            )
        },
    )

/** The actions this video has out of those the layout puts in [placement], in the layout's order. */
internal fun List<PlayerControlAction>.placedIn(layout: PlayerToolbarLayout, placement: PlayerToolbarPlacement) =
    layout.buttons(placement).mapNotNull { button -> firstOrNull { it.button == button } }

internal val PlayerExtraControls.rotateIcon: ImageVector
    get() = if (portrait) Icons.Rounded.StayCurrentLandscape else Icons.Rounded.StayCurrentPortrait

@Composable
internal fun PlayerExtraControls.rotateLabel(): String =
    stringResource(if (portrait) Res.string.player_rotate_landscape else Res.string.player_rotate_portrait)

internal val PlayerExtraControls.castIcon: ImageVector
    get() = if (casting) Icons.Rounded.CastConnected else Icons.Rounded.Cast

internal data class PlayerControlAction(
    val button: PlayerToolbarButton,
    val description: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val painter: Painter? = null,
    val iconSize: Dp = 24.dp,
    val onLongClick: (() -> Unit)? = null,
    val active: Boolean = false,
)
