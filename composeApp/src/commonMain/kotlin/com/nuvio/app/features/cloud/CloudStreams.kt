package com.nuvio.app.features.cloud

import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridResolveResult
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.livetv.ondemand.OnDemandStreams
import com.nuvio.app.features.livetv.record.LiveTvRecorder
import com.nuvio.app.features.servers.ServerStreamSource
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.releaseResolution
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.cloud_source_group
import org.jetbrains.compose.resources.getString

/** The movie or episode sources are looked for. */
internal data class CloudWanted(
    /** Every id it is known by. */
    val ids: Set<String>,
    val name: String,
    val year: Int?,
    val isMovie: Boolean,
    val season: Int? = null,
    val episode: Int? = null,
)

/**
 * Lists the files of a movie or episode that are already in your cloud (TorBox, Premiumize) next to
 * your addons' sources, so the same show isn't added a second time. The link is asked for when one
 * is picked, by the same steps as any other debrid source.
 */
internal object CloudStreams {
    const val GROUP_ID = "cloud-files"
    private const val GROUP_NAME = "☁️ Your cloud"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun mayServe(type: String): Boolean {
        if (kindOf(type) == null || !CloudSourceSettings.state.value.inSources) return false
        DebridSettingsRepository.ensureLoaded()
        return DebridSettingsRepository.snapshot().canUseCloudLibrary
    }

    /** Torrents TorBox just finished: the list of the cloud may not have them yet. */
    @Volatile private var arrived: List<CloudLibraryItem> = emptyList()

    fun know(item: CloudLibraryItem) {
        arrived = (listOf(item) + arrived.filterNot { it.stableKey == item.stableKey }).take(20)
    }

    private fun kindOf(type: String): Boolean? = when {
        type.equals("movie", true) -> true
        type.equals("series", true) || type.equals("tv", true) -> false
        else -> null
    }

    fun sources(type: String, videoId: String, parentMetaId: String?, season: Int?, episode: Int?): List<ServerStreamSource> {
        if (!mayServe(type)) return emptyList()
        if (kindOf(type) == false && (season == null || episode == null)) return emptyList()
        return listOf(
            ServerStreamSource(
                addonId = GROUP_ID,
                addonName = LiveTvRecorder.text(GROUP_NAME) { getString(Res.string.cloud_source_group) },
                // First in the list: what you already have, before what would have to be added.
                preferred = true,
                loader = { lookup(type, videoId, parentMetaId, season, episode) },
            ),
        )
    }

