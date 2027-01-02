/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.app.features.livetv.media

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.datause.DataKind
import com.nuvio.app.features.datause.DataUseMeter
import com.nuvio.mobilemedia.MediaData
import com.nuvio.mobilemedia.MobileMedia
import com.nuvio.mobilemedia.unfinished
import com.nuvio.mobilemedia.playEpisode
import com.nuvio.mobilemedia.forgetUnfinished
import kotlinx.coroutines.launch

internal const val includesVideos = true

internal fun pauseOnlineMusic() = MobileMedia.pause()

internal suspend fun clearLinkedMedia(app: Context, id: Int) = MobileMedia.forget(app, id)

private fun linkMusic() {
    MobileMedia.beforeMusic = MusicPlayback::pause
    MobileMedia.report = com.nuvio.app.features.livetv.model.LiveTvLoadReport::add
    MobileMedia.dataUsed = { use, bytes ->
        DataUseMeter.add(
            when (use) {
                MediaData.MUSIC -> DataKind.MUSIC
                MediaData.YOUTUBE -> DataKind.YOUTUBE
                MediaData.DOWNLOAD -> DataKind.DOWNLOADS
            },
            bytes,
        )
    }
}

/** Music on the car's screen, which may ask before the app was ever opened. */
internal fun installCarMusic(app: Context) {
    MobileMedia.forCar = {
        com.nuvio.app.AppStorages.initializeForBackground(app)
        val profiles = com.nuvio.app.features.profiles.ProfileRepository
        if (profiles.state.value.profiles.isEmpty()) profiles.loadCachedProfiles()
        linkMusic()
        profiles.activeProfileId.takeIf { LiveTvPreferences.currentSettings().musicEnabled }
    }
}

@Composable
internal fun LinkedLifecycle(app: Context, profile: Int, enabled: Boolean, background: Boolean) {
    SideEffect { linkMusic() }
    LaunchedEffect(app, profile, enabled) { MobileMedia.checkProfile(app, profile, enabled) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (!background) pauseOnlineMusic()
    }
}

@Composable
internal fun LinkedMedia(
    video: Boolean,
    profile: Int,
    title: String,
    onBack: (() -> Unit)?,
    resume: String? = null,
    inline: Boolean = false,
    local: @Composable () -> Unit,
) {
    val pages = com.nuvio.app.features.livetv.ui.MediaPages
    DisposableEffect(Unit) { onDispose { if (inline) pages.section = emptyList() } }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val settings by LiveTvPreferences.settings.collectAsState()
    var pendingDownload by remember(profile, video) { mutableStateOf<Clip?>(null) }
    // Music's "Save songs to › With your other downloads": the folder the app's films and shows download to.
    SideEffect {
        MobileMedia.downloadsFolder = {
            app.getSharedPreferences("playlist_download_folders", Context.MODE_PRIVATE)
                .getString("uri_${com.nuvio.app.features.profiles.ProfileRepository.activeProfileId}", null)
        }
    }
    MobileMedia.Panel(
        profile = profile,
        video = video,
        resume = resume,
        whileBrowsing = settings.musicWhileBrowsing,
        download = { id, title, channel ->
            if (VideoLibrary.id(id) == id) pendingDownload = Clip(id, title, channel)
        },
        save = { key, id, title, channel ->
            if (VideoLibrary.id(id) == id) {
                val prefs = app.getSharedPreferences("nutube_$profile", 0)
                val previous = VideoLibrary.decode(prefs.getString(key, null))
                val clip = Clip(id, title, channel)
                val updated = listOf(clip) + previous.filterNot { it.id == id }
                prefs.edit().putString(key, VideoLibrary.encode(updated)).apply()
                if (key != "history") android.widget.Toast.makeText(app, "Saved", android.widget.Toast.LENGTH_SHORT).show()
            }
        },
        title = title,
        onBack = onBack,
        inline = inline,
        onTabs = { tabs, pick ->
            if (inline) {
                pages.pickSection = pick
                pages.section = tabs.map { com.nuvio.app.features.livetv.ui.MediaSectionTab(it.id, it.label, it.icon, it.selected) }
            }
        },
        personal = {
            // Music › Local's Navidrome / WebDAV / Saved queues open the phone's own page at that spot.
            MobileMedia.takeLocalStart()?.let { com.nuvio.app.features.livetv.ui.MediaPages.localStart = it }
            local()
        },
    )
    pendingDownload?.let { clip ->
        VideoDownloadDialog(profile, clip) { pendingDownload = null }
    }
}

