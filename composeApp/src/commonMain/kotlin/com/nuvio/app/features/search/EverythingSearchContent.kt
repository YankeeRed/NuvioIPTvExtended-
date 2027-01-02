package com.nuvio.app.features.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.SlantedTabs
import com.nuvio.app.core.ui.TicketChip
import com.nuvio.app.core.ui.TicketShelfHeader
import com.nuvio.app.core.ui.withDuplicateSafeLazyKeys
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryPlaybackResult
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.CloudLibraryUiState
import com.nuvio.app.features.downloads.DownloadEnqueueResult
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadRow
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.FileIcon
import com.nuvio.app.features.downloads.episodeLabel
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.HomeCatalogRowSection
import com.nuvio.app.features.home.components.HomeSkeletonRow
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.livetv.model.LiveTvSettings
import com.nuvio.app.features.livetv.ui.liveTvSearchSections
import com.nuvio.app.features.p2p.P2pVpnCover
import com.nuvio.app.features.p2p.fileVpnCover
import com.nuvio.app.features.settings.TorrentSearchDialog
import com.nuvio.app.features.settings.text
import com.nuvio.app.features.torrentsearch.TorrentHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.action_play
import nuvio.composeapp.generated.resources.everything_all_kinds
import nuvio.composeapp.generated.resources.everything_all_sources
import nuvio.composeapp.generated.resources.everything_archive_in
import nuvio.composeapp.generated.resources.everything_archive_offline
import nuvio.composeapp.generated.resources.everything_cloud_missing
import nuvio.composeapp.generated.resources.everything_cloud_problem
import nuvio.composeapp.generated.resources.everything_download
import nuvio.composeapp.generated.resources.everything_download_failed
import nuvio.composeapp.generated.resources.everything_download_message
import nuvio.composeapp.generated.resources.everything_download_started
import nuvio.composeapp.generated.resources.everything_downloaded
import nuvio.composeapp.generated.resources.everything_downloading
import nuvio.composeapp.generated.resources.everything_files_in
import nuvio.composeapp.generated.resources.everything_hint
import nuvio.composeapp.generated.resources.everything_kind_books
import nuvio.composeapp.generated.resources.everything_kind_games
import nuvio.composeapp.generated.resources.everything_kind_music
import nuvio.composeapp.generated.resources.everything_kind_other
import nuvio.composeapp.generated.resources.everything_kind_video
import nuvio.composeapp.generated.resources.everything_nothing
import nuvio.composeapp.generated.resources.everything_scope
import nuvio.composeapp.generated.resources.everything_scope_titles
import nuvio.composeapp.generated.resources.everything_show_more
import nuvio.composeapp.generated.resources.everything_source_downloads
import nuvio.composeapp.generated.resources.everything_source_library
import nuvio.composeapp.generated.resources.everything_source_live
import nuvio.composeapp.generated.resources.everything_torrents_in
import nuvio.composeapp.generated.resources.everything_vpn_covers
import nuvio.composeapp.generated.resources.everything_vpn_off
import nuvio.composeapp.generated.resources.everything_vpn_replaces
import nuvio.composeapp.generated.resources.magnet_copied
import nuvio.composeapp.generated.resources.magnet_copy
import nuvio.composeapp.generated.resources.ticket_on_phone
import nuvio.composeapp.generated.resources.ticket_saved
import nuvio.composeapp.generated.resources.torrent_search_add
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val FILES_PER_PAGE = 40
private const val LIVE = "live"
private const val LIBRARY = "library"
private const val DOWNLOADS = "downloads"

/** The hits outside the add-ons; those come from [SearchRepository]. */
internal data class LocalHits(
    val query: String = "",
    val files: List<CloudFileHit> = emptyList(),
    val library: List<MetaPreview> = emptyList(),
    val downloads: List<DownloadItem> = emptyList(),
)

