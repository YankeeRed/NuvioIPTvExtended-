/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** What Music and YouTube load data for. */
enum class MediaData { MUSIC, YOUTUBE, DOWNLOAD }

/** Counts what a source really reads from the network; songs kept on the phone never reach it. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class MediaDataListener(private val kind: MediaData) : TransferListener {
    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) MobileMedia.dataUsed(kind, bytesTransferred.toLong())
    }
}
