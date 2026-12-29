/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.mobilemedia.music.LocalSheet
import com.nuvio.mobilemedia.music.MusicTheme
import com.nuvio.mobilemedia.music.SheetHeader
import com.nuvio.mobilemedia.music.SheetRow
import com.nuvio.mobilemedia.youtube.YtItemMenu
import com.nuvio.mobilemedia.youtube.YtKind
import com.nuvio.mobilemedia.youtube.YtPlaylistRow

internal enum class VideoMenuAction { Download, Save, WatchLater, Channel, Subscribe, HideChannel, Pin, DeletePlaylist, NotInterested }

/** ⋮ on a video, channel or playlist (or holding its card): one row per thing you can do with it. */
@Composable
internal fun VideoMenu(
    menu: YtItemMenu,
    close: () -> Unit,
    preview: @Composable () -> Unit,
    act: (VideoMenuAction) -> Unit,
    togglePlaylist: (YtPlaylistRow) -> Unit,
    createPlaylist: (String) -> Unit,
) = MusicTheme {
    LocalSheet(close) { VideoMenuRows(menu, preview, act, togglePlaylist, createPlaylist) }
}

@Composable
internal fun VideoMenuRows(
    menu: YtItemMenu,
    preview: @Composable () -> Unit,
    act: (VideoMenuAction) -> Unit,
    togglePlaylist: (YtPlaylistRow) -> Unit,
    createPlaylist: (String) -> Unit,
) {
    val item = menu.item
    var name by remember(item) { mutableStateOf("") }
    var deleting by remember(item) { mutableStateOf(false) }
    SheetHeader(item.thumbnail, item.title, item.author.orEmpty())
    if (menu.busy || menu.loadingPlaylists || menu.loadingChannel) LinearProgressIndicator(Modifier.fillMaxWidth())
    Column(Modifier.verticalScroll(rememberScrollState())) {
        menu.message?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.primary) }
        preview()
        if (item.kind == YtKind.VIDEO && item.videoId != null) {
            if (!item.isLive) SheetRow(Icons.Default.Download, stringResource(R.string.touch_media_download)) { act(VideoMenuAction.Download) }
            SheetRow(Icons.Default.WatchLater, stringResource(R.string.touch_media_watch_later)) { act(VideoMenuAction.WatchLater) }
            SheetRow(Icons.Default.Bookmark, stringResource(R.string.touch_media_save)) { act(VideoMenuAction.Save) }
        }
        if (item.kind == YtKind.PLAYLIST) {
            SheetRow(Icons.Default.PushPin, stringResource(if (menu.pinned) R.string.look_unpin else R.string.look_pin)) { act(VideoMenuAction.Pin) }
        }
        if (item.channelId != null) {
            SheetRow(Icons.Default.Person, stringResource(R.string.look_view_channel)) { act(VideoMenuAction.Channel) }
            menu.subscribed?.let { on ->
                SheetRow(if (on) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                    stringResource(if (on) R.string.look_unsubscribe else R.string.touch_youtube_ui_subscribe)) { act(VideoMenuAction.Subscribe) }
            }
        }
        if (menu.signedIn) SheetRow(Icons.Default.ThumbDown, stringResource(R.string.look_not_interested)) { act(VideoMenuAction.NotInterested) }
        if (item.channelId != null) SheetRow(Icons.Default.VisibilityOff, stringResource(R.string.look_hide_channel),
            stringResource(R.string.look_hide_channel_sub)) { act(VideoMenuAction.HideChannel) }
        if (item.kind == YtKind.PLAYLIST && menu.signedIn) SheetRow(Icons.Default.Delete,
            stringResource(if (deleting) R.string.look_delete_sure else R.string.look_delete_playlist), danger = true) {
            if (deleting) act(VideoMenuAction.DeletePlaylist) else deleting = true
        }
        if (menu.signedIn) menu.playlists?.let { playlists ->
            Text(stringResource(R.string.look_playlists), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            playlists.forEach { row ->
                SheetRow(if (row.contains) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, row.title) { togglePlaylist(row) }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                SearchBox(name, stringResource(R.string.touch_music_ui_new_playlist), { name = it }, stringResource(R.string.look_create)) {
                    if (name.isNotBlank()) { createPlaylist(name.trim()); name = "" }
                }
            }
        }
    }
}