@Stable
internal class EverythingSearchState(
    val query: String,
    val sections: List<HomeCatalogSection>,
    val cloud: CloudLibraryUiState,
    private val local: LocalHits,
    val torrents: TorrentResults,
    val downloading: Map<String, DownloadItem>,
    val kind: EverythingKind?,
    private val chosenSource: String?,
    val shown: Int,
    val onKind: (EverythingKind?) -> Unit,
    val onSource: (String?) -> Unit,
    val onShowMore: () -> Unit,
    val archive: ArchiveResults = ArchiveResults(),
) {
    val searching: Boolean get() = local.query != query

    /** Key and name (null for the app's own places) of everything that can be filtered by. */
    val sources: List<Pair<String, String?>> = buildList {
        sections.map { it.addonName }.distinct().forEach { add("addon:$it" to it) }
        cloud.providers.forEach { add("cloud:${it.providerId}" to it.providerName) }
        torrents.sources.forEach { add("torrent:${it.id}" to it.label) }
        add(InternetArchiveFiles.PROVIDER to InternetArchiveFiles.NAME)
        add(LIVE to null)
        add(LIBRARY to null)
        add(DOWNLOADS to null)
    }

    /** An add-on that has nothing for the next search doesn't leave a filter behind that can't be seen. */
    val source: String? = chosenSource?.takeIf { chosen -> sources.any { it.first == chosen } }

    private fun shows(from: String, what: EverythingKind) = (source == null || source == from) && (kind == null || kind == what)

    val addonSections get() = sections.filter { shows("addon:${it.addonName}", EverythingSearch.kindOfCatalog(it.target.contentType)) }
    val files get() = local.files.filter { shows("cloud:${it.item.providerId}", it.kind) }
    /** The torrent searches that the chosen source leaves. */
    val torrentSources get() = torrents.sources.filter { source == null || source == "torrent:${it.id}" }
    val torrentHits: List<TorrentHit> by lazy {
        torrents.shown(torrentSources.map { it.id }).filter { kind == null || it.kind == kind }
    }
    val showsArchive get() = source == null || source == InternetArchiveFiles.PROVIDER
    val archiveFinds get() = archive.finds.filter { shows(InternetArchiveFiles.PROVIDER, it.kind) }
    val library get() = local.library.takeIf { shows(LIBRARY, EverythingKind.Video) }.orEmpty()
    val downloads get() = local.downloads.filter { item ->
        shows(DOWNLOADS, if (item.isFile) EverythingSearch.kindOfFile(CloudLibraryFile(item.id, item.title, playable = false), "") else EverythingKind.Video)
    }
    val showsLiveTv get() = shows(LIVE, EverythingKind.Video)
    val showsCloud get() = source == null || source.startsWith("cloud:")
}

