package com.nuvio.app.features.cloud

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.features.livetv.model.LiveTvClock
import com.nuvio.app.features.search.TitleLookup
import com.nuvio.app.features.streams.releaseResolution
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The film or show a cloud file turned out to be. */
@Serializable
internal data class CloudTitle(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val year: String? = null,
) {
    val isSeries: Boolean get() = type != "movie"

    fun toPreview() = MetaPreview(id = id, type = type, name = name, poster = poster, releaseInfo = year)
}

/** One poster in Library › Cloud: a film or show with every cloud item of it, or a single item nothing was found for. */
internal data class CloudTitleGroup(val title: CloudTitle?, val items: List<CloudLibraryItem>) {
    val key: String get() = title?.let { "title:${it.type}:${it.id}" } ?: items.first().stableKey

    /** Every playable file, in episode order for a show. */
    val files: List<Pair<CloudLibraryItem, CloudLibraryFile>>
        get() {
            val all = items.flatMap { item -> item.playableFiles.map { item to it } }
            if (title?.isSeries != true) return all
            return all.sortedWith(
                compareBy({ (item, file) -> seasonPlace(episodeOf(item, file).first) }, { (item, file) -> episodeOf(item, file).second ?: Int.MAX_VALUE }),
            )
        }
}

/** Specials come after the seasons, and what names no season at the very end. */
internal fun seasonPlace(season: Int?): Int = when (season) {
    null -> Int.MAX_VALUE
    0 -> Int.MAX_VALUE - 1
    else -> season
}

/** Season and episode of [file]: what it was found or picked to be, or else what its name says. */
internal fun episodeOf(item: CloudLibraryItem, file: CloudLibraryFile): Pair<Int?, Int?> =
    CloudEpisodeFixes.numbers.value[item.playbackVideoId(file)]?.let { it.season to it.episode } ?: namedEpisodeOf(item, file)

/** Season and episode in the name of [file], the season from the item's own name when the file doesn't say. */
internal fun namedEpisodeOf(item: CloudLibraryItem, file: CloudLibraryFile): Pair<Int?, Int?> {
    val name = ReleaseName.parse(file.name)
    val season = name?.season ?: ReleaseName.parse(item.name)?.season?.takeUnless { namesSeveralSeasons(item) }
        ?: name?.seasonInTitle?.takeIf { number -> CloudTitles.titles.value[item.stableKey]?.let { isSeasonOf(number, it.name) } == true }
    return season to name?.episode
}

/** "Show 2 - 05" is of season 2, unless the show itself is called "Show 2". */
internal fun isSeasonOf(number: Int, title: String): Boolean = number.toString() !in TitleLookup.wordsOf(title)

private val SEVERAL_SEASONS = Regex("""(?i)\bs\d{1,2}\s*-\s*s?\d{1,2}\b|\bseasons?[ ._]*\d{1,2}\s*(?:-|to|&)\s*\d{1,2}\b""")

/** "Show S01-S03": a file in it that names no season could be of any of them. */
internal fun namesSeveralSeasons(item: CloudLibraryItem): Boolean = SEVERAL_SEASONS.containsMatchIn(item.name)

/** One episode with every copy of it in the cloud. [episode] is null for a file that doesn't say which it is. */
internal data class CloudEpisode(val season: Int?, val episode: Int?, val copies: List<Pair<CloudLibraryItem, CloudLibraryFile>>)

/** The files of a show by episode, the best picture first in each. Files that name no episode come last. */
internal fun CloudTitleGroup.episodes(): List<CloudEpisode> {
    val (known, other) = files.map { copy -> episodeOf(copy.first, copy.second) to copy }
        .partition { (number, copy) -> number.second != null && !isSample(copy.second, title?.name.orEmpty()) }
    return known
        // "Show - 05" names no season: that is the first one.
        .groupBy({ (number, copy) -> (number.first ?: 1.takeUnless { namesSeveralSeasons(copy.first) }) to number.second }, { it.second })
        .map { (number, copies) ->
            CloudEpisode(
                number.first, number.second,
                copies.sortedWith(
                    compareByDescending<Pair<CloudLibraryItem, CloudLibraryFile>> { (item, file) ->
                        releaseResolution("${file.name} ${item.name}")?.removeSuffix("p")?.toInt() ?: 0
                    }.thenByDescending { (_, file) -> file.sizeBytes ?: 0L },
                ),
            )
        }
        .sortedWith(compareBy({ seasonPlace(it.season) }, { it.episode })) +
        other.map { (_, copy) -> CloudEpisode(null, null, listOf(copy)) }
}

internal fun groupCloudItems(items: List<CloudLibraryItem>, titleOf: (CloudLibraryItem) -> CloudTitle?): List<CloudTitleGroup> {
    val groups = LinkedHashMap<String, CloudTitleGroup>()
    items.forEach { item ->
        val group = CloudTitleGroup(titleOf(item), listOf(item))
        val before = groups[group.key]
        groups[group.key] = before?.copy(items = before.items + item) ?: group
    }
    return groups.values.toList()
}

