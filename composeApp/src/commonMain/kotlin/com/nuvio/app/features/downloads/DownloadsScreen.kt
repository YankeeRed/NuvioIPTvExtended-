package com.nuvio.app.features.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioActionLabel
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.NuvioSectionLabel
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.TicketShelfHeader
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.features.cloud.seasonPlace
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.library.EpisodePickDialog
import com.nuvio.app.features.updater.StarfishNap
import com.nuvio.app.features.updater.StarfishRunner
import com.nuvio.app.features.watched.WatchedRepository
import kotlinx.coroutines.CancellationException
import com.nuvio.app.features.profiles.ProfileRepository
import nuvio.composeapp.generated.resources.dlp_downloading
import nuvio.composeapp.generated.resources.downloads_status_failed
import nuvio.composeapp.generated.resources.playlist_download_reconnect
import nuvio.composeapp.generated.resources.playlist_download_folder
import nuvio.composeapp.generated.resources.playlist_download_choose
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_delete
import nuvio.composeapp.generated.resources.action_delete_confirm_message
import nuvio.composeapp.generated.resources.compose_settings_root_downloads_title
import nuvio.composeapp.generated.resources.downloads_delete_message
import nuvio.composeapp.generated.resources.downloads_delete_title
import nuvio.composeapp.generated.resources.downloads_empty_message
import nuvio.composeapp.generated.resources.downloads_empty_title
import nuvio.composeapp.generated.resources.downloads_episodes
import nuvio.composeapp.generated.resources.downloads_files
import nuvio.composeapp.generated.resources.downloads_lock_show
import nuvio.composeapp.generated.resources.downloads_unlock_show
import nuvio.composeapp.generated.resources.downloads_show_locked
import nuvio.composeapp.generated.resources.downloads_show_unlocked
import nuvio.composeapp.generated.resources.downloads_open_directory
import nuvio.composeapp.generated.resources.downloads_folder_away
import nuvio.composeapp.generated.resources.downloads_folder_inside
import nuvio.composeapp.generated.resources.downloads_folder_partly
import nuvio.composeapp.generated.resources.downloads_open_directory_failed
import nuvio.composeapp.generated.resources.downloads_pause_all
import nuvio.composeapp.generated.resources.downloads_resume_all
import nuvio.composeapp.generated.resources.downloads_section_active
import nuvio.composeapp.generated.resources.downloads_section_downloaded
import nuvio.composeapp.generated.resources.downloads_titles
import nuvio.composeapp.generated.resources.dlp_movies
import nuvio.composeapp.generated.resources.dlp_music
import nuvio.composeapp.generated.resources.dlp_open_music
import nuvio.composeapp.generated.resources.dlp_settings
import nuvio.composeapp.generated.resources.dlp_videos
import nuvio.composeapp.generated.resources.episode_fix_taken
import nuvio.composeapp.generated.resources.episodes_season
import nuvio.composeapp.generated.resources.episodes_specials
import nuvio.composeapp.generated.resources.ticket_on_this_phone
import nuvio.composeapp.generated.resources.ticket_saving_now
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onOpenDownload: (DownloadItem) -> Unit,
    onOpenDetails: (DownloadItem) -> Unit,
    initialShowId: String? = null,
    onNavigateToShow: ((showId: String, title: String) -> Unit)? = null,
    onBackFromShow: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    // NuTube videos and Music songs (Android): one Downloads page for everything.
    val media = MediaDownloads.source
    val noMedia = remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<MediaDownload>()) }
    val mediaItems by (media?.items ?: noMedia).collectAsStateWithLifecycle()
    LaunchedEffect(media) { media?.refresh() }
    var filter by rememberSaveable { mutableStateOf(DownloadFilter.All) }
    val uiState by remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.shownState
    }.collectAsStateWithLifecycle()
    val watchProgressState by remember {
        WatchProgressRepository.ensureLoaded()
        WatchProgressRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.completedItems.size) {
        DownloadsRepository.markCompletedSeen()
    }

    var selectedShowId by rememberSaveable(initialShowId) { mutableStateOf(initialShowId) }
    var actionsItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var fixItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val smartSettings by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    val speeds = rememberDownloadSpeeds(uiState.items)
    val run = rememberDownloadRun(uiState.items)
    val makeRoom = remember(uiState.items, smartSettings, watchProgressState, watchedState) {
        if (smartSettings.bytesOverLimit(uiState.items) > 0L) SmartDownloads.makeRoom(smartSettings) else emptyList()
    }
    val watchStatusOf = remember(watchProgressState, watchedState) {
        { item: DownloadItem -> item.watchStatus(watchProgressState) }
    }
    val noFileManagerText = stringResource(Res.string.downloads_open_directory_failed)
    val folderInsideAppText = stringResource(Res.string.downloads_folder_inside)
    val folderPartlyText = stringResource(Res.string.downloads_folder_partly)
    val onOpenActions: (DownloadItem) -> Unit = { actionsItemId = it.id }

    // An OVA saved as an episode the season doesn't have gets its own number.
    val unnamed = selectedShowId?.let { id -> uiState.items.filter { it.parentMetaId == id && it.isEpisode && it.episodeTitle.isNullOrBlank() } }.orEmpty()
    LaunchedEffect(selectedShowId, unnamed.map { it.id }) {
        val first = unnamed.firstOrNull() ?: return@LaunchedEffect
        val videos = try {
            MetaDetailsRepository.fetch(first.parentMetaType, first.parentMetaId)?.videos.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        DownloadsRepository.numberOvas(first.parentMetaId, videos)
    }

    PlatformBackHandler(enabled = selectedShowId != null && onBackFromShow == null) {
        selectedShowId = null
    }

    BoxWithConstraints {
    val columns = downloadColumns(maxWidth)
    NuvioScreen(titleAddsStatusBar = true) {
        stickyHeader {
            NuvioScreenHeader(
                // A show's name is on its picture below, however long it is.
                title = stringResource(Res.string.compose_settings_root_downloads_title),
                // "Downloads" shrinks to fit beside the buttons instead of breaking in the middle of the word.
                singleLineTitle = true,
                onBack = {
                    if (selectedShowId != null) {
                        onBackFromShow?.invoke() ?: run { selectedShowId = null }
                    } else {
                        onBack()
                    }
                },
                actions = {
                    selectedShowId?.let { showId ->
                        val locked = smartSettings.isShowLocked(showId)
                        val message = stringResource(if (locked) Res.string.downloads_show_unlocked else Res.string.downloads_show_locked)
                        IconButton(
                            onClick = {
                                DownloadsRepository.updateSmartSettings { it.lockShow(showId, !locked) }
                                NuvioToastController.show(message)
                            },
                        ) {
                            Icon(
                                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = stringResource(if (locked) Res.string.downloads_unlock_show else Res.string.downloads_lock_show),
                                tint = if (locked && LocalTicketLook.current) MaterialTheme.nuvio.colors.accent else LocalContentColor.current,
                            )
                        }
                    }
                    if (onOpenSettings != null && selectedShowId == null) IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(Res.string.dlp_settings),
                        )
                    }
                    IconButton(
                        onClick = {
                            when (DownloadsPlatformDownloader.openDownloadsDirectory()) {
                                OpenedFolder.OPENED -> if (uiState.items.any { it.status == DownloadStatus.Completed && it.folder == null && !it.inPickedFolder }) NuvioToastController.show(folderPartlyText)
                                OpenedFolder.INSIDE_APP -> NuvioToastController.show(folderInsideAppText)
                                OpenedFolder.NO_FILE_MANAGER -> NuvioToastController.show(noFileManagerText)
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = stringResource(Res.string.downloads_open_directory),
                        )
                    }
                },
            )
        }

        val showId = selectedShowId
        if (showId == null) {
            downloadsRootContent(
                items = uiState.items,
                media = mediaItems,
                source = media,
                filter = filter,
                columns = columns,
                onFilter = { filter = it },
                speeds = speeds,
                smart = smartSettings,
                run = run,
                makeRoom = makeRoom,
                watchStatusOf = watchStatusOf,
                onPlay = onOpenDownload,
                onOpenShow = { item ->
                    onNavigateToShow?.invoke(item.parentMetaId, item.title) ?: run { selectedShowId = item.parentMetaId }
                },
                onOpenActions = onOpenActions,
            )
        } else {
            downloadsShowContent(
                episodes = uiState.items
                    .filter { it.isEpisode && it.parentMetaId == showId }
                    .sortedForSeriesDownloads(),
                speeds = speeds,
                smart = smartSettings,
                watchStatusOf = watchStatusOf,
                onPlay = onOpenDownload,
                onOpenActions = onOpenActions,
            )
        }
    }
    }

    val actionsItem = actionsItemId?.let { id -> uiState.items.firstOrNull { it.id == id } }
    DownloadActionSheet(
        item = actionsItem,
        watchStatus = actionsItem?.let(watchStatusOf) ?: DownloadWatchStatus(),
        onDismiss = { actionsItemId = null },
        onPlay = { actionsItem?.let(onOpenDownload) },
        onToggleTransfer = { actionsItem?.toggleTransfer() },
        onOpenDetails = { actionsItem?.let(onOpenDetails) },
        onDelete = { deleteItemId = actionsItem?.id },
        locked = actionsItem?.let(smartSettings::isLocked) == true,
        showLocked = actionsItem?.let { it.isEpisode && smartSettings.isShowLocked(it.parentMetaId) } == true,
        onLock = { on -> actionsItem?.let { item -> DownloadsRepository.updateSmartSettings { it.lock(item, on) } } },
        onChangeEpisode = { fixItemId = actionsItem?.id },
    )
    fixItemId?.let { id -> uiState.items.firstOrNull { it.id == id } }?.let { item ->
        val taken = stringResource(Res.string.episode_fix_taken)
        EpisodePickDialog(
            showType = item.parentMetaType,
            showId = item.parentMetaId,
            fileName = item.fileName,
            onPick = { video ->
                fixItemId = null
                val same = video.season == item.seasonNumber && video.episode == item.episodeNumber
                if (!same && !DownloadsRepository.renumber(item.id, video)) NuvioToastController.show(taken)
            },
            onDismiss = { fixItemId = null },
        )
    }
    media?.Host()

    val deleteItem = deleteItemId?.let { id -> uiState.items.firstOrNull { it.id == id } }
    if (deleteItem != null) {
        val reconnectMessage = deleteItem.folder?.let { stringResource(Res.string.playlist_download_reconnect, it.label) }
            ?: if (deleteItem.inPickedFolder) stringResource(Res.string.downloads_folder_away) else null
        DeleteDownloadDialog(
            item = deleteItem,
            onConfirm = {
                if (!DownloadsRepository.cancelDownload(deleteItem.id) && reconnectMessage != null) {
                    NuvioToastController.show(reconnectMessage)
                }
                deleteItemId = null
            },
            onDismiss = { deleteItemId = null },
        )
    }
}

