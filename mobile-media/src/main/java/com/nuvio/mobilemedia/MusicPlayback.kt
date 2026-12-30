/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import com.nuvio.mobilemedia.music.*
import com.nuvio.mobilemedia.youtube.*
import kotlinx.coroutines.*

import com.music.bitchord.data.model.Song

/** Google Drive for downloaded songs (opened from Music › Local's ⋯): connect, upload them all, disconnect. */
@Composable
internal fun MusicDrivePage() {
    val context = LocalContext.current.applicationContext
    val drive = MusicDriveUploader
    val cloud by drive.state.collectAsState()
    val clients = library.integrations
    val credentials by clients.drive.collectAsState()
    LaunchedEffect(drive, credentials) { drive.init(context) }
    LazyColumn {
        item {
            if (!credentials.ready) {
                ClientForm(true)
            } else {
                if (!cloud.busy && !cloud.connected && cloud.signIn == null) Confirm("Remove Drive client") {
                    drive.resetClient()
                    clients.store(true, "", "")
                }
                cloud.message?.let { Text(it) }
                cloud.signIn?.let {
                    Text("Enter ${it.userCode} at ${it.url}")
                    Choice("Cancel") { drive.cancelSignIn() }
                }
                if (cloud.busy) LinearProgressIndicator()
                else if (cloud.connected) {
                    Strip {
                        Confirm("Upload all downloads to Drive") { drive.uploadAll(context) }
                        Choice("Disconnect Drive") { drive.disconnect() }
                    }
                } else Choice("Connect Drive") { drive.connect(context) }
            }
        }
    }
}
