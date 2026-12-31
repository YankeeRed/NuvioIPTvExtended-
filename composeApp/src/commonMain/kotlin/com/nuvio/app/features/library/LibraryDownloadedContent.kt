package com.nuvio.app.features.library

import com.nuvio.app.core.ui.LocalTicketLook
import nuvio.composeapp.generated.resources.downloads_lock
import nuvio.composeapp.generated.resources.downloads_unlock
import nuvio.composeapp.generated.resources.downloads_unlock_show
import nuvio.composeapp.generated.resources.library_downloaded_delete_locked
import nuvio.composeapp.generated.resources.library_downloaded_lock_show
import nuvio.composeapp.generated.resources.library_downloaded_locked_count
import nuvio.composeapp.generated.resources.library_downloaded_delete_title
import com.nuvio.app.core.ui.NuvioBottomSheetActionRow
import com.nuvio.app.core.ui.NuvioBottomSheetDivider
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.features.downloads.SmartDownloadSettings
import com.nuvio.app.features.downloads.isLocked
import com.nuvio.app.features.downloads.isShowLocked
import com.nuvio.app.features.downloads.lock
import com.nuvio.app.features.downloads.lockShow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.library_downloaded_delete_message
import nuvio.composeapp.generated.resources.library_downloaded_delete_failed
import nuvio.composeapp.generated.resources.library_downloaded_delete_all_title
import nuvio.composeapp.generated.resources.library_downloaded_delete_all_message
import nuvio.composeapp.generated.resources.action_delete
import nuvio.composeapp.generated.resources.action_cancel
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.NuvioStatusModal
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadedEntry
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.downloadedEntries
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.downloads.sizeOnDiskBytes
import com.nuvio.app.features.downloads.watchStatus
import com.nuvio.app.features.home.components.HomeEmptyStateCard
import com.nuvio.app.features.home.components.PosterGridRow
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.downloads_episodes
import nuvio.composeapp.generated.resources.library_downloaded_empty_message
import nuvio.composeapp.generated.resources.library_downloaded_empty_title
import nuvio.composeapp.generated.resources.downloads_watched_count
import nuvio.composeapp.generated.resources.media_movie
import nuvio.composeapp.generated.resources.ticket_ep_count
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A film, or a show with its downloaded episodes, as one poster in Library › Downloaded. */
internal data class DownloadedTitle(
    val item: LibraryItem,
    val downloads: List<DownloadItem>,
    val isShow: Boolean,
    val watchedCount: Int,
) {
    val sizeBytes: Long get() = downloads.sumOf { it.sizeOnDiskBytes }
    val isWatched: Boolean get() = watchedCount == downloads.size
}

/** Everything here stays after watching: the whole show, the film, or each episode by itself. */
internal fun SmartDownloadSettings.isLocked(title: DownloadedTitle): Boolean =
    (title.isShow && isShowLocked(title.item.id)) || title.downloads.all { isLocked(it) }

/** Locks the film, or the show with the episodes still to come. Unlocking frees single episodes as well. */
internal fun SmartDownloadSettings.lock(title: DownloadedTitle, on: Boolean): SmartDownloadSettings = when {
    title.isShow && on -> lockShow(title.item.id, true)
    else -> title.downloads.fold(if (title.isShow) lockShow(title.item.id, false) else this) { settings, item -> settings.lock(item, on) }
}

/** What a download doesn't store itself, from the library or the show's details page. */
internal data class DownloadedTitleInfo(val releaseInfo: String? = null, val genres: List<String> = emptyList())

internal fun downloadedTitles(
    downloads: List<DownloadItem>,
    info: Map<String, DownloadedTitleInfo>,
    isWatched: (DownloadItem) -> Boolean,
): List<DownloadedTitle> = downloads.downloadedEntries().map { entry ->
    val items = when (entry) {
        is DownloadedEntry.Movie -> listOf(entry.item)
        is DownloadedEntry.Show -> entry.episodes
    }
    val cover = items.first()
    val isShow = entry is DownloadedEntry.Show
    val known = info[cover.parentMetaId]
    DownloadedTitle(
        item = LibraryItem(
            id = cover.parentMetaId,
            type = if (isShow) "series" else "movie",
            name = cover.title,
            poster = cover.poster ?: items.firstNotNullOfOrNull { it.poster } ?: cover.background,
            banner = cover.background,
            logo = cover.logo,
            releaseInfo = known?.releaseInfo,
            genres = known?.genres.orEmpty(),
            savedAtEpochMs = entry.addedAtEpochMs,
        ),
        downloads = items,
        isShow = isShow,
        watchedCount = items.count(isWatched),
    )
}

internal class LibraryDownloadedState(
    val titles: Map<String, DownloadedTitle>,
    val smart: SmartDownloadSettings,
    val projection: LibraryVerticalProjection,
    val sortOption: LibrarySortOption,
    val watchedFilter: LibraryWatchedFilter,
    val onTypeSelected: (String?) -> Unit,
    val onGenreSelected: (String?) -> Unit,
    val onYearSelected: (String?) -> Unit,
    val onWatchedFilterSelected: (LibraryWatchedFilter) -> Unit,
    val onSortSelected: (LibrarySortOption) -> Unit,
)