private fun LazyListScope.downloadsRootContent(
    items: List<DownloadItem>,
    media: List<MediaDownload>,
    source: MediaDownloadSource?,
    filter: DownloadFilter,
    columns: Int,
    onFilter: (DownloadFilter) -> Unit,
    speeds: Map<String, Long>,
    smart: SmartDownloadSettings,
    run: DownloadRun?,
    makeRoom: List<DownloadItem>,
    watchStatusOf: (DownloadItem) -> DownloadWatchStatus,
    onPlay: (DownloadItem) -> Unit,
    onOpenShow: (DownloadItem) -> Unit,
    onOpenActions: (DownloadItem) -> Unit,
) {
    val videos = media.filter { it.kind == MediaDownloadKind.Video }
    val songs = media.filter { it.kind == MediaDownloadKind.Song }
    if (items.isEmpty() && media.isEmpty()) {
        item(key = "empty") {
            DownloadsEmptyState(
                title = stringResource(Res.string.downloads_empty_title),
                message = stringResource(Res.string.downloads_empty_message),
            )
        }
        return
    }

    val entries = items.downloadedEntries()
    val doneVideos = videos.filter { !it.active }
    val doneSongs = songs.filter { !it.active }
    val showMovies = filter == DownloadFilter.All || filter == DownloadFilter.Movies
    val showVideos = filter == DownloadFilter.All || filter == DownloadFilter.Videos
    val showMusic = filter == DownloadFilter.All || filter == DownloadFilter.Music
    val activeItems = if (showMovies) items.filter { it.status != DownloadStatus.Completed } else emptyList()
    val activeMedia = media.filter {
        it.active && ((it.kind == MediaDownloadKind.Video && showVideos) || (it.kind == MediaDownloadKind.Song && showMusic))
    }

    item(key = "storage") {
        StorageBar(
            movies = items.sumOf { it.sizeOnDiskBytes },
            videos = doneVideos.sumOf { it.bytes },
            music = doneSongs.sumOf { it.bytes },
            free = source?.freeBytes(),
            mediaShown = source != null && media.isNotEmpty(),
        )
    }
    if (showMovies && smart.bytesOverLimit(items) > 0L) item(key = "storage_limit") {
        StorageLimitCard(
            limitGb = smart.storageLimitGb,
            usedBytes = items.sumOf { it.sizeOnDiskBytes },
            toRemove = makeRoom,
            onRemove = { DownloadRemovals.remove(makeRoom, keepAfterUndo = false) },
        )
    }
    // Filter chips only when there's more than films and shows to tell apart.
    if (source != null && media.isNotEmpty()) item(key = "filters") {
        DownloadFilterChips(
            selected = filter,
            movies = entries.size,
            videos = doneVideos.size.takeIf { videos.isNotEmpty() },
            music = doneSongs.size.takeIf { songs.isNotEmpty() },
            onSelect = onFilter,
        )
    }

    if (run != null && showMovies) item(key = "starfish") { StarfishRunner(progress = run.progress, done = run.done) }

    if (activeItems.isNotEmpty() || activeMedia.isNotEmpty()) {
        item(key = "active_card") {
            val going = activeItems.any { it.status == DownloadStatus.Downloading } ||
                activeMedia.any { it.state == MediaDownloadState.Downloading || it.state == MediaDownloadState.Waiting ||
                    it.state == MediaDownloadState.WaitingForWifi }
            val stopped = activeItems.any { it.status == DownloadStatus.Paused } ||
                activeMedia.any { it.state == MediaDownloadState.Paused }
            val failed = activeItems.count { it.status == DownloadStatus.Failed } +
                activeMedia.count { it.state == MediaDownloadState.Failed }
            val unfinished = activeItems.size + activeMedia.size - failed
            ActiveDownloadsCard(
                title = if (unfinished > 0 && LocalTicketLook.current) stringResource(Res.string.ticket_saving_now)
                    else if (unfinished > 0) stringResource(Res.string.dlp_downloading, unfinished)
                    else stringResource(Res.string.downloads_status_failed) + " · " + failed,
                actionText = when {
                    going -> stringResource(Res.string.downloads_pause_all)
                    stopped -> stringResource(Res.string.downloads_resume_all)
                    else -> null
                },
                onAction = {
                    if (going) {
                        DownloadsRepository.pauseActiveDownloads()
                        source?.pauseAll()
                    } else {
                        DownloadsRepository.resumePausedDownloads()
                        source?.resumeAll()
                    }
                },
            ) {
                activeItems.forEach { item ->
                    ActiveDownloadRow(
                        item = item,
                        speedBytesPerSecond = speeds[item.id],
                        inShowPage = false,
                        onToggle = item::toggleTransfer,
                        onOpenActions = { onOpenActions(item) },
                    )
                }
                activeMedia.forEach { item ->
                    ActiveMediaRow(
                        item = item,
                        onToggle = {
                            when (item.state) {
                                MediaDownloadState.Paused, MediaDownloadState.Failed -> source?.resume(item)
                                else -> source?.pause(item)
                            }
                        },
                        onRemove = { source?.remove(item) },
                    )
                }
            }
        }
    }

    if (showMovies && entries.isNotEmpty()) {
        item(key = "downloaded_header") {
            SectionHeader(
                title = stringResource(
                    when {
                        source != null && media.isNotEmpty() -> Res.string.dlp_movies
                        LocalTicketLook.current -> Res.string.ticket_on_this_phone
                        else -> Res.string.downloads_section_downloaded
                    },
                ),
            )
        }
        items(items = entries.chunked(columns), key = { row -> row.first().key }) { row ->
            DownloadedPosters(
                entries = row,
                columns = columns,
                watchStatusOf = watchStatusOf,
                isLocked = { entry ->
                    when (entry) {
                        is DownloadedEntry.Movie -> smart.isLocked(entry.item)
                        is DownloadedEntry.Show -> smart.isShowLocked(entry.episodes.first().parentMetaId)
                    }
                },
                onOpen = { entry ->
                    when (entry) {
                        is DownloadedEntry.Movie -> onPlay(entry.item)
                        is DownloadedEntry.Show -> onOpenShow(entry.episodes.first())
                    }
                },
                onOpenActions = onOpenActions,
            )
        }
    }

    val files = items.filter { it.isFile && it.status == DownloadStatus.Completed }
    if (filter == DownloadFilter.All && files.isNotEmpty()) {
        item(key = "files_header") { SectionHeader(title = stringResource(Res.string.downloads_files)) }
        items(items = files, key = { "file:" + it.id }) { file ->
            DownloadedFileRow(item = file, onOpen = { onPlay(file) }, onOpenActions = { onOpenActions(file) })
        }
    }

    if (showVideos && doneVideos.isNotEmpty()) {
        item(key = "videos_header") { SectionHeader(title = stringResource(Res.string.dlp_videos)) }
        items(items = doneVideos, key = { "video:" + it.key }) { video ->
            DownloadedVideoRow(
                item = video,
                onPlay = { source?.open(video) },
                onOpenActions = { source?.openMenu(video) },
            )
        }
    }

    if (showMusic && doneSongs.isNotEmpty()) {
        item(key = "music_header") {
            SectionHeader(
                title = stringResource(Res.string.dlp_music),
                actionText = stringResource(Res.string.dlp_open_music),
                onAction = { source?.openMusic() },
            )
        }
        val albums = doneSongs.groupBy { it.albumKey ?: ("song:" + it.key) }.values.toList()
        if (filter == DownloadFilter.Music) {
            items(items = albums, key = { "album:" + (it.first().albumKey ?: it.first().key) }) { songsOfAlbum ->
                DownloadedAlbumRow(songs = songsOfAlbum, onOpen = { source?.openMusic() })
            }
        } else item(key = "music_albums") {
            AlbumCoverRow(albums = albums, onOpen = { source?.openMusic() })
        }
    }
}

