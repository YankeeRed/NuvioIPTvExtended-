package com.nuvio.app.features.library

import com.nuvio.app.features.curio.engine.CurioAnimeIds
import com.nuvio.app.features.curio.engine.CurioDeviceFolder
import com.nuvio.app.features.curio.engine.curioJson
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * Keeps track of which titles of the library, the watch history and the details page are the same one under another id.
 *
 * Nothing stored is changed by it: the library and the history are only shown, and looked up, as if the title had one id.
 */
internal object SameTitles {
    @Serializable
    private class Saved(val titles: List<KnownTitle> = emptyList(), val anime: Map<String, AnimeLink> = emptyMap())

    private const val FILE = "same_titles.json"
    private const val DEBOUNCE_MS = 700L
    private const val MAX_OPENED = 2_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    private val opened = MutableStateFlow<Map<String, KnownTitle>>(emptyMap())
    private val _twins = MutableStateFlow(TitleTwins.NONE)
    val twins: StateFlow<TitleTwins> = _twins.asStateFlow()

    /** Remembers the title of a details page, so the next one that is the same is recognised. */
    fun onOpened(meta: MetaDetails) {
        val title = KnownTitle(meta.id, meta.type, meta.name, TitleTwins.yearOf(meta.releaseInfo), meta.imdbId)
        opened.update { known -> if (known[title.key] == title) known else known + (title.key to title) }
    }

    @OptIn(FlowPreview::class)
    fun ensureStarted() {
        if (started) return
        started = true
        scope.launch {
            val saved = runCatching {
                CurioDeviceFolder.file(FILE).read()?.let { curioJson.decodeFromString<Saved>(it) }
            }.getOrNull() ?: Saved()
            val known = LinkedHashMap<String, KnownTitle>()
            val anime = HashMap(saved.anime)
            val asked = HashSet<String>()
            var stored = saved.titles
            saved.titles.forEach { known[it.key] = it }
            // Ids are only ever added: what the history shows no longer has those that were put together.
            LiveTvPreferences.settings.map { it.mergeSameTitles }.distinctUntilChanged().let { switch ->
                if (saved.titles.isNotEmpty() && LiveTvPreferences.settings.value.mergeSameTitles) show(TitleTwins.find(known.values, anime))
                combine(
                    LibraryRepository.localSnapshots.filter { it.hasLoaded }.map { it.items }.distinctUntilChanged(),
                    WatchedRepository.uiState.map { it.items }.distinctUntilChanged(),
                    WatchProgressRepository.uiState.map { it.entries }.distinctUntilChanged(),
                    opened,
                    switch,
                ) { library, watched, progress, pages, isOn -> Inputs(library, watched, progress, pages, isOn) }
                    .debounce(DEBOUNCE_MS)
                    .collect { inputs ->
                        if (!inputs.isOn) {
                            show(TitleTwins.NONE)
                            return@collect
                        }
                        inputs.addTo(known)
                        // The list is large, so it is only fetched for an anime it can say something new about.
                        val open = known.values.filter { TitleTwins.isAnimeId(it.id) && it.id !in anime && it.id !in asked }.map { it.id }.distinct()
                        if (open.isNotEmpty()) {
                            show(TitleTwins.find(known.values, anime))
                            asked += open
                            anime += CurioAnimeIds.linksOf(open)
                        }
                        val found = TitleTwins.find(known.values, anime)
                        show(found)
                        val keep = (found.groups.flatten() + inputs.pages.values.toList().takeLast(MAX_OPENED)).distinctBy { it.key }
                        if (keep.toSet() != stored.toSet()) {
                            stored = keep
                            val ids = keep.mapTo(HashSet()) { it.id }
                            runCatching {
                                CurioDeviceFolder.file(FILE).write(curioJson.encodeToString(Saved(keep, anime.filterKeys { it in ids })))
                            }
                        }
                    }
            }
        }
    }

    private fun show(found: TitleTwins) {
        if (_twins.value == found) return
        _twins.value = found
        LibraryRepository.onSameTitlesChanged()
        WatchedRepository.onSameTitlesChanged()
        WatchProgressRepository.onSameTitlesChanged()
    }

    private class Inputs(
        val library: List<LibraryItem>,
        val watched: List<WatchedItem>,
        val progress: List<WatchProgressEntry>,
        val pages: Map<String, KnownTitle>,
        val isOn: Boolean,
    ) {
        fun addTo(known: MutableMap<String, KnownTitle>) {
            fun add(title: KnownTitle) {
                val old = known[title.key]
                // A mark without a year must not replace what was known.
                if (old == null || (old.year == null && title.year != null)) known[title.key] = title
            }
            pages.values.forEach(::add)
            library.forEach { add(KnownTitle(it.id, it.type, it.name, TitleTwins.yearOf(it.releaseInfo), it.imdbId, it.tmdbId)) }
            val seen = HashSet<String>()
            watched.forEach { if (seen.add(it.type + it.id)) add(KnownTitle(it.id, it.type, it.name, TitleTwins.yearOf(it.releaseInfo))) }
            progress.forEach { if (seen.add(it.parentMetaType + it.parentMetaId)) add(KnownTitle(it.parentMetaId, it.parentMetaType, it.title)) }
        }
    }
}