@Composable
internal fun rememberLibraryDownloadedState(library: List<LibrarySection>): LibraryDownloadedState {
    val downloads by remember {
        DownloadsRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
        DownloadsRepository.shownState
    }.collectAsStateWithLifecycle()
    val smart by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    var fetched by remember { mutableStateOf<Map<String, DownloadedTitleInfo>>(emptyMap()) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var year by rememberSaveable { mutableStateOf<String?>(null) }
    var watchedName by rememberSaveable { mutableStateOf(LibraryWatchedFilter.ALL.name) }
    var sortName by rememberSaveable { mutableStateOf(LibrarySortOption.ADDED_DESC.name) }
    val watchedFilter = LibraryWatchedFilter.entries.firstOrNull { it.name == watchedName } ?: LibraryWatchedFilter.ALL
    val sort = LibrarySortOption.entries.firstOrNull { it.name == sortName } ?: LibrarySortOption.ADDED_DESC

    val saved = remember(library) {
        library.flatMap { it.items }.associate { it.id to DownloadedTitleInfo(it.releaseInfo, it.genres) }
    }
    val done = remember(downloads) { downloads.completedItems.filterNot { it.isFile } }
    val wanted = remember(done) { done.map { it.parentMetaType to it.parentMetaId }.distinct() }
    // The library knows the year and genres of most titles; the rest come from their details.
    // Offline they're simply missing, and the filters that need them aren't shown.
    LaunchedEffect(wanted, saved) {
        for ((metaType, id) in wanted) {
            if (id in fetched || saved[id]?.let { it.releaseInfo != null && it.genres.isNotEmpty() } == true) continue
            val meta = try {
                MetaDetailsRepository.fetch(metaType, id)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            } ?: continue
            fetched = fetched + (id to DownloadedTitleInfo(meta.releaseInfo, meta.genres))
        }
    }
    val titles = remember(done, saved, fetched, progress, watched.watchedKeys) {
        downloadedTitles(done, saved + fetched) { it.watchStatus(progress).isWatched }
            .associateBy { libraryDisplayItemKey(it.item) }
    }
    val projection = remember(titles, type, genre, year, watchedFilter, sort) {
        buildLibraryVerticalProjection(
            sections = listOf(LibrarySection(DOWNLOADED_SECTION, "", titles.values.map { it.item })),
            sourceMode = LibrarySourceMode.LOCAL,
            selectedSectionKey = DOWNLOADED_SECTION,
            selectedType = type,
            sortOption = sort,
            selectedGenre = genre,
            selectedYear = year,
            watchedFilter = watchedFilter,
            isWatched = { titles[libraryDisplayItemKey(it)]?.isWatched == true },
        )
    }
    return LibraryDownloadedState(
        titles = titles,
        smart = smart,
        projection = projection,
        sortOption = sort,
        watchedFilter = watchedFilter,
        onTypeSelected = { type = it },
        onGenreSelected = { genre = it },
        onYearSelected = { year = it },
        onWatchedFilterSelected = { watchedName = it.name },
        onSortSelected = { sortName = it.name },
    )
}

internal fun LazyListScope.libraryDownloadedContent(
    state: LibraryDownloadedState,
    columns: Int,
    onPlay: ((DownloadItem) -> Unit)?,
    onOpenShow: ((showId: String, title: String) -> Unit)?,
    onHold: (DownloadedTitle) -> Unit,
) {
    if (state.titles.isEmpty()) {
        item(key = "library-downloaded-empty") {
            HomeEmptyStateCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                title = stringResource(Res.string.library_downloaded_empty_title),
                message = stringResource(Res.string.library_downloaded_empty_message),
            )
        }
        return
    }
    item(key = "library-downloaded-controls") {
        LibrarySavedControls(
            layoutMode = LibraryLayoutMode.VERTICAL,
            sourceMode = LibrarySourceMode.LOCAL,
            sortOption = state.sortOption,
            verticalProjection = state.projection,
            watchedFilter = state.watchedFilter,
            onSectionSelected = {},
            onTypeSelected = state.onTypeSelected,
            onGenreSelected = state.onGenreSelected,
            onYearSelected = state.onYearSelected,
            onWatchedFilterSelected = state.onWatchedFilterSelected,
            onSortSelected = state.onSortSelected,
            showLists = false,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    items(
        items = state.projection.entries.mapNotNull { state.titles[libraryDisplayItemKey(it.item)] }.chunked(columns),
        key = { row -> "library-downloaded:" + libraryDisplayItemKey(row.first().item) },
    ) { row ->
        val byKey = row.associateBy { it.item.type to it.item.id }
        CompositionLocalProvider(LocalLibraryMembershipLookup provides LibraryMembershipLookup.NONE) {
            val ticket = LocalTicketLook.current
            PosterGridRow(
                // On a ticket the year makes room for what is on the stub.
                items = row.map { title -> title.item.toMetaPreview().let { if (ticket) it.copy(releaseInfo = null) else it } },
                columns = columns,
                modifier = Modifier.padding(horizontal = 16.dp),
                isWatched = { byKey[it.type to it.id]?.isWatched == true },
                isLocked = { preview -> byKey[preview.type to preview.id]?.let { state.smart.isLocked(it) } == true },
                stub = if (!ticket) null else ({ preview ->
                    byKey[preview.type to preview.id]?.let { title ->
                        val what = if (title.isShow) stringResource(Res.string.ticket_ep_count, title.downloads.size) else stringResource(Res.string.media_movie)
                        what to formatBytes(title.sizeBytes)
                    }
                }),
                secondaryDetail = { preview -> byKey[preview.type to preview.id]?.let { downloadedDetail(it, state.smart) } },
                onPosterClick = { preview ->
                    byKey[preview.type to preview.id]?.let { title ->
                        if (title.isShow) onOpenShow?.invoke(title.item.id, title.item.name)
                        else onPlay?.invoke(title.downloads.first())
                    }
                },
                onPosterLongClick = { preview -> byKey[preview.type to preview.id]?.let(onHold) },
            )
        }
    }
}

/** What can be done with a film or show in Library › Downloaded, after holding its poster. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadedTitleSheet(title: DownloadedTitle, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val smart by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    val locked = smart.isLocked(title)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit = {}) {
        then()
        scope.launch { dismissNuvioBottomSheet(sheetState = sheetState, onDismiss = onDismiss) }
    }
    NuvioModalBottomSheet(onDismissRequest = { close() }, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = nuvioSafeBottomPadding(16.dp))) {
            Text(
                title.item.name,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.nuvio.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            NuvioBottomSheetDivider()
            NuvioBottomSheetActionRow(
                icon = if (locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                title = stringResource(
                    when {
                        locked && title.isShow -> Res.string.downloads_unlock_show
                        locked -> Res.string.downloads_unlock
                        title.isShow -> Res.string.library_downloaded_lock_show
                        else -> Res.string.downloads_lock
                    },
                ),
                onClick = { close { DownloadsRepository.updateSmartSettings { it.lock(title, !locked) } } },
            )
            NuvioBottomSheetActionRow(
                icon = Icons.Rounded.DeleteOutline,
                title = stringResource(Res.string.action_delete),
                onClick = { close(onDelete) },
            )
        }
    }
}

/** Asks before removing the film, or every downloaded episode of the show, from the phone. */
@Composable
internal fun DeleteDownloadedTitleDialog(title: DownloadedTitle, onDismiss: () -> Unit) {
    val reconnectMessage = stringResource(Res.string.library_downloaded_delete_failed)
    val smart by DownloadsRepository.smartSettings.collectAsStateWithLifecycle()
    val lockedNote = if (title.downloads.any { smart.isLocked(it) }) " " + stringResource(Res.string.library_downloaded_delete_locked) else ""
    NuvioStatusModal(
        title = if (title.isShow) stringResource(Res.string.library_downloaded_delete_all_title) else stringResource(Res.string.library_downloaded_delete_title),
        message = if (title.isShow) {
            pluralStringResource(Res.plurals.library_downloaded_delete_all_message, title.downloads.size, title.downloads.size, title.item.name, formatBytes(title.sizeBytes))
        } else {
            stringResource(Res.string.library_downloaded_delete_message, title.item.name, formatBytes(title.sizeBytes))
        } + lockedNote,
        isVisible = true,
        destructive = true,
        confirmText = stringResource(Res.string.action_delete),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            val failed = title.downloads.count { !DownloadsRepository.cancelDownload(it.id) }
            if (failed > 0) NuvioToastController.show(reconnectMessage)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}

/** "4 episodes · 2 watched · 3.1 GB". */
@Composable
private fun downloadedDetail(title: DownloadedTitle, smart: SmartDownloadSettings): String = listOfNotNull(
    if (title.isShow && !LocalTicketLook.current) pluralStringResource(Res.plurals.downloads_episodes, title.downloads.size, title.downloads.size) else null,
    if (title.isShow && title.watchedCount in 1 until title.downloads.size) {
        stringResource(Res.string.downloads_watched_count, title.watchedCount)
    } else {
        null
    },
    // Only some of them; with all of them locked the poster has the icon.
    title.downloads.count { smart.isLocked(it) }.takeIf { it in 1 until title.downloads.size }
        ?.let { stringResource(Res.string.library_downloaded_locked_count, it) },
    title.sizeBytes.takeIf { it > 0L && !LocalTicketLook.current }?.let(::formatBytes),
).joinToString(" · ")

private const val DOWNLOADED_SECTION = "downloaded"