/** What Home's Continue watching shows besides the shows. A video opens over Home; a podcast plays and opens Music. */
@Composable
private fun unfinishedMedia(): List<com.nuvio.app.features.home.ticket.ContinueMedia> {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val profile by LiveTvPreferences.activeProfile.collectAsState()
    val settings by LiveTvPreferences.settings.collectAsState()
    val showing by com.nuvio.app.features.livetv.ui.MediaPages.showing.collectAsState()
    val scope = rememberCoroutineScope()
    var video by remember(profile) { mutableStateOf<String?>(null) }
    var changes by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { changes++ }
    val found by produceState(emptyList<com.nuvio.mobilemedia.UnfinishedMedia>(), profile, settings.musicEnabled, settings.videosEnabled, showing, video, changes) {
        value = MobileMedia.unfinished(app, profile, settings.musicEnabled, settings.videosEnabled)
    }
    video?.let { id ->
        val close = { video = null }
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                    LinkedMedia(true, profile, "Free-Tube", onBack = close, resume = id) { VideoPage(profile) }
                }
            }
        }
    }
    fun open(item: com.nuvio.mobilemedia.UnfinishedMedia) {
        if (!item.podcast) {
            video = item.id
            return
        }
        scope.launch {
            if (runCatching { MobileMedia.playEpisode(app, profile, item.id) }.getOrDefault(false)) {
                com.nuvio.app.features.livetv.ui.MediaPages.open(com.nuvio.app.features.livetv.ui.MediaPages.MUSIC)
            }
        }
    }
    return remember(found, profile) {
        found.map { item ->
            com.nuvio.app.features.home.ticket.ContinueMedia(
                item.id, item.title, item.maker, item.picture, item.positionMs, item.durationMs, item.at, item.podcast,
                open = { open(item) },
                remove = { scope.launch { runCatching { MobileMedia.forgetUnfinished(app, profile, item.id) }; changes++ } },
            )
        }
    }
}

internal fun installContinueVideos() {
    com.nuvio.app.features.livetv.ui.MediaPages.unfinished = { unfinishedMedia() }
    com.nuvio.app.features.livetv.ui.MediaPages.musicPlaying = { com.nuvio.mobilemedia.musicIsOn() }
    com.nuvio.app.features.livetv.ui.MediaPages.continueVideos = {
        val profile by LiveTvPreferences.activeProfile.collectAsState()
        val settings by LiveTvPreferences.settings.collectAsState()
        if (settings.videosEnabled) com.nuvio.mobilemedia.ContinueVideos(profile) { id, close ->
            Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                        // NuTube's own heading, with a back arrow to Home.
                        LinkedMedia(true, profile, "Free-Tube", onBack = close, resume = id) { VideoPage(profile) }
                    }
                }
            }
        }
    }
}

/** NuTube downloads get their links from the lookup NuTube's player uses. */
private suspend fun playerDownloadLinks(
    context: Context, profile: Int, id: String, refused: Set<String>,
): List<VideoDownloadQuality> = try {
    val found = MobileMedia.videoDownload(context, profile, id, refused)
    found.choices.map {
        VideoDownloadQuality(it.height, androidx.media3.common.MediaItem.fromUri(it.videoUrl), VideoParts(
            client = found.client, userAgent = found.userAgent,
            videoUrl = it.videoUrl, videoBytes = it.videoBytes, audioUrl = it.audioUrl, audioBytes = it.audioBytes,
        ))
    }
} catch (e: com.nuvio.mobilemedia.youtube.VideoDownloadRefused) {
    if (e.live) throw VideoDownloadProblem(context.getString(com.nuvio.app.R.string.nt_download_live), final = true)
    throw VideoDownloadProblem(e.reason ?: context.getString(com.nuvio.app.R.string.nt_download_no_link))
}

/** Settings › NuTube / Settings › Music show the page's own ⚙ list; the Music ⚙ shows the app's Music switches. */
internal fun installMediaOptions(app: Context) {
    com.nuvio.app.features.backup.BackupLinks.music = object : com.nuvio.app.features.backup.BackupPart {
        override suspend fun save(profileId: Int) = MobileMedia.backUp(app, profileId)
        override suspend fun restore(profileId: Int, text: String) = MobileMedia.restore(app, profileId, text)
    }
    com.nuvio.app.features.backup.BackupLinks.signIns = object : com.nuvio.app.features.backup.SignInStore {
        override val ids get() = MobileMedia.signIns
        override suspend fun read(profileId: Int, id: String) = MobileMedia.signIn(app, profileId, id)
        override suspend fun write(profileId: Int, id: String, text: String) = MobileMedia.restoreSignIn(app, profileId, id, text)
        override suspend fun written(profileId: Int) = MobileMedia.startAnew(app, profileId)
    }
    com.nuvio.app.features.livetv.ui.MediaPages.options = { videos, profile -> MobileMedia.Options(profile, videos) }
    NuTubeDownloads.links = ::playerDownloadLinks
    MobileMedia.askGemini = { com.nuvio.app.features.home.sagas.SagaAi.write(it) }
    MobileMedia.onTv = com.nuvio.app.tv.TvMode.on
    if (com.nuvio.app.tv.TvMode.on) MobileMedia.signInQr = { com.nuvio.app.tv.SignInQr(it) }
    MobileMedia.musicSwitches = { com.nuvio.app.features.livetv.ui.MusicPageSwitches() }
}