@Composable
internal fun rememberEverythingSearchState(query: String, sections: List<HomeCatalogSection>): EverythingSearchState {
    LaunchedEffect(Unit) {
        LibraryRepository.ensureLoaded()
        DownloadsRepository.ensureLoaded()
        // Files added to the cloud since it was last read belong in the results too.
        if (CloudLibraryRepository.uiState.value.let { it.isLoaded && !it.isRefreshing }) CloudLibraryRepository.refresh()
        else CloudLibraryRepository.ensureLoaded()
    }
    val cloud by CloudLibraryRepository.uiState.collectAsStateWithLifecycle()
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    val downloads by DownloadsRepository.shownState.collectAsStateWithLifecycle()
    // Progress changes every second; which downloads there are doesn't.
    val downloadIds = downloads.items.map { it.id }
    val torrents = rememberTorrentResults(query)
    val archive = rememberArchiveResults(query)
    var kind by rememberSaveable { mutableStateOf<EverythingKind?>(null) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by rememberSaveable(query, kind, source) { mutableStateOf(FILES_PER_PAGE) }
    val hits by produceState(LocalHits(), query, cloud.providers, library.items, library.sections, downloadIds) {
        if (query.isEmpty()) {
            value = LocalHits()
            return@produceState
        }
        delay(250)
        value = withContext(Dispatchers.Default) {
            LocalHits(
                query = query,
                files = EverythingSearch.cloudFiles(cloud.items, query),
                library = (library.items + library.sections.flatMap { it.items }).distinctBy { it.type to it.id }
                    .filter { EverythingSearch.matches(query, it.name) }.map { it.toMetaPreview() },
                downloads = downloads.items.filter {
                    it.status == DownloadStatus.Completed && EverythingSearch.matches(query, it.title, it.episodeTitle)
                },
            )
        }
    }
    return EverythingSearchState(
        query = query,
        sections = sections,
        cloud = cloud,
        local = hits,
        torrents = torrents,
        downloading = remember(downloads) { downloads.items.filter { it.isFile }.associateBy { it.parentMetaId } },
        kind = kind,
        chosenSource = source,
        shown = shown,
        onKind = { kind = it },
        onSource = { source = it },
        onShowMore = { shown += FILES_PER_PAGE },
        archive = archive,
    )
}

/** Above the results: the usual search for titles, or everything. */
@Composable
internal fun SearchScopeChips(everything: Boolean, onChange: (Boolean) -> Unit) {
    if (LocalTicketLook.current) return TicketScope(everything, onChange)
    ChipRow {
        Choice(stringResource(Res.string.everything_scope_titles), !everything) { onChange(false) }
        Choice(stringResource(Res.string.everything_scope), everything) { onChange(true) }
    }
}

@Composable
internal fun EverythingFilterChips(state: EverythingSearchState) {
    if (LocalTicketLook.current) EverythingKindTabs(state)
    else ChipRow {
        Choice(stringResource(Res.string.everything_all_kinds), state.kind == null) { state.onKind(null) }
        EverythingKind.entries.forEach { kind ->
            Choice(stringResource(kind.label), state.kind == kind) { state.onKind(kind) }
        }
    }
    if (state.query.isNotEmpty()) ChipRow {
        Choice(stringResource(Res.string.everything_all_sources), state.source == null) { state.onSource(null) }
        state.sources.forEach { (key, name) ->
            val label = name ?: stringResource(
                when (key) {
                    LIVE -> Res.string.everything_source_live
                    LIBRARY -> Res.string.everything_source_library
                    else -> Res.string.everything_source_downloads
                },
            )
            Choice(label, state.source == key) { state.onSource(key) }
        }
    }
}

/** Which kind of files, as the switch of the ticket look. */
@Composable
internal fun EverythingKindTabs(state: EverythingSearchState, onKind: (EverythingKind?) -> Unit = state.onKind) =
    SlantedTabs(listOf<EverythingKind?>(null) + EverythingKind.entries, state.kind, onKind, Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp)) { kind ->
        stringResource(kind?.label ?: Res.string.everything_all_kinds)
    }

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    if (LocalTicketLook.current) TicketChip(label, selected, onClick = onClick)
    else FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) })
}

@Composable
internal fun EverythingHint(modifier: Modifier = Modifier) = Note(stringResource(Res.string.everything_hint), modifier)

