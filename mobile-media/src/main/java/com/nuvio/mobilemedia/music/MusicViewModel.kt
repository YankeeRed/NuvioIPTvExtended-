/*
 * Nuvio One by zoga2o3-ops, samde and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicViewModel.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.annotation.StringRes
import com.nuvio.mobilemedia.R
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The top tabs of the Music section. Library and Settings join these in a later wave. */
enum class MusicTab(val title: String, @StringRes val titleRes: Int) {
    HOME("Home", R.string.music_tab_home),
    EXPLORE("Explore", R.string.music_tab_explore),
    LIBRARY("Library", R.string.music_tab_library),
    LOCAL("Local", R.string.music_tab_local),
    SEARCH("Search", R.string.music_tab_search)
}

data class MusicHomeState(
    val loading: Boolean = true,
    val shelves: List<HomeShelf> = emptyList(),
    val error: String? = null,
    val loadingMore: Boolean = false,
    val continuation: String? = null,
    /** True when these shelves came from the signed-in YouTube Music account. */
    val account: Boolean = false,
    /** Local, personal Home/Discover sections built from listening history and the library. */
    val curation: MusicCuration = MusicCuration(),
    val curationLoading: Boolean = false,
    val gemini: GeminiPicksState = GeminiPicksState()
)

data class MusicSearchState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val submitted: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val rows: List<SearchResult> = emptyList(),
    /** Rows from the user's music addons, kept separate so a YouTube page can be replaced. */
    val addonRows: List<SearchResult> = emptyList(),
    /** YouTube's own answer, and what the other places found: [rows] is all of it as one list. */
    val youtubeRows: List<SearchResult> = emptyList(),
    val others: OtherResults = OtherResults(),
    val continuation: String? = null,
    val error: String? = null,
    val suggestions: List<String> = emptyList(),
    /** Songs and artists YouTube Music offers while the listener is still typing. */
    val typeahead: List<SearchResult> = emptyList()
) {
    internal fun merged() = copy(rows = oneList(addonRows, youtubeRows, others))

    /** The playable tracks in this result page, in display order. */
    val songs: List<Song>
        get() = rows.mapNotNull {
            when (it) {
                is SearchResult.TopTrack -> it.song
                is SearchResult.Track -> it.song
                is SearchResult.Browse -> null
            }
        }

    /** The promoted card at the head of an unfiltered search, or a sensible fallback. */
    val topResult: SearchResult?
        get() = rows.firstOrNull { it is SearchResult.TopTrack }
            ?: rows.filterIsInstance<SearchResult.Browse>()
                .firstOrNull { it.item.type == BrowseType.ARTIST }
            ?: rows.firstOrNull()

    private val topVideoId: String?
        get() = when (val top = topResult) {
            is SearchResult.TopTrack -> top.song.videoId
            is SearchResult.Track -> top.song.videoId
            else -> null
        }

    private val topBrowseId: String?
        get() = (topResult as? SearchResult.Browse)?.item?.browseId

    val songResults: List<SearchResult.Track>
        get() = rows.filterIsInstance<SearchResult.Track>()
            .filter { !it.song.isVideo && it.song.videoId != topVideoId }

    val videoResults: List<SearchResult.Track>
        get() = rows.filterIsInstance<SearchResult.Track>()
            .filter { it.song.isVideo && it.song.videoId != topVideoId }

    val albumResults: List<SearchResult.Browse>
        get() = rows.filterIsInstance<SearchResult.Browse>()
            .filter { it.item.type == BrowseType.ALBUM && it.item.browseId != topBrowseId }

    val artistResults: List<SearchResult.Browse>
        get() = rows.filterIsInstance<SearchResult.Browse>()
            .filter { it.item.type == BrowseType.ARTIST && it.item.browseId != topBrowseId }

    val playlistResults: List<SearchResult.Browse>
        get() = rows.filterIsInstance<SearchResult.Browse>()
            .filter { it.item.type == BrowseType.PLAYLIST && it.item.browseId != topBrowseId }
}

data class MusicDetailState(
    val open: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val preparingDownload: Boolean = false,
    val downloadError: String? = null,
    val browseId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val type: BrowseType = BrowseType.OTHER,
    val songs: List<Song> = emptyList(),
    /** The artist page's own blurb, when it has one. */
    val description: String = "",
    val suggested: List<Song> = emptyList(),
    val sections: List<HomeShelf> = emptyList(),
    /** Only on an artist's page. */
    val artist: ArtistDetails? = null,
    val continuation: String? = null,
    val error: String? = null
)

data class MusicExploreState(
    val loading: Boolean = true,
    val sections: List<MoodGenreSection> = emptyList(),
    val error: String? = null,
    val selected: MoodGenre? = null,
    val selectedLoading: Boolean = false,
    val selectedShelves: List<HomeShelf> = emptyList(),
    val selectedError: String? = null,
    /** Non-personal new-release and chart shelves shown below the moods. */
    val releases: List<HomeShelf> = emptyList(),
    val charts: List<HomeShelf> = emptyList(),
    val extrasLoading: Boolean = false
)

data class MusicAccountLibraryState(
    val signedIn: Boolean = false,
    val loading: Boolean = false,
    val liked: List<Song> = emptyList(),
    val playlists: List<MusicAccountPlaylist> = emptyList(),
    val error: String? = null,
    /** False when YouTube stopped before the end of the likes. */
    val likesWhole: Boolean = true
)

data class MusicUiState(
    val tab: MusicTab = MusicTab.HOME,
    val home: MusicHomeState = MusicHomeState(),
    val search: MusicSearchState = MusicSearchState(),
    val detail: MusicDetailState = MusicDetailState(),
    val explore: MusicExploreState = MusicExploreState(),
    val accountLibrary: MusicAccountLibraryState = MusicAccountLibraryState()
)