    private suspend fun lookup(type: String, videoId: String, parentMetaId: String?, season: Int?, episode: Int?): List<StreamItem> {
        val items = CloudLibraryRepository.currentItems().ifEmpty { return emptyList() }
        CloudTitles.remembered(items)
        // Titles not looked up yet are matched by name for now, and by what they are the next time.
        scope.launch { runCatching { CloudTitles.identify(items) } }
        val id = OnDemandStreams.baseId(parentMetaId, videoId)
        val meta = MetaDetailsRepository.peek(type, id) ?: try {
            MetaDetailsRepository.fetch(type, id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val isMovie = kindOf(type) == true
        val wanted = CloudWanted(
            ids = setOfNotNull(id, meta?.id, meta?.imdbId),
            name = meta?.name?.takeIf { it.isNotBlank() } ?: OnDemandStreams.titleHint(id),
            year = meta?.releaseInfo?.take(4)?.toIntOrNull(),
            isMovie = isMovie,
            season = season.takeUnless { isMovie },
            episode = episode.takeUnless { isMovie },
        )
        if (!isMovie && meta != null) CloudEpisodeFixes.learn(items.filter { it.isTitle(CloudTitles.titles.value[it.stableKey], wanted) }, meta.videos)
        val group = getString(Res.string.cloud_source_group)
        return cloudFilesFor(items, CloudTitles.titles.value, wanted).map { (item, file) -> cloudStream(item, file, group) }
    }

    /** A new link for the file [key] stands for: links run out, so one from before isn't used again. */
    suspend fun resolve(key: String): DirectDebridResolveResult {
        val (item, file) = find(CloudLibraryRepository.uiState.value.items, key)
            ?: find(arrived, key)
            ?: find(CloudLibraryRepository.currentItems(), key)
            ?: return DirectDebridResolveResult.Stale
        val fresh = if (item.providerId == DebridProviders.PREMIUMIZE_ID) file else file.copy(playbackUrl = null)
        return when (val result = CloudLibraryRepository.resolvePlayback(item, fresh)) {
            is CloudLibraryPlaybackResult.Success ->
                DirectDebridResolveResult.Success(result.url, result.filename ?: file.name, result.videoSizeBytes ?: file.sizeBytes)
            CloudLibraryPlaybackResult.MissingCredentials -> DirectDebridResolveResult.MissingApiKey
            CloudLibraryPlaybackResult.NotPlayable -> DirectDebridResolveResult.Stale
            is CloudLibraryPlaybackResult.Failed -> DirectDebridResolveResult.Error
        }
    }

    private fun find(items: List<CloudLibraryItem>, key: String): Pair<CloudLibraryItem, CloudLibraryFile>? {
        for (item in items) {
            if (!key.startsWith(item.stableKey)) continue
            item.playableFiles.firstOrNull { item.playbackVideoId(it) == key }?.let { return item to it }
        }
        return null
    }
}

internal fun cloudStream(item: CloudLibraryItem, file: CloudLibraryFile, group: String): StreamItem {
    val fileName = file.name.substringAfterLast('/')
    return StreamItem(
        name = listOfNotNull(item.providerName, releaseResolution("$fileName ${item.name}")).joinToString("\n"),
        description = listOfNotNull(
            item.name.takeIf { it.isNotBlank() && it != fileName },
            fileName,
            file.sizeBytes?.let { "💾 " + formatCloudSize(it) },
        ).joinToString("\n"),
        sourceName = item.providerName,
        addonName = group,
        addonId = CloudStreams.GROUP_ID,
        cloudFileKey = item.playbackVideoId(file),
        behaviorHints = StreamBehaviorHints(
            // The next episode carries on from the same torrent.
            bingeGroup = "cloud-files:${item.stableKey}",
            filename = fileName,
            videoSize = file.sizeBytes,
        ),
    )
}

private fun formatCloudSize(bytes: Long): String {
    val tenths = bytes * 10 / 1_073_741_824L
    return if (tenths >= 10) "${tenths / 10}.${tenths % 10} GB" else "${bytes / 1_048_576L} MB"
}

private val SAMPLE = Regex("""(?i)(?:^|[^a-z])(?:sample|trailer)(?:[^a-z]|$)""")

/** A sample or trailer next to the real file; not when [title] itself has the word in it. */
internal fun isSample(file: CloudLibraryFile, title: String): Boolean =
    SAMPLE.containsMatchIn(file.name.substringAfterLast('/')) && !SAMPLE.containsMatchIn(title)

/** The files of [wanted] in [items], the best picture first. [titles] is what each item was found to be. */
internal fun cloudFilesFor(
    items: List<CloudLibraryItem>,
    titles: Map<String, CloudTitle>,
    wanted: CloudWanted,
): List<Pair<CloudLibraryItem, CloudLibraryFile>> = items
    .filter { it.isTitle(titles[it.stableKey], wanted) }
    .flatMap { item ->
        val files = item.playableFiles.filterNot { isSample(it, wanted.name) }
        val chosen = if (wanted.isMovie) {
            // Leaves out the extras next to the film.
            val biggest = files.maxOfOrNull { it.sizeBytes ?: 0L } ?: 0L
            files.filter { (it.sizeBytes ?: 0L) * 3 >= biggest }
        } else {
            files.filter { file ->
                val (season, episode) = episodeOf(item, file)
                // "Show - 05" names no season: that is the first one, or the only one.
                episode != null && episode == wanted.episode && (season ?: 1.takeIf { !namesSeveralSeasons(item) }) == wanted.season
            }
        }
        chosen.map { item to it }
    }
    .sortedWith(
        compareByDescending<Pair<CloudLibraryItem, CloudLibraryFile>> { (item, file) ->
            releaseResolution("${file.name} ${item.name}")?.removeSuffix("p")?.toInt() ?: 0
        }.thenByDescending { (_, file) -> file.sizeBytes ?: 0L },
    )

private fun CloudLibraryItem.isTitle(title: CloudTitle?, wanted: CloudWanted): Boolean {
    if (title != null) {
        if (title.isSeries == wanted.isMovie) return false
        if (title.id in wanted.ids) return true
        // The same kind of id with another value is another title, also when the names are the same.
        if (wanted.ids.any { idKind(it) == idKind(title.id) }) return false
        val year = title.year?.take(4)?.toIntOrNull()
        return sameName(title.name, wanted.name) && (year == null || wanted.year == null || year == wanted.year)
    }
    val (name, titles) = CloudTitles.namesOf(this) ?: return false
    if (name.isSeries == wanted.isMovie || titles.none { sameName(it, wanted.name) }) return false
    return if (wanted.isMovie) {
        // Films share names (and get remade), so without a year it could be another one.
        name.year != null && wanted.year != null && name.year in wanted.year - 1..wanted.year + 1
    } else {
        // The year of a later season is fine, one before the show began isn't.
        name.year == null || wanted.year == null || name.year >= wanted.year - 1
    }
}

private fun idKind(id: String): String = if (':' in id) id.substringBefore(':').lowercase() else if (id.startsWith("tt")) "imdb" else ""

private fun sameName(one: String, other: String): Boolean = simple(one).let { it.isNotEmpty() && it == simple(other) }

private fun simple(name: String) = name.lowercase().replace("&", "and").filter(Char::isLetterOrDigit)