/** Finds the film or show behind each cloud item by its name, and remembers it on this device. */
internal object CloudTitles {
    @Serializable
    private data class Answer(val title: CloudTitle? = null, val askedAt: Long = 0L, val rules: Int = 0)

    private const val FILE = "cloud_titles_2.json"
    private const val ASK_AGAIN_MS = 3 * 24 * 3_600_000L
    private const val SAVE_EVERY = 12

    /** Counted up when titles are found better than before: what wasn't found until then is looked up again. */
    private const val RULES = 1
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    @Volatile private var loaded = false
    private val answers = MutableStateFlow<Map<String, Answer>>(emptyMap())
    private val _titles = MutableStateFlow<Map<String, CloudTitle>>(emptyMap())

    /** Names the usual search doesn't know, since the app was started, and how many calls wait for their turn. */
    private val hard = MutableStateFlow<Set<String>>(emptySet())
    private val waiting = MutableStateFlow(0)

    /** By [CloudLibraryItem.stableKey]. */
    val titles: StateFlow<Map<String, CloudTitle>> = _titles.asStateFlow()

    /** The name to look [item] up by: its own, or its biggest video's when that says nothing ("Downloads"). */
    private fun nameOf(item: CloudLibraryItem): ReleaseName? {
        val own = ReleaseName.parse(item.name)
        if (own != null && (own.isSeries || own.year != null)) return own
        val file = item.playableFiles.maxByOrNull { it.sizeBytes ?: 0L }?.let { ReleaseName.parse(it.name) }
        return file?.takeIf { own == null || it.isSeries || it.year != null } ?: own
    }

    /** [titles] are what it is remembered by, [names] every way to look for it. */
    private data class Lookup(val name: ReleaseName, val titles: List<String>, val names: List<String>) {
        val key: String get() = name.lookupKey() + titles.drop(1).joinToString("") { "|${plain(it)}" }
    }

    /** With the other ways the title is written: around a "/" ("中文名 / English name"), and in its files. */
    private fun lookupOf(item: CloudLibraryItem): Lookup? {
        val name = nameOf(item) ?: return null
        val parts = item.name.split('/', '|').takeIf { it.size > 1 }.orEmpty().mapNotNull { ReleaseName.parse(it)?.title }
        val video = item.playableFiles.maxByOrNull { it.sizeBytes ?: 0L }?.name
        val file = video?.let(ReleaseName::parse)?.takeIf { it.isSeries }?.title
        val others = (parts + listOfNotNull(file)).filter { title -> title.count(Char::isLetter) >= 3 }
        val titles = (listOf(name.title) + others).distinctBy(::plain).take(3)
        val own = namesIn(item.name).takeIf { ReleaseName.parse(item.name) == name || file == null }.orEmpty()
        val names = (own + (if (file != null || own.isEmpty()) video?.let(::namesIn).orEmpty() else emptyList()).take(2)).distinctBy(::plain).take(4)
        return Lookup(name, titles, (names + titles).distinctBy(::plain))
    }

    private fun plain(title: String) = title.lowercase().filter(Char::isLetterOrDigit)

    private fun ReleaseName.lookupKey() = "${plain(title)}|${if (isSeries) "" else year ?: ""}|$isSeries"

    /** What the titles are called in the item's own name and its files. */
    internal fun namesOf(item: CloudLibraryItem): Pair<ReleaseName, List<String>>? = lookupOf(item)?.let { it.name to it.names }

    /** Puts what was found out earlier in [titles], without asking anyone or waiting for those who do. */
    suspend fun remembered(items: List<CloudLibraryItem>) = withContext(Dispatchers.Default) {
        if (!loaded) lock.withLock { loadAnswers() }
        CloudTitleFixes.load()
        CloudEpisodeFixes.load()
        publish(items.map { it.stableKey to lookupOf(it) })
    }

    /** What was picked by hand counts first, then what was looked up. */
    private fun publish(names: List<Pair<String, Lookup?>>) {
        val known = names.mapNotNull { (key, name) ->
            (CloudTitleFixes.titleOf(key, name?.key) ?: name?.let { answers.value[it.key]?.title })?.let { key to it }
        }
        _titles.update { it - names.map { (key, _) -> key }.toSet() + known }
    }

    /**
     * Makes [items] the movie or show [title], or what is looked up again when null. With [byName] so is
     * whatever else is called the same, now or later. [all] is everything in the cloud.
     */
    suspend fun fix(items: List<CloudLibraryItem>, title: CloudTitle?, byName: Boolean, all: List<CloudLibraryItem>) {
        val nameKeys = if (byName || title == null) withContext(Dispatchers.Default) { items.mapNotNull { lookupOf(it)?.key } } else emptyList()
        CloudTitleFixes.set(items.map { it.stableKey }, nameKeys, title)
        // "Match automatically" really looks again.
        if (title == null) answers.update { known -> known.filterNot { (key, answer) -> key in nameKeys && answer.title == null } }
        if (title == null) hard.update { it - nameKeys.toSet() }
        remembered(all.ifEmpty { items })
    }