class MusicViewModel constructor(
    private val context: Context
) : ViewModel() {
    private companion object {
        const val TAG = "MusicVM"

        /** In place of a page id while only the artist's name is known. */
        const val NAMED_ARTIST = "artist-name:"
    }

    private fun text(@StringRes id: Int, vararg args: Any): String =
        context.getString(id, *args)

    private val _state = MutableStateFlow(MusicUiState())
    val state: StateFlow<MusicUiState> = _state.asStateFlow()

    private var homeJob: Job? = null
    private var homeMoreJob: Job? = null
    private var searchJob: Job? = null
    private var curationJob: Job? = null
    private var searchMoreJob: Job? = null
    private var geminiJob: Job? = null
    private var addonSearchJob: Job? = null
    private var otherSearchJob: Job? = null
    private var suggestionJob: Job? = null
    private var detailJob: Job? = null
    private var detailMoreJob: Job? = null
    private var exploreJob: Job? = null
    private var moodJob: Job? = null
    private var accountJob: Job? = null

    /** Bumped for each library load, so an early page from an old load is ignored. */
    @Volatile
    private var libraryGen = 0

    init {
        MusicAccountRepository.init(context)
        MusicAddonRegistry.init(context)
        // A heart tapped in the player shows in Library at once.
        viewModelScope.launch {
            MusicAccountRepository.likedSongs.drop(1).collect { songs ->
                _state.update { it.copy(accountLibrary = it.accountLibrary.copy(liked = songs)) }
            }
        }
        // Gemini is asked as soon as its row is switched on, and never while it's off.
        MusicHomeRows.load(context, library.profile)
        viewModelScope.launch {
            MusicHomeRows.layout.map { it.shows(MusicHomeRow.GEMINI) }.distinctUntilChanged().collect { shown ->
                if (shown) loadGeminiPicks() else geminiJob?.cancel()
            }
        }
        viewModelScope.launch {
            // Show the last feed at once; the network refresh replaces it when it arrives.
            val cached = withContext(Dispatchers.IO) { MusicFeedCache.load(context) }
            if (cached != null) {
                _state.update {
                    it.copy(
                        home = it.home.copy(
                            shelves = cached.home,
                            loading = cached.home.isEmpty(),
                            account = cached.account
                        ),
                        explore = it.explore.copy(
                            sections = cached.explore,
                            releases = cached.releases,
                            charts = cached.charts,
                            loading = cached.explore.isEmpty()
                        )
                    )
                }
            }
            loadHome()
        }
        // Likes and playlist edits change the taste fingerprint. Rebuild quietly while
        // the personal tabs are open; recents are left out so playback does not churn it.
        viewModelScope.launch {
            MusicPlayer.init(context)
            combine(MusicLibrary.liked, MusicLibrary.playlists) { liked, playlists ->
                liked.size to playlists.size
            }.distinctUntilChanged().collectLatest {
                delay(2_000L)
                if (_state.value.tab == MusicTab.HOME) {
                    loadCuration()
                }
            }
        }
    }

    private fun friendlyMusicError(error: Throwable?, fallback: String): String {
        val raw = error?.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            raw.contains("403") || lower.contains("automated queries") ||
                raw.contains("<html", ignoreCase = true) || lower.contains("unusual traffic") ->
                text(R.string.music_error_limiting)
            raw.isBlank() -> fallback
            else -> raw
        }
    }

    // ---- tabs ----

    fun selectTab(tab: MusicTab) {
        if (_state.value.tab == tab) return
        _state.update { it.copy(tab = tab) }
        when (tab) {
            MusicTab.HOME -> if (_state.value.home.shelves.isEmpty() && _state.value.home.error == null) {
                loadHome()
            } else {
                // Cache/fingerprint check: rebuild only when likes, playlists or seeds changed.
                loadCuration()
            }
            MusicTab.EXPLORE -> if (_state.value.explore.sections.isEmpty() &&
                _state.value.explore.error == null
            ) {
                loadExplore()
            }
            MusicTab.SEARCH -> Unit
            MusicTab.LIBRARY -> {
                loadAccountLibrary()
                viewModelScope.launch {
                    val liked = readAccountTaste()
                    // Once every like has come in, their albums.
                    accountJob?.join()
                    val account = MusicAccountTaste.taste.value
                    val sense = senseOf(liked.map { it.toSong() }, _state.value.accountLibrary.liked, account, MusicLibrary.artists.value)
                    // Those of the history as well: whoever sang them is in the library.
                    val all = liked.map { it.toSong() } + _state.value.accountLibrary.liked + account.history.map { it.toSong() }
                    if (MusicAccountRepository.isSignedIn()) {
                        // Its own coroutine: the lists take a while, and the albums of the likes don't wait for them.
                        launch {
                            MusicAccountTaste.readLists(context, _state.value.accountLibrary.playlists, sense.artists)
                            MusicAccountTaste.readLinks(context, MusicAccountTaste.taste.value.listSongs())
                        }
                        MusicAccountTaste.readLinks(context, all)
                    }
                }
            }
            MusicTab.LOCAL -> Unit
        }
    }

    // ---- home ----

    /**
     * The personal Home/Discover shelves. The cached copy is shown immediately; the
     * network build runs behind it and never blanks the screen on failure.
     */
    private fun loadCuration() {
        loadGeminiPicks()
        if (_state.value.home.curationLoading) return
        MusicPlayer.init(context)
        MusicCurator.loadCached(context)?.let { cached ->
            _state.update { it.copy(home = it.home.copy(curation = cached)) }
        }
        curationJob?.cancel()
        curationJob = viewModelScope.launch {
            val recents = MusicLibrary.recents.value
            val playlists = MusicLibrary.playlists.value
            val liked = readAccountTaste()
            val account = MusicAccountTaste.taste.value
            val fingerprint = withContext(Dispatchers.Default) {
                MusicCurator.fingerprint(liked, recents, playlists, account)
            }
            val cached = MusicCurator.loadCached(context)
            if (cached != null && !MusicCurator.isStale(cached, fingerprint)) {
                _state.update {
                    it.copy(home = it.home.copy(curation = cached, curationLoading = false))
                }
                return@launch
            }
            _state.update { it.copy(home = it.home.copy(curationLoading = true)) }
            val built = withContext(Dispatchers.IO) {
                runCatching { MusicCurator.build(liked, recents, playlists, account) }.getOrNull()
            }
            if (built != null && (!built.isEmpty || cached == null)) {
                MusicCurator.save(context, built)
                _state.update {
                    it.copy(home = it.home.copy(curation = built, curationLoading = false))
                }
            } else {
                // Throttled or empty build: keep the last good curation on screen.
                _state.update { it.copy(home = it.home.copy(curationLoading = false)) }
            }
        }
    }

    /** The likes made here and those of the YouTube account, whose history is read along with them. */
    private suspend fun readAccountTaste(): List<StoredSong> {
        val own = MusicLibrary.liked.value
        if (!MusicAccountRepository.isSignedIn()) return own
        loadAccountLibrary()
        // The first page of likes is enough to begin with.
        withTimeoutOrNull(20_000L) {
            while (_state.value.accountLibrary.liked.isEmpty() && accountJob?.isActive == true) delay(200L)
        }
        withContext(Dispatchers.IO) { MusicAccountTaste.load(context) }
        val sense = withContext(Dispatchers.Default) {
            // Playing a video in Music doesn't make its channel an artist.
            MusicSense(own.map { it.toSong() } + _state.value.accountLibrary.liked + MusicLibrary.recents.value.map { it.toSong() },
                MusicAccountTaste.taste.value.links, MusicLibrary.artists.value + MusicAccountTaste.taste.value.followed)
        }
        val liked = (own + _state.value.accountLibrary.liked.filterNot(sense::isVideo).take(1_000).map { it.toStoredSong() }).distinctBy { it.videoId }
        val artists = sense.artists
        MusicAccountTaste.readHistory(context, artists)
        // Looking up the subscriptions can take a while. They count from the next time on.
        viewModelScope.launch { MusicAccountTaste.readFollowed(context, artists +
            MusicSense(MusicAccountTaste.taste.value.history.map { it.toSong() }, MusicAccountTaste.taste.value.links).artists) }
        return liked
    }

    /** Songs from Gemini: once a day, or at once with [force]. Only while its row is on. */
    fun loadGeminiPicks(force: Boolean = false) {
        if (!MusicHomeRows.layout.value.shows(MusicHomeRow.GEMINI)) return
        if (geminiJob?.isActive == true) return
        geminiJob = viewModelScope.launch {
            val kept = withContext(Dispatchers.IO) { MusicGeminiPicks.load(context) }
            val songs = kept.songs.map { it.toSong() }
            val fresh = !force && MusicGeminiPicks.isFresh(kept)
            // One failure is enough until the next try by hand or the next start.
            val failed = !force && _state.value.home.gemini.problem != null
            if (fresh || failed) {
                if (fresh) _state.update { it.copy(home = it.home.copy(gemini = GeminiPicksState(songs))) }
                return@launch
            }
            _state.update { it.copy(home = it.home.copy(gemini = GeminiPicksState(songs, loading = true))) }
            try {
                val liked = readAccountTaste()
                val recents = MusicLibrary.recents.value
                val account = MusicAccountTaste.taste.value
                val artists = withContext(Dispatchers.Default) {
                    MusicCurator.favouriteArtists(liked, recents, MusicLibrary.playlists.value, account)
                }
                val known = (recents.take(15) + account.history.take(15) + liked + recents + account.history).distinctBy { it.videoId }
                val picks = MusicGeminiPicks.ask(context, artists, known.map { it.toSong() })
                _state.update { it.copy(home = it.home.copy(gemini = if (picks.songs.isEmpty()) picks.copy(songs = songs) else picks)) }
            } finally {
                _state.update { it.copy(home = it.home.copy(gemini = it.home.gemini.copy(loading = false))) }
            }
        }
    }

    private suspend fun artistPageFromSongs(name: String): String? {
        val key = MusicFilters.normalizeArtistName(name)
        val songs = (_state.value.accountLibrary.liked + MusicLibrary.liked.value.map { it.toSong() } + MusicLibrary.recents.value.map { it.toSong() } +
            MusicLibrary.playlists.value.flatMap { list -> list.songs.map { it.toSong() } })
            .filter { it.localUri == null && !it.isEpisode && MusicFilters.splitArtistNames(it.artist).size <= 1 && MusicFilters.normalizeArtistName(leadArtist(it)) == key }
            .distinctBy { it.videoId }
        return songs.firstNotNullOfOrNull { it.artistId?.takeIf(String::isNotBlank) }
            ?: songs.take(2).firstNotNullOfOrNull { YtMusicRepository.trackLinks(it.videoId).getOrNull()?.artistId?.takeIf(String::isNotBlank) }
    }

    /** Opens the page of an artist only known by name. */
    fun openArtistNamed(name: String, subtitle: String, thumbnailUrl: String?) {
        val place = NAMED_ARTIST + name
        rememberDetail(place)
        detailJob?.cancel()
        detailMoreJob?.cancel()
        // The page opens at once; which one it is comes a moment later.
        _state.update {
            it.copy(detail = MusicDetailState(
                open = true, loading = true, browseId = place, title = name, subtitle = subtitle, thumbnailUrl = thumbnailUrl, type = BrowseType.ARTIST,
            ))
        }
        detailJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { YtMusicRepository.findArtistPageId(name) }
            if (_state.value.detail.browseId != place) return@launch
            // Some names aren't found that way, but a song by the artist leads to the page as well.
            val id = found.getOrNull() ?: withContext(Dispatchers.IO) { artistPageFromSongs(name) }
            if (_state.value.detail.browseId != place) return@launch
            if (id != null) return@launch openDetail(id, name, subtitle, thumbnailUrl, BrowseType.ARTIST)
            val problem = found.exceptionOrNull()?.let { friendlyMusicError(it, text(R.string.music_error_page)) } ?: text(R.string.music_lib_no_artist_page, name)
            _state.update { if (it.detail.browseId != place) it else it.copy(detail = it.detail.copy(loading = false, error = problem)) }
        }
    }

    fun loadHome() {
        loadCuration()
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _state.update { it.copy(home = it.home.copy(loading = true, error = null)) }
            val signedIn = MusicAccountRepository.isSignedIn()
            val personal = if (signedIn) {
                withContext(Dispatchers.IO) {
                    runCatching { MusicAccountRepository.home() }.getOrNull()
                }?.getOrNull()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            if (personal != null) {
                com.music.bitchord.data.DebugLog.i(TAG, "account home: ${personal.size} shelves")
                _state.update {
                    it.copy(
                        home = it.home.copy(
                            loading = false,
                            shelves = personal,
                            continuation = null,
                            error = null,
                            account = true
                        )
                    )
                }
                persistFeedCache()
                return@launch
            }
            val result = withContext(Dispatchers.IO) { YtMusicRepository.home() }
            result.fold(
                onSuccess = { feed ->
                    com.music.bitchord.data.DebugLog.i(TAG, "home: ${feed.shelves.size} shelves")
                    _state.update {
                        it.copy(
                            home = it.home.copy(
                                loading = false,
                                shelves = feed.shelves.filter { shelf -> shelf.items.isNotEmpty() },
                                continuation = feed.continuation,
                                error = null,
                                account = false
                            )
                        )
                    }
                    persistFeedCache()
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            home = it.home.copy(
                                loading = false,
                                error = friendlyMusicError(error, text(R.string.music_error_load)),
                                account = false
                            )
                        )
                    }
                }
            )
        }
    }

    fun loadMoreHome() {
        val current = _state.value.home
        if (current.account) return
        val token = current.continuation ?: return
        if (current.loadingMore || current.loading) return
        homeMoreJob?.cancel()
        homeMoreJob = viewModelScope.launch {
            _state.update { it.copy(home = it.home.copy(loadingMore = true)) }
            val result = withContext(Dispatchers.IO) { YtMusicRepository.moreHome(token) }
            result.fold(
                onSuccess = { feed ->
                    _state.update {
                        val seen = it.home.shelves.map { shelf -> shelf.title }.toSet()
                        it.copy(
                            home = it.home.copy(
                                loadingMore = false,
                                shelves = it.home.shelves +
                                    feed.shelves.filter { shelf ->
                                        shelf.items.isNotEmpty() && shelf.title !in seen
                                    },
                                continuation = feed.continuation
                            )
                        )
                    }
                },
                onFailure = {
                    _state.update { it.copy(home = it.home.copy(loadingMore = false)) }
                }
            )
        }
    }

    /** Reloads both halves after a sign-in, sign-out or account switch. */
    fun reloadForAccount() {
        MusicAccountRepository.invalidate()
        MusicAccountRepository.forgetSavedLibrary()
        MusicAccountTaste.clear(context)
        geminiJob?.cancel()
        curationJob?.cancel()
        MusicGeminiPicks.clear(context)
        _state.update { it.copy(home = it.home.copy(gemini = GeminiPicksState(), curationLoading = false)) }
        accountJob?.cancel()
        _state.update { it.copy(accountLibrary = MusicAccountLibraryState()) }
        loadHome()
        loadAccountLibrary(force = true)
    }

    /** Pulls likes and playlists again without reloading the whole Music home. */
    fun refreshAccountLibrary() {
        if (!MusicAccountRepository.isSignedIn()) {
            loadAccountLibrary()
            return
        }
        MusicAccountRepository.invalidate()
        loadAccountLibrary(force = true)
    }

    /**
     * Shows the saved library at once, then reads the account again only when [force] is set or
     * the last read is more than a few minutes old. A read already running is never restarted
     * unless [force] is set.
     */
    fun loadAccountLibrary(force: Boolean = false) {
        val signedIn = MusicAccountRepository.isSignedIn()
        if (!signedIn) {
            accountJob?.cancel()
            _state.update {
                it.copy(accountLibrary = MusicAccountLibraryState(signedIn = false))
            }
            return
        }
        if (!force && accountJob?.isActive == true) return
        accountJob?.cancel()
        val gen = ++libraryGen
        accountJob = viewModelScope.launch {
            val shown = _state.value.accountLibrary
            if (shown.liked.isEmpty() && shown.playlists.isEmpty()) {
                val saved = withContext(Dispatchers.IO) { MusicAccountRepository.savedLibrary() }
                if (saved != null) {
                    _state.update {
                        it.copy(
                            accountLibrary = it.accountLibrary.copy(
                                signedIn = true,
                                liked = saved.liked,
                                playlists = saved.playlists
                            )
                        )
                    }
                }
            }
            val current = _state.value.accountLibrary
            val hasContent = current.liked.isNotEmpty() || current.playlists.isNotEmpty()
            if (!force && hasContent && current.error == null && MusicAccountRepository.isLibraryFresh()) {
                _state.update {
                    it.copy(accountLibrary = it.accountLibrary.copy(signedIn = true, loading = false))
                }
                return@launch
            }
            _state.update {
                it.copy(
                    accountLibrary = it.accountLibrary.copy(
                        signedIn = true,
                        loading = true,
                        error = null
                    )
                )
            }
            val result = withContext(Dispatchers.IO) {
                MusicAccountRepository.library { first ->
                    // Nothing on screen yet: show the first page of likes while the rest loads.
                    if (gen == libraryGen) {
                        _state.update {
                            if (it.accountLibrary.liked.isEmpty()) {
                                it.copy(accountLibrary = it.accountLibrary.copy(liked = first))
                            } else {
                                it
                            }
                        }
                    }
                }
            }
            result.fold(
                onSuccess = { library ->
                    _state.update {
                        it.copy(
                            accountLibrary = MusicAccountLibraryState(
                                signedIn = true,
                                loading = false,
                                liked = library.liked,
                                playlists = library.playlists,
                                likesWhole = library.likesWhole
                            )
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            accountLibrary = it.accountLibrary.copy(
                                loading = false,
                                error = friendlyMusicError(error, text(R.string.music_error_library))
                            )
                        )
                    }
                }
            )
        }
    }

    // ---- search ----

    fun onSearchQueryChanged(value: String) {
        _state.update { it.copy(search = it.search.copy(query = value, submitted = false)) }
        scheduleSuggestions(value)
    }

    fun submitSearch(query: String = _state.value.search.query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            addonSearchJob?.cancel()
            otherSearchJob?.cancel()
            _state.update {
                it.copy(
                    search = it.search.copy(
                        submitted = false,
                        rows = emptyList(),
                        addonRows = emptyList(),
                        youtubeRows = emptyList(),
                        others = OtherResults()
                    )
                )
            }
            return
        }
        searchJob?.cancel()
        searchMoreJob?.cancel()
        addonSearchJob?.cancel()
        _state.update {
            it.copy(
                search = it.search.copy(
                    query = trimmed,
                    submitted = true,
                    loading = true,
                    rows = emptyList(),
                    addonRows = emptyList(),
                    youtubeRows = emptyList(),
                    others = OtherResults(),
                    continuation = null,
                    error = null,
                    suggestions = emptyList()
                )
            )
        }
        searchAddons(trimmed, _state.value.search.filter)
        searchOthers(trimmed, _state.value.search.filter)
        searchJob = viewModelScope.launch {
            val filter = _state.value.search.filter
            val result = withContext(Dispatchers.IO) {
                YtMusicRepository.searchPage(trimmed, filter)
            }
            result.fold(
                onSuccess = { page ->
                    com.music.bitchord.data.DebugLog.i(TAG, "search '$trimmed': ${page.rows.size} rows")
                    _state.update {
                        if (it.search.query != trimmed || it.search.filter != filter) it
                        else it.copy(
                            search = it.search.copy(
                                loading = false,
                                youtubeRows = page.rows,
                                continuation = page.continuation,
                                error = null
                            ).merged()
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        if (it.search.query != trimmed || it.search.filter != filter) it
                        else it.copy(
                            search = it.search.copy(
                                loading = false,
                                error = friendlyMusicError(error, text(R.string.music_error_search))
                            )
                        )
                    }
                }
            )
        }
    }

    /**
     * Addon results arrive independently of YouTube's, so a slow addon never delays the normal
     * catalogue. Only songs and the combined view ask for them; albums and artists are YouTube-only.
     */
    private fun searchAddons(query: String, filter: SearchFilter) {
        if (filter != SearchFilter.ALL && filter != SearchFilter.SONGS) return
        if (MusicAddonRegistry.configs.value.none { it.enabled }) return
        addonSearchJob = viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) { MusicAddonRegistry.search(query) }
            val rows = hits.map { SearchResult.Track(it.track.toSong(it.config)) }
            _state.update { current ->
                if (current.search.query != query || current.search.filter != filter) current
                else {
                    current.copy(search = current.search.copy(addonRows = rows).merged())
                }
            }
        }
    }

    /** One's own server and the Internet Archive, each shown as soon as it answers; one that doesn't is left out. */
    private fun searchOthers(query: String, filter: SearchFilter) {
        otherSearchJob?.cancel()
        if (filter != SearchFilter.ALL && filter != SearchFilter.SONGS && filter != SearchFilter.ALBUMS) return
        fun put(change: (OtherResults) -> OtherResults) = _state.update { current ->
            if (current.search.query != query || current.search.filter != filter) current
            else current.copy(search = current.search.copy(others = change(current.search.others)).merged())
        }
        otherSearchJob = viewModelScope.launch {
            if (filter != SearchFilter.ALBUMS && MusicNavidrome.config.value.configured) launch {
                val songs = withContext(Dispatchers.IO) { MusicNavidrome.search(query, 10) }.getOrNull().orEmpty().map { it.song }
                if (songs.isNotEmpty()) put { it.copy(own = songs) }
            }
            if (filter != SearchFilter.ALBUMS) launch {
                val songs = try { JamendoMusic.find(query, 5) } catch (error: java.io.IOException) { emptyList() }
                if (songs.isNotEmpty()) put { it.copy(free = songs.map { song -> SearchResult.Track(song) } + it.free) }
            }
            if (filter != SearchFilter.SONGS) launch {
                val shows = try { InternetArchive.few(query) } catch (error: java.io.IOException) { emptyList() }
                if (shows.isNotEmpty()) put { it.copy(free = it.free + shows.map(::archiveRow)) }
            }
        }
    }

    fun setSearchFilter(filter: SearchFilter) {
        if (_state.value.search.filter == filter) return
        _state.update { it.copy(search = it.search.copy(filter = filter)) }
        val query = _state.value.search.query.trim()
        if (query.isNotEmpty() && _state.value.search.submitted) submitSearch(query)
    }

    fun loadMoreSearch() {
        val current = _state.value.search
        val token = current.continuation ?: return
        if (current.loading || current.loadingMore) return
        searchMoreJob?.cancel()
        searchMoreJob = viewModelScope.launch {
            _state.update { it.copy(search = it.search.copy(loadingMore = true)) }
            val filter = _state.value.search.filter
            val result = withContext(Dispatchers.IO) {
                YtMusicRepository.searchContinuation(token, filter)
            }
            result.fold(
                onSuccess = { page ->
                    _state.update {
                        it.copy(
                            search = it.search.copy(
                                loadingMore = false,
                                youtubeRows = it.search.youtubeRows + page.rows,
                                continuation = page.continuation
                            ).merged()
                        )
                    }
                },
                onFailure = {
                    _state.update { it.copy(search = it.search.copy(loadingMore = false)) }
                }
            )
        }
    }

    private fun scheduleSuggestions(value: String) {
        suggestionJob?.cancel()
        if (value.isBlank()) {
            _state.update {
                it.copy(search = it.search.copy(suggestions = emptyList(), typeahead = emptyList()))
            }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(220L)
            val (found, quick) = withContext(Dispatchers.IO) {
                val suggestions = runCatching {
                    YtMusicRepository.searchSuggestions(value).getOrNull()
                }.getOrNull().orEmpty()
                val typeahead = runCatching {
                    YtMusicRepository.searchTypeahead(value).getOrNull()?.rows
                }.getOrNull().orEmpty()
                suggestions to typeahead
            }
            _state.update {
                if (it.search.query != value) it
                else it.copy(
                    search = it.search.copy(
                        suggestions = found.take(8),
                        typeahead = quick.take(6)
                    )
                )
            }
        }
    }

    // ---- detail ----

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String,
        thumbnailUrl: String?,
        type: BrowseType
    ) {
        if (browseId.isBlank()) return
        if (browseId.startsWith(NAMED_ARTIST)) return openArtistNamed(browseId.removePrefix(NAMED_ARTIST), subtitle, thumbnailUrl)
        rememberDetail(browseId)
        if (browseId.startsWith("account:")) {
            openAccountDetail(browseId, title, subtitle, thumbnailUrl, type)
            return
        }
        detailJob?.cancel()
        detailMoreJob?.cancel()
        _state.update {
            it.copy(
                detail = MusicDetailState(
                    open = true,
                    loading = true,
                    browseId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumbnailUrl,
                    type = type
                )
            )
        }
        detailJob = viewModelScope.launch {
            val isArtist = type == BrowseType.ARTIST || browseId.startsWith("UC")
            val result = withContext(Dispatchers.IO) {
                if (isArtist) {
                    // One request. All songs and whole shelves come when they are asked for.
                    YtMusicRepository.artistLanding(browseId).map { page ->
                        MusicDetailState(
                            open = true,
                            loading = false,
                            browseId = browseId,
                            title = page.name?.takeIf { it.isNotBlank() } ?: title,
                            subtitle = subtitle,
                            thumbnailUrl = page.thumbnailUrl ?: thumbnailUrl,
                            type = BrowseType.ARTIST,
                            artist = ArtistDetails(
                                listeners = page.monthlyListenerCount.orEmpty(),
                                subscribers = page.subscriberCountText.orEmpty(),
                                allSongsId = page.moreSongsBrowseId?.takeIf { it.isNotBlank() },
                                radio = page.radio,
                            ),
                            songs = page.songs,
                            sections = page.sections,
                            description = page.description.orEmpty()
                        )
                    }
                } else {
                    YtMusicRepository.browseSongs(browseId).map { page ->
                        MusicDetailState(
                            open = true,
                            loading = false,
                            browseId = browseId,
                            // The page's own header is more accurate than the card that opened
                            // it: a tapped album link arrives with only a browse id, and a
                            // playlist card can carry a preview track's title.
                            title = page.header?.title?.takeIf { it.isNotBlank() } ?: title,
                            subtitle = page.header?.subtitle?.takeIf { it.isNotBlank() }
                                ?: subtitle,
                            thumbnailUrl = page.header?.thumbnailUrl ?: thumbnailUrl,
                            type = type,
                            songs = page.songs,
                            description = page.description.orEmpty(),
                            suggested = page.suggested,
                            continuation = page.continuation
                        )
                    }
                }
            }
            result.fold(
                onSuccess = { detail ->
                    com.music.bitchord.data.DebugLog.i(TAG, "detail ${detail.browseId}: ${detail.songs.size} songs")
                    _state.update {
                        if (it.detail.browseId != browseId) it
                        else it.copy(detail = detail)
                    }
                },
                onFailure = { error ->
                    _state.update {
                        if (it.detail.browseId != browseId) it
                        else it.copy(
                            detail = it.detail.copy(
                                loading = false,
                                error = friendlyMusicError(error, text(R.string.music_error_page))
                            )
                        )
                    }
                }
            )
        }
    }

    /**
     * Opens [song]'s artist page. Rows from Home and some playlists carry no channel id, so
     * the name is looked up (exact match only) before giving up. [onOpened] runs when the
     * page really opens, so the caller can close Now Playing without leaving a dead screen
     * when no artist page exists.
     */
    fun openArtist(song: Song, onOpened: () -> Unit = {}) {
        val name = song.artist.trim()
        if (name.isEmpty()) return
        val direct = song.artistId?.takeIf { it.isNotBlank() }
            ?: song.artists.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?.browseId?.takeIf { it.isNotBlank() }
        if (direct != null) {
            openDetail(
                browseId = direct,
                title = name,
                subtitle = text(R.string.music_p2_artist),
                thumbnailUrl = song.thumbnailUrl,
                type = BrowseType.ARTIST
            )
            onOpened()
            return
        }
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching { YtMusicRepository.findArtistPageId(name) }
                    .getOrNull()?.getOrNull()
            }
            if (!id.isNullOrBlank()) {
                openDetail(
                    browseId = id,
                    title = name,
                    subtitle = text(R.string.music_p2_artist),
                    thumbnailUrl = song.thumbnailUrl,
                    type = BrowseType.ARTIST
                )
                onOpened()
            }
        }
    }

    /** Opens [song]'s album page, looking the link up when the row didn't carry one. */
    fun openAlbum(song: Song, onOpened: () -> Unit = {}) {
        if (song.localUri != null) return
        val direct = song.albumId?.takeIf { it.isNotBlank() }
        if (direct != null) {
            openDetail(
                browseId = direct,
                title = song.albumName?.takeIf { it.isNotBlank() } ?: text(R.string.music_p2_album),
                subtitle = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                type = BrowseType.ALBUM
            )
            onOpened()
            return
        }
        viewModelScope.launch {
            val full = withContext(Dispatchers.IO) {
                runCatching { YtMusicRepository.trackLinks(song.videoId) }
                    .getOrNull()?.getOrNull()
            }
            val id = full?.albumId?.takeIf { it.isNotBlank() } ?: return@launch
            openDetail(
                browseId = id,
                title = full.albumName?.takeIf { it.isNotBlank() } ?: text(R.string.music_p2_album),
                subtitle = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                type = BrowseType.ALBUM
            )
            onOpened()
        }
    }

    private fun openAccountDetail(
        browseId: String,
        title: String,
        subtitle: String,
        thumbnailUrl: String?,
        type: BrowseType
    ) {
        detailJob?.cancel()
        detailMoreJob?.cancel()
        _state.update {
            it.copy(
                detail = MusicDetailState(
                    open = true,
                    loading = true,
                    browseId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumbnailUrl,
                    type = type
                )
            )
        }
        detailJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                when {
                    browseId.startsWith("account:playlist:") ->
                        MusicAccountRepository.playlistSongs(
                            browseId.removePrefix("account:playlist:")
                        )
                    browseId.startsWith("account:group:") ->
                        MusicAccountRepository.groupSongs(browseId)
                    else -> Result.failure(IllegalArgumentException("Unknown account shelf"))
                }
            }
            result.fold(
                onSuccess = { songs ->
                    _state.update {
                        if (it.detail.browseId != browseId) it
                        else it.copy(
                            detail = it.detail.copy(loading = false, songs = songs)
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        if (it.detail.browseId != browseId) it
                        else it.copy(
                            detail = it.detail.copy(
                                loading = false,
                                error = friendlyMusicError(error, text(R.string.music_error_page))
                            )
                        )
                    }
                }
            )
        }
    }

    fun downloadDetail() {
        val detail = _state.value.detail
        if (!detail.open || detail.loading || detail.preparingDownload) return
        detailMoreJob?.cancel()
        val request = detail.copy(loadingMore = false, preparingDownload = true, downloadError = null)
        _state.update { it.copy(detail = request) }
        val downloads = MusicDownloads
        viewModelScope.launch {
            val result = try {
                val all = request.artist?.takeUnless { it.allSongsLoaded }?.allSongsId
                    ?.let { withContext(Dispatchers.IO) { YtMusicRepository.browseSongs(it) }.getOrThrow() }
                val songs = downloads.downloadAll(
                    all?.songs ?: request.songs, if (all != null) all.continuation else request.continuation,
                    musicFolder(request.browseId, request.title, request.type == BrowseType.ALBUM)
                ).await()
                request.copy(songs = songs, continuation = null, preparingDownload = false,
                    artist = request.artist?.copy(allSongsLoaded = true),
                    downloadError = downloads.state.value.error)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                request.copy(preparingDownload = false, downloadError = text(R.string.music_dl_collection_error))
            }
            // Back, a retry or another album may have replaced this exact page.
            _state.update { if (it.detail === request) it.copy(detail = result) else it }
        }
    }

    fun loadMoreDetail() {
        val current = _state.value.detail
        if (current.browseId.startsWith("account:")) return
        val token = current.continuation ?: return
        if (current.loading || current.loadingMore || current.preparingDownload || !current.open) return
        detailMoreJob?.cancel()
        detailMoreJob = viewModelScope.launch {
            _state.update { it.copy(detail = it.detail.copy(loadingMore = true)) }
            val result = withContext(Dispatchers.IO) { YtMusicRepository.moreSongs(token) }
            result.fold(
                onSuccess = { page ->
                    _state.update {
                        it.copy(
                            detail = it.detail.copy(
                                loadingMore = false,
                                songs = it.detail.songs + page.songs,
                                continuation = page.continuation
                            )
                        )
                    }
                },
                onFailure = {
                    _state.update { it.copy(detail = it.detail.copy(loadingMore = false)) }
                }
            )
        }
    }

    /** The pages under the open one: an album opened from an artist goes back to the artist. */
    private val detailsBelow = ArrayDeque<MusicDetailState>()

    private fun rememberDetail(next: String) {
        val now = _state.value.detail
        if (!now.open || now.loading || now.error != null || now.browseId == next) return
        detailsBelow.addLast(now.copy(loadingMore = false, preparingDownload = false, artist = now.artist?.copy(loadingShelf = null)))
        if (detailsBelow.size > 20) detailsBelow.removeFirst()
    }

    /** Back to the page this one was opened from, if any. */
    fun closeDetail() {
        detailJob?.cancel()
        detailMoreJob?.cancel()
        _state.update { it.copy(detail = detailsBelow.removeLastOrNull() ?: MusicDetailState()) }
    }

    fun closeAllDetails() {
        detailsBelow.clear()
        closeDetail()
    }

    /** Shows a shelf of the artist in full, or as a row again. */
    fun toggleArtistShelf(shelf: HomeShelf) {
        val page = _state.value.detail
        val artist = page.artist ?: return
        if (artist.loadingShelf != null) return
        fun change(edit: (MusicDetailState, ArtistDetails) -> MusicDetailState) = _state.update {
            val details = it.detail.artist
            if (it.detail.browseId != page.browseId || details == null) it else it.copy(detail = edit(it.detail, details))
        }
        if (shelf.title in artist.openShelves) {
            change { detail, details -> detail.copy(artist = details.copy(openShelves = details.openShelves - shelf.title)) }
            return
        }
        val more = shelf.moreBrowseId
        if (more == null) {
            change { detail, details -> detail.copy(artist = details.copy(openShelves = details.openShelves + shelf.title)) }
            return
        }
        change { detail, details -> detail.copy(artist = details.copy(loadingShelf = shelf.title)) }
        detailMoreJob = viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { YtMusicRepository.shelfItems(more, shelf.moreParams) }.getOrNull().orEmpty()
            change { detail, details ->
                detail.copy(
                    // Without an answer the shelf still opens, and the next tap asks again.
                    sections = if (items.isEmpty()) detail.sections
                    else detail.sections.map { if (it.title == shelf.title) it.copy(items = items, moreBrowseId = null) else it },
                    artist = details.copy(loadingShelf = null, openShelves = details.openShelves + shelf.title),
                )
            }
        }
    }

    /** Plays the open page's songs in a random order; on an artist's page all of the artist's songs. */
    fun shuffleDetail() = playWholeDetail { it.shuffled() to 0 }

    /** YouTube Music's own mix of the artist and artists like them. */
    fun mixDetail() {
        val radio = _state.value.detail.artist?.radio ?: return
        viewModelScope.launch {
            val songs = withContext(Dispatchers.IO) { YtMusicRepository.watchQueue(radio) }.getOrNull().orEmpty()
            if (songs.isEmpty()) shuffleDetail() else MusicPlayer.playQueue(songs, 0)
        }
    }

    private fun playWholeDetail(order: (List<Song>) -> Pair<List<Song>, Int>) {
        val detail = _state.value.detail
        val more = detail.artist?.takeUnless { it.allSongsLoaded }?.allSongsId
        if (more == null) {
            if (detail.songs.isNotEmpty()) order(detail.songs).let { (songs, at) -> MusicPlayer.playQueue(songs, at) }
            return
        }
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { YtMusicRepository.browseSongs(more) }.getOrNull()?.songs.orEmpty()
            val songs = (detail.songs + all).distinctBy { it.videoId }
            if (songs.isNotEmpty()) order(songs).let { (list, at) -> MusicPlayer.playQueue(list, at) }
        }
    }

    // ---- explore ----

    fun loadExplore() {
        exploreJob?.cancel()
        exploreJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    explore = it.explore.copy(
                        loading = true,
                        extrasLoading = true,
                        error = null
                    )
                )
            }
            val (result, releases, charts) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val moods = async { YtMusicRepository.moodAndGenres() }
                    val newReleases = async { YtMusicRepository.newReleases().getOrNull().orEmpty() }
                    val chartShelves = async { YtMusicRepository.charts().getOrNull().orEmpty() }
                    Triple(moods.await(), newReleases.await(), chartShelves.await())
                }
            }
            result.fold(
                onSuccess = { sections ->
                    _state.update {
                        it.copy(
                            explore = it.explore.copy(
                                loading = false,
                                extrasLoading = false,
                                sections = sections,
                                releases = releases,
                                charts = charts,
                                error = null
                            )
                        )
                    }
                    persistFeedCache()
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            explore = it.explore.copy(
                                loading = false,
                                extrasLoading = false,
                                releases = releases,
                                charts = charts,
                                error = if (releases.isEmpty() && charts.isEmpty()) {
                                    friendlyMusicError(error, text(R.string.music_error_explore))
                                } else {
                                    null
                                }
                            )
                        )
                    }
                    if (releases.isNotEmpty() || charts.isNotEmpty()) persistFeedCache()
                }
            )
        }
    }

    fun openMood(mood: MoodGenre) {
        moodJob?.cancel()
        _state.update {
            it.copy(
                explore = it.explore.copy(
                    selected = mood,
                    selectedLoading = true,
                    selectedShelves = emptyList(),
                    selectedError = null
                )
            )
        }
        moodJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                YtMusicRepository.moodGenreShelves(mood.browseId, mood.params)
            }
            result.fold(
                onSuccess = { shelves ->
                    _state.update {
                        if (it.explore.selected?.browseId != mood.browseId) it
                        else it.copy(
                            explore = it.explore.copy(
                                selectedLoading = false,
                                selectedShelves = shelves.filter { shelf -> shelf.items.isNotEmpty() }
                            )
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        if (it.explore.selected?.browseId != mood.browseId) it
                        else it.copy(
                            explore = it.explore.copy(
                                selectedLoading = false,
                                selectedError = friendlyMusicError(error, text(R.string.music_error_category))
                            )
                        )
                    }
                }
            )
        }
    }

    fun closeMood() {
        moodJob?.cancel()
        _state.update {
            it.copy(
                explore = it.explore.copy(
                    selected = null,
                    selectedShelves = emptyList(),
                    selectedError = null
                )
            )
        }
    }

    // ---- playback helpers ----

    /** Plays a song card and the rest of the row or list it came from. */
    fun play(items: List<Song>, startIndex: Int) {
        MusicPlayer.playQueue(items, startIndex)
    }

    /** Plays a card of a row the app made; what was just heard is left out of what follows. */
    fun playMix(items: List<Song>, startIndex: Int) {
        MusicPlayer.playMix(items, startIndex)
    }

    fun playShelfItem(shelf: HomeShelf, itemIndex: Int) {
        val songs = shelf.items.mapNotNull { item ->
            item.videoId?.let { id ->
                Song(
                    videoId = id,
                    title = item.title,
                    artist = tidyArtist(item.subtitle),
                    thumbnailUrl = item.thumbnailUrl,
                    isVideo = item.isVideo
                )
            }
        }
        if (songs.isEmpty()) return
        val clicked = shelf.items.getOrNull(itemIndex) ?: return
        val start = songs.indexOfFirst { it.videoId == clicked.videoId }.coerceAtLeast(0)
        MusicPlayer.playMix(songs, start)
    }

    /** Plays the whole detail page from [startIndex]. */
    fun playDetail(startIndex: Int) {
        val detail = _state.value.detail
        if (detail.songs.isEmpty()) return
        playWholeDetail { it to startIndex }
    }
    private fun persistFeedCache() {
        val state = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            MusicFeedCache.save(
                context = context,
                home = state.home.shelves,
                explore = state.explore.sections,
                account = state.home.account,
                releases = state.explore.releases,
                charts = state.explore.charts
            )
        }
    }

}