private fun LazyListScope.downloadsShowContent(
    episodes: List<DownloadItem>,
    speeds: Map<String, Long>,
    smart: SmartDownloadSettings,
    watchStatusOf: (DownloadItem) -> DownloadWatchStatus,
    onPlay: (DownloadItem) -> Unit,
    onOpenActions: (DownloadItem) -> Unit,
) {
    if (episodes.isEmpty()) {
        item(key = "empty") {
            DownloadsEmptyState(title = stringResource(Res.string.downloads_empty_title))
        }
        return
    }

    item(key = "summary") { DownloadedShowHero(episodes, watchStatusOf, onPlay, smart.isShowLocked(episodes.first().parentMetaId)) }

    episodes
        .groupBy { it.seasonNumber ?: 0 }
        .toList()
        .sortedBy { (season, _) -> seasonPlace(season) }
        .forEach { (season, seasonEpisodes) ->
            item(key = "season_$season") {
                SectionHeader(
                    title = if (season == 0) {
                        stringResource(Res.string.episodes_specials)
                    } else {
                        stringResource(Res.string.episodes_season, season)
                    },
                    detail = listOf(
                        pluralStringResource(Res.plurals.downloads_episodes, seasonEpisodes.size, seasonEpisodes.size),
                        formatBytes(seasonEpisodes.sumOf { it.sizeOnDiskBytes }),
                    ).joinToString(DownloadTextSeparator),
                )
            }
            items(items = seasonEpisodes, key = { it.id }) { item ->
                if (item.status == DownloadStatus.Completed) {
                    DownloadedEpisodeRow(
                        item = item,
                        watchStatus = watchStatusOf(item),
                        onPlay = { onPlay(item) },
                        onOpenActions = { onOpenActions(item) },
                        locked = smart.isLocked(item),
                    )
                } else {
                    ActiveDownloadRow(
                        item = item,
                        speedBytesPerSecond = speeds[item.id],
                        inShowPage = true,
                        onToggle = item::toggleTransfer,
                        onOpenActions = { onOpenActions(item) },
                    )
                }
            }
        }
}