internal fun LazyListScope.everythingSections(
    state: EverythingSearchState,
    liveTvSettings: LiveTvSettings,
    loading: Boolean,
    horizontalPadding: Dp,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    onCloudFilePlay: ((CloudLibraryItem, CloudLibraryFile) -> Unit)?,
    onDownloadPlay: ((DownloadItem) -> Unit)?,
    onDownloadsClick: () -> Unit,
    ticket: Boolean = false,
) {
    val files = state.files
    val library = state.library
    val downloads = state.downloads
    val sections = state.addonSections
    val rowPadding = Modifier.padding(horizontal = horizontalPadding, vertical = if (ticket) 0.dp else 6.dp)

    if (downloads.isNotEmpty()) {
        header("downloads", Res.string.everything_source_downloads, horizontalPadding)
        items(downloads, key = { "everything_download:${it.id}" }) { item ->
            Box(rowPadding) {
                FoundRow(
                    icon = if (item.isFile) Icons.AutoMirrored.Rounded.InsertDriveFile else Icons.Rounded.Movie,
                    title = item.title,
                    about = listOfNotNull(item.episodeLabel(), item.totalBytes?.let(::formatBytes)).joinToString(" · "),
                    number = stringResource(Res.string.ticket_saved),
                    unit = stringResource(Res.string.ticket_on_phone),
                    onClick = { onDownloadPlay?.invoke(item) },
                )
            }
        }
    }
    if (library.isNotEmpty()) item(key = "everything_library") {
        HomeCatalogRowSection(
            section = HomeCatalogSection(
                key = "everything_library",
                title = stringResource(Res.string.everything_source_library),
                subtitle = "",
                addonName = "",
                target = CatalogTarget.Library(contentType = "", sectionType = ""),
                items = library,
            ),
            modifier = Modifier.padding(bottom = 12.dp),
            watchedKeys = watchedKeys,
            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
        )
    }
    EverythingKind.entries.forEach { kind ->
        val ofKind = files.filter { it.kind == kind }
        if (ofKind.isEmpty()) return@forEach
        item(key = "everything_files_header:${kind.name}") {
            Header(stringResource(Res.string.everything_files_in, stringResource(kind.label), ofKind.size), horizontalPadding)
        }
        items(ofKind.take(state.shown), key = { it.key }) { hit ->
            Box(rowPadding) {
                CloudFileRow(hit, state.downloading[hit.key], onCloudFilePlay, onDownloadPlay, onDownloadsClick)
            }
        }
        if (ofKind.size > state.shown) item(key = "everything_more:${kind.name}") {
            TextButton(onClick = state.onShowMore, modifier = Modifier.padding(horizontal = horizontalPadding)) {
                Text(stringResource(Res.string.everything_show_more, ofKind.size - state.shown))
            }
        }
    }
    EverythingKind.entries.forEach { kind ->
        val ofKind = state.torrentHits.filter { it.kind == kind }
        if (ofKind.isEmpty()) return@forEach
        item(key = "everything_torrents_header:${kind.name}") {
            Header(stringResource(Res.string.everything_torrents_in, stringResource(kind.label), ofKind.size), horizontalPadding)
        }
        items(ofKind.take(state.shown), key = { "everything_torrent:${it.key}" }) { hit ->
            Box(rowPadding) { TorrentHitRow(hit) }
        }
        if (ofKind.size > state.shown) item(key = "everything_more_torrents:${kind.name}") {
            TextButton(onClick = state.onShowMore, modifier = Modifier.padding(horizontal = horizontalPadding)) {
                Text(stringResource(Res.string.everything_show_more, ofKind.size - state.shown))
            }
        }
    }
    EverythingKind.entries.forEach { kind ->
        val ofKind = state.archiveFinds.filter { it.kind == kind }
        if (ofKind.isEmpty()) return@forEach
        item(key = "everything_archive_header:${kind.name}") {
            Header(stringResource(Res.string.everything_archive_in, stringResource(kind.label), ofKind.size), horizontalPadding)
        }
        // A few of each kind: more when this source or this kind is picked.
        val few = if (state.source == null && state.kind == null) state.shown / 5 else state.shown
        items(ofKind.take(few), key = { "everything_archive:${it.id}" }) { find ->
            Box(rowPadding) { ArchiveFindRow(find, state.downloading, onCloudFilePlay, onDownloadPlay, onDownloadsClick) }
        }
        if (ofKind.size > few) item(key = "everything_more_archive:${kind.name}") {
            TextButton(onClick = state.onShowMore, modifier = Modifier.padding(horizontal = horizontalPadding)) {
                Text(stringResource(Res.string.everything_show_more, ofKind.size - few))
            }
        }
    }
    if (state.showsArchive && state.archive.failed) item(key = "everything_archive_problem") {
        Note(stringResource(Res.string.everything_archive_offline), Modifier.padding(horizontal = horizontalPadding))
    }
    items(state.torrentSources.filter { it.id in state.torrents.problems }, key = { "everything_torrent_problem:${it.id}" }) {
        Note(
            stringResource(Res.string.everything_cloud_problem, it.label, stringResource(state.torrents.problems.getValue(it.id).text)),
            Modifier.padding(horizontal = horizontalPadding),
        )
    }
    if (state.torrents.sources.isEmpty()) item(key = "everything_torrents_add") {
        var adding by remember { mutableStateOf(false) }
        TextButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = horizontalPadding)) {
            Text(stringResource(Res.string.torrent_search_add))
        }
        if (adding) TorrentSearchDialog(null) { adding = false }
    }
    if (state.showsCloud) {
        val cloud = state.cloud
        if (cloud.isLoaded && !cloud.isRefreshing && !cloud.hasConnectedProvider) {
            item(key = "everything_cloud_missing") {
                Note(stringResource(Res.string.everything_cloud_missing), Modifier.padding(horizontal = horizontalPadding))
            }
        }
        items(cloud.providers.filter { it.errorMessage != null }, key = { "everything_cloud_problem:${it.providerId}" }) {
            Note(
                stringResource(Res.string.everything_cloud_problem, it.providerName, it.errorMessage.orEmpty().take(160)),
                Modifier.padding(horizontal = horizontalPadding),
            )
        }
    }
    if (state.showsLiveTv) {
        liveTvSearchSections(state.query, liveTvSettings, beforeCatalog = true)
        liveTvSearchSections(state.query, liveTvSettings, beforeCatalog = false)
    }
    items(sections.withDuplicateSafeLazyKeys { it.key }, key = { it.lazyKey }) { keyed ->
        SearchCatalogRow(
            section = keyed.value.copy(title = keyed.value.title + " · " + keyed.value.addonName),
            modifier = Modifier.padding(bottom = 12.dp),
            watchedKeys = watchedKeys,
            fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
        )
    }
    if (loading || state.searching || state.torrentSources.any { it.id in state.torrents.waiting } || (state.showsCloud && state.cloud.isRefreshing) || (state.showsArchive && state.archive.waiting)) {
        item(key = "everything_loading") { HomeSkeletonRow(horizontalPadding = horizontalPadding) }
    } else if (state.torrentHits.isEmpty() && state.archiveFinds.isEmpty() && sections.isEmpty() && files.isEmpty() && library.isEmpty() && downloads.isEmpty()) {
        item(key = "everything_nothing") {
            Note(stringResource(Res.string.everything_nothing), Modifier.padding(horizontal = horizontalPadding))
        }
    }
}

