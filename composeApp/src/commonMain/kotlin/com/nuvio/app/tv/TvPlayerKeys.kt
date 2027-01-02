package com.nuvio.app.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** What a button of the remote does in the player. */
internal enum class TvPlayerAction { SHOW_CONTROLS, TOGGLE, PLAY, PAUSE, BACK_10, FORWARD_10, CHANNEL_UP, CHANNEL_DOWN, NEXT, CONFIRM, STILL_HERE }

/**
 * [onVideo]: the remote is on the picture itself and not on one of its buttons. [offered]: Skip intro, the next episode or
 * another question is on the screen, which OK answers.
 */
internal fun tvPlayerAction(key: Key, onVideo: Boolean, live: Boolean, offered: Boolean): TvPlayerAction? = when (key) {
    Key.MediaPlayPause, Key.Spacebar -> TvPlayerAction.TOGGLE
    Key.MediaPlay -> TvPlayerAction.PLAY
    Key.MediaPause, Key.MediaStop -> TvPlayerAction.PAUSE
    Key.MediaRewind -> TvPlayerAction.BACK_10
    Key.MediaFastForward -> TvPlayerAction.FORWARD_10
    Key.MediaNext -> if (live) TvPlayerAction.CHANNEL_UP else TvPlayerAction.NEXT
    Key.ChannelUp -> if (live) TvPlayerAction.CHANNEL_UP else null
    Key.ChannelDown -> if (live) TvPlayerAction.CHANNEL_DOWN else null
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (!onVideo) TvPlayerAction.STILL_HERE else if (offered) TvPlayerAction.CONFIRM else TvPlayerAction.SHOW_CONTROLS
    Key.DirectionLeft -> if (!onVideo) TvPlayerAction.STILL_HERE else if (live) TvPlayerAction.SHOW_CONTROLS else TvPlayerAction.BACK_10
    Key.DirectionRight -> if (!onVideo) TvPlayerAction.STILL_HERE else if (live) TvPlayerAction.SHOW_CONTROLS else TvPlayerAction.FORWARD_10
    Key.DirectionUp -> if (!onVideo) TvPlayerAction.STILL_HERE else if (live) TvPlayerAction.CHANNEL_UP else TvPlayerAction.SHOW_CONTROLS
    Key.DirectionDown -> if (!onVideo) TvPlayerAction.STILL_HERE else if (live) TvPlayerAction.CHANNEL_DOWN else TvPlayerAction.SHOW_CONTROLS
    else -> null
}

internal fun tvPlayerAction(event: KeyEvent, onVideo: Boolean, live: Boolean, offered: Boolean): TvPlayerAction? =
    if (event.type == KeyEventType.KeyDown) tvPlayerAction(event.key, onVideo, live, offered) else null

/** The channel after or before [current], round the end of the list. */
internal fun <T> neighbour(list: List<T>, current: (T) -> Boolean, step: Int): T? {
    if (list.isEmpty()) return null
    val at = list.indexOfFirst(current)
    return if (at < 0) list.first() else list[(at + step).mod(list.size)]
}