@Composable
private fun SectionHeader(
    title: String,
    detail: String? = null,
    actionText: String? = null,
    onAction: () -> Unit = {},
) {
    if (LocalTicketLook.current) return TicketShelfHeader(title, Modifier.padding(top = 6.dp), onViewAllClick = onAction.takeIf { actionText != null }, action = actionText, detail = detail)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NuvioTokens.Space.s8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NuvioSectionLabel(text = title)
        when {
            actionText != null -> NuvioActionLabel(text = actionText, onClick = onAction)
            detail != null -> Text(
                text = detail,
                style = MaterialTheme.nuvioTypeScale.bodySm,
                color = MaterialTheme.nuvio.colors.textMuted,
            )
        }
    }
}

@Composable
private fun DownloadsEmptyState(
    title: String,
    message: String? = null,
) {
    val tokens = MaterialTheme.nuvio
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTokens.Space.s24, vertical = NuvioTokens.Space.s64),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s8),
    ) {
        StarfishNap(Modifier.padding(bottom = NuvioTokens.Space.s8))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DeleteDownloadDialog(
    item: DownloadItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val name = listOfNotNull(item.title, item.episodeCode()).joinToString(" ")
    val sizeBytes = item.sizeOnDiskBytes
    NuvioStatusModal(
        title = stringResource(Res.string.downloads_delete_title, name),
        message = if (sizeBytes > 0L) {
            stringResource(Res.string.downloads_delete_message, formatBytes(sizeBytes))
        } else {
            stringResource(Res.string.action_delete_confirm_message)
        },
        isVisible = true,
        destructive = true,
        confirmText = stringResource(Res.string.action_delete),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

internal sealed interface DownloadedEntry {
    val key: String
    val addedAtEpochMs: Long

    data class Movie(val item: DownloadItem) : DownloadedEntry {
        override val key: String get() = item.id
        override val addedAtEpochMs: Long get() = item.createdAtEpochMs
    }

    data class Show(
        val episodes: List<DownloadItem>,
        val downloadingCount: Int,
    ) : DownloadedEntry {
        override val key: String get() = "show:${episodes.first().parentMetaId}"
        override val addedAtEpochMs: Long get() = episodes.maxOf { it.createdAtEpochMs }
    }
}

internal fun List<DownloadItem>.downloadedEntries(): List<DownloadedEntry> {
    val completed = filter { it.status == DownloadStatus.Completed && !it.isFile }
    val downloadingByShow = filter { it.isEpisode && it.status != DownloadStatus.Completed }
        .groupingBy { it.parentMetaId }
        .eachCount()
    val movies = completed
        .filterNot { it.isEpisode }
        .map { DownloadedEntry.Movie(it) }
    val shows = completed
        .filter { it.isEpisode }
        .groupBy { it.parentMetaId }
        .map { (showId, episodes) ->
            DownloadedEntry.Show(
                episodes = episodes.sortedForSeriesDownloads(),
                downloadingCount = downloadingByShow[showId] ?: 0,
            )
        }
    return (movies + shows).sortedByDescending { it.addedAtEpochMs }
}

private fun DownloadItem.toggleTransfer() {
    when (status) {
        DownloadStatus.Downloading -> DownloadsRepository.pauseDownload(id)
        DownloadStatus.Paused -> DownloadsRepository.resumeDownload(id)
        DownloadStatus.Failed -> DownloadsRepository.retryDownload(id)
        DownloadStatus.Completed -> Unit
    }
}