private fun LazyListScope.header(key: String, title: StringResource, horizontalPadding: Dp) {
    item(key = "everything_header:$key") { Header(stringResource(title), horizontalPadding) }
}

@Composable
private fun Header(text: String, horizontalPadding: Dp) {
    if (LocalTicketLook.current) return TicketShelfHeader(text, Modifier.padding(horizontal = horizontalPadding))
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = 8.dp),
    )
}

/** Something a search found, as a ticket in the ticket look: [number] and [unit] are on its stub, [about] says the rest. */
@Composable
internal fun FoundRow(
    icon: ImageVector,
    title: String,
    /** Under the name without the ticket look, where nothing else has the size or the seeds. */
    about: String,
    number: String,
    unit: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    ticketAbout: String = about,
    bright: Boolean = false,
) {
    if (LocalTicketLook.current) FileTicket(icon, title, ticketAbout, number, unit, bright, onClick, onLongClick)
    else DownloadRow(artwork = { FileIcon(icon) }, title = title, subtitle = about, onClick = onClick, onLongClick = onLongClick)
}

/** A video plays. Anything else is downloaded once and then opens in another app. */
@Composable
internal fun CloudFileRow(
    hit: CloudFileHit,
    download: DownloadItem?,
    onCloudFilePlay: ((CloudLibraryItem, CloudLibraryFile) -> Unit)?,
    onDownloadPlay: ((DownloadItem) -> Unit)?,
    onDownloadsClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val magnet = hit.item.magnetLink
    // A video from the Internet Archive plays, or is kept: nothing is paid for, so nobody has it in a cloud.
    val choose = hit.file.playable && InternetArchiveFiles.isFrom(hit.item)
    var asking by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    val cover by produceState<P2pVpnCover?>(null, asking) {
        value = if (asking && !hit.file.playable) withContext(Dispatchers.Default) { fileVpnCover() } else null
    }
    val coverText = when (cover) {
        null -> null
        P2pVpnCover.OFF -> Res.string.everything_vpn_off
        P2pVpnCover.REPLACES_OTHER_VPN -> Res.string.everything_vpn_replaces
        else -> Res.string.everything_vpn_covers
    }?.let { stringResource(it) }
    val state = when (download?.status) {
        null -> null
        DownloadStatus.Completed -> stringResource(Res.string.everything_downloaded)
        else -> stringResource(Res.string.everything_downloading)
    }
    val saved = download?.status == DownloadStatus.Completed
    val size = hit.file.sizeBytes?.let(::formatBytes)
    FoundRow(
        icon = hit.kind.icon,
        title = hit.file.name,
        number = if (saved) stringResource(Res.string.ticket_saved) else size ?: hit.item.providerName,
        unit = when {
            saved -> stringResource(Res.string.ticket_on_phone)
            hit.file.playable -> stringResource(Res.string.action_play)
            else -> state ?: stringResource(Res.string.everything_download)
        },
        bright = !saved,
        ticketAbout = listOfNotNull(
            size.takeIf { saved },
            hit.item.providerName,
            hit.item.name.takeIf { it != hit.file.name },
        ).joinToString(" · "),
        about = listOfNotNull(
            state,
            size,
            hit.item.providerName,
            hit.item.name.takeIf { it != hit.file.name },
        ).joinToString(" · "),
        onClick = {
            when {
                choose && download?.status != DownloadStatus.Completed -> asking = true
                hit.file.playable && !choose -> onCloudFilePlay?.invoke(hit.item, hit.file)
                download?.status == DownloadStatus.Completed -> onDownloadPlay?.invoke(download)
                download != null && download.status != DownloadStatus.Failed -> onDownloadsClick()
                else -> asking = true
            }
        },
        onLongClick = if (magnet != null) { { asking = true } } else null,
    )
    if (!asking) return
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(Res.string.magnet_copied)
    DialogSurface(
        onDismissRequest = { asking = false },
        title = hit.file.name,
        message = if (choose) listOfNotNull(size, hit.item.providerName).joinToString(" · ") else if (hit.file.playable) null else stringResource(
            Res.string.everything_download_message,
            hit.file.sizeBytes?.let(::formatBytes) ?: hit.item.providerName,
        ) + coverText?.let { "\n\n$it" }.orEmpty(),
    ) {
        DialogButtons {
            DialogButton(text = stringResource(Res.string.action_cancel), onClick = { asking = false })
            if (magnet != null) DialogButton(
                text = stringResource(Res.string.magnet_copy),
                onClick = {
                    clipboard.setText(AnnotatedString(magnet))
                    NuvioToastController.show(copied)
                    asking = false
                },
            )
            if (choose) DialogButton(
                text = stringResource(Res.string.action_play),
                onClick = { asking = false; onCloudFilePlay?.invoke(hit.item, hit.file) },
            )
            if (!hit.file.playable || (choose && (download == null || download.status == DownloadStatus.Failed))) DialogButton(
                text = stringResource(Res.string.everything_download),
                style = DialogButtonStyle.Primary,
                enabled = !preparing,
                loading = preparing,
                onClick = {
                    preparing = true
                    scope.launch {
                        val link = CloudLibraryRepository.resolveDownload(hit.item, hit.file)
                        val message = if (link is CloudLibraryPlaybackResult.Success) {
                            val result = DownloadsRepository.enqueueFile(
                                key = hit.key,
                                name = hit.file.name,
                                url = link.url,
                                providerName = hit.item.providerName,
                                providerId = "cloud:${hit.item.providerId}",
                            )
                            if (result == DownloadEnqueueResult.Started || result == DownloadEnqueueResult.Replaced) {
                                getString(Res.string.everything_download_started)
                            } else {
                                result.toastMessage()
                            }
                        } else {
                            getString(Res.string.everything_download_failed)
                        }
                        NuvioToastController.show(message)
                        preparing = false
                        asking = false
                    }
                },
            )
        }
    }
}

internal val EverythingKind.icon: ImageVector
    get() = when (this) {
        EverythingKind.Video -> Icons.Rounded.Movie
        EverythingKind.Books -> Icons.AutoMirrored.Rounded.MenuBook
        EverythingKind.Games -> Icons.Rounded.SportsEsports
        EverythingKind.Music -> Icons.Rounded.MusicNote
        EverythingKind.Other -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }

internal val EverythingKind.label: StringResource
    get() = when (this) {
        EverythingKind.Video -> Res.string.everything_kind_video
        EverythingKind.Books -> Res.string.everything_kind_books
        EverythingKind.Games -> Res.string.everything_kind_games
        EverythingKind.Music -> Res.string.everything_kind_music
        EverythingKind.Other -> Res.string.everything_kind_other
    }