    private fun loadAnswers() {
        if (loaded) return
        answers.value = LiveTvFiles.readSmall(LiveTvDirs.STATE, FILE)
            ?.let { runCatching { json.decodeFromString<Map<String, Answer>>(it) }.getOrNull() }.orEmpty()
        loaded = true
    }

    suspend fun identify(items: List<CloudLibraryItem>) = withContext(Dispatchers.Default) {
        waiting.update { it + 1 }
        try {
            lock.lock()
        } finally {
            waiting.update { it - 1 }
        }
        try {
            loadAnswers()
            CloudTitleFixes.load()
            CloudEpisodeFixes.load()
            val names = items.map { it.stableKey to lookupOf(it) }
            publish(names)
            val now = LiveTvClock.nowMs()
            val wanted = names.filter { (key, name) -> CloudTitleFixes.titleOf(key, name?.key) == null }.mapNotNull { it.second }.distinctBy { it.key }.filter { name ->
                val answer = answers.value[name.key]
                answer == null || (answer.title == null && (answer.rules < RULES || now - answer.askedAt > ASK_AGAIN_MS))
            }
            val gate = Semaphore(5)
            fun save() = runCatching { LiveTvFiles.writeSmall(LiveTvDirs.STATE, FILE, json.encodeToString(answers.value)) }
            wanted.filter { it.key !in hard.value }.chunked(SAVE_EVERY).forEach { batch ->
                coroutineScope {
                    batch.map { name ->
                        async {
                            gate.withPermit {
                                look(name)?.let { answer ->
                                    if (answer.title == null) {
                                        hard.update { it + name.key }
                                        return@let
                                    }
                                    answers.update { it + (name.key to answer) }
                                    // Each poster shows as soon as it is found, not after the slowest of the batch.
                                    publish(names)
                                }
                            }
                        }
                    }.awaitAll()
                }
                save()
            }
            // One after the other, as AniList allows few questions, and last, so nothing easy waits for it.
            val left = wanted.filter { it.key in hard.value }
            for ((place, name) in left.withIndex()) {
                // Something new, or a title to match again, goes first. The rest follows after it.
                if (waiting.value > 0) break
                lookHarder(name)?.let { answer ->
                    answers.update { it + (name.key to answer) }
                    publish(names)
                }
                if (place % SAVE_EVERY == SAVE_EVERY - 1 || place == left.lastIndex) save()
            }
        } finally {
            lock.unlock()
        }
        Unit
    }

    /** Null when nobody answered: asked again next time. */
    private suspend fun look(lookup: Lookup): Answer? = ask(lookup) { series -> TitleLookup.identify(lookup.names, series, lookup.name.year) }

    private suspend fun lookHarder(lookup: Lookup): Answer? = ask(lookup) { series -> TitleLookup.identifyAnime(lookup.names, series, lookup.name.year) }

    private suspend fun ask(lookup: Lookup, who: suspend (series: Boolean) -> Pair<MetaPreview?, Boolean>): Answer? {
        val name = lookup.name
        val kinds = if (name.isSeries) listOf(true) else listOf(false, true)
        var answered = false
        for (series in kinds) {
            // Without a year or an episode a name could be anything: only a film is guessed at.
            if (series && !name.isSeries && name.year == null) continue
            val result = try {
                who(series)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                continue
            }
            answered = answered || result.second
            val match = result.first ?: continue
            return Answer(CloudTitle(match.id, match.type, match.name, match.poster, match.releaseInfo), LiveTvClock.nowMs(), RULES)
        }
        return if (answered) Answer(null, LiveTvClock.nowMs(), RULES) else null
    }

    /** [entry] (a finished cloud file) as the film or episode it is, so it counts as watched there. Null when unknown. */
    fun asWatchedTitle(entry: WatchProgressEntry): WatchProgressEntry? = asWatchedTitle(
        entry,
        CloudLibraryRepository.uiState.value.items.firstOrNull { it.stableKey == entry.parentMetaId },
        titles.value[entry.parentMetaId],
    )

    internal fun asWatchedTitle(entry: WatchProgressEntry, item: CloudLibraryItem?, title: CloudTitle?): WatchProgressEntry? {
        if (title == null || item == null) return null
        val file = item.files.firstOrNull { item.playbackVideoId(it) == entry.videoId } ?: return null
        val linked = entry.copy(contentType = title.type, parentMetaId = title.id, parentMetaType = title.type, title = title.name, poster = title.poster)
        if (!title.isSeries) return linked.copy(seasonNumber = null, episodeNumber = null)
        val (season, episode) = episodeOf(item, file)
        if (season == null || episode == null) return null
        return linked.copy(seasonNumber = season, episodeNumber = episode)
    }
}
