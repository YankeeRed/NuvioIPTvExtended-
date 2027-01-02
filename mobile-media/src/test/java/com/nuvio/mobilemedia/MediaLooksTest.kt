package com.nuvio.mobilemedia

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.WatchTarget
import com.nuvio.mobilemedia.music.ArtistActions
import com.nuvio.mobilemedia.music.MusicLyricsRepository
import com.nuvio.mobilemedia.music.MusicLyricsViewModel
import com.nuvio.mobilemedia.music.MusicPlay
import com.nuvio.mobilemedia.music.MusicStatsPage
import com.nuvio.mobilemedia.music.MusicVideoActions
import com.nuvio.mobilemedia.music.MusicVideoContent
import com.nuvio.mobilemedia.music.NowPlayingActions
import com.nuvio.mobilemedia.music.NowPlayingContent
import com.nuvio.mobilemedia.music.NowPlayingPanel
import com.nuvio.mobilemedia.music.SongDownloadState
import com.nuvio.mobilemedia.music.ArtistDetails
import com.nuvio.mobilemedia.music.SongLinks
import com.nuvio.mobilemedia.music.YourArtistSongs
import com.nuvio.mobilemedia.music.keptSongs
import com.nuvio.mobilemedia.music.mergeLiked
import com.nuvio.mobilemedia.music.pageIdOf
import com.nuvio.mobilemedia.music.songsBy
import com.nuvio.mobilemedia.music.MusicDetailScreen
import com.nuvio.mobilemedia.music.MusicDetailState
import com.nuvio.mobilemedia.music.latestRelease
import com.nuvio.mobilemedia.music.AccountTaste
import com.nuvio.mobilemedia.music.GeminiPicksProblem
import com.nuvio.mobilemedia.music.GeminiPicksRow
import com.nuvio.mobilemedia.music.GeminiPicksState
import com.nuvio.mobilemedia.music.LocalTrackMenu
import com.nuvio.mobilemedia.music.MusicLibraryScreen
import com.nuvio.mobilemedia.music.SavedLibraryItem
import com.nuvio.mobilemedia.music.StoredSong
import com.nuvio.mobilemedia.music.MusicPlayerStore
import com.nuvio.mobilemedia.music.MusicRuntime
import com.nuvio.mobilemedia.music.MusicTheme
import com.nuvio.mobilemedia.music.MusicTrackRow
import com.nuvio.mobilemedia.youtube.AccountScope
import com.nuvio.mobilemedia.youtube.FeedGrid
import com.nuvio.mobilemedia.youtube.LocalVideoMenu
import com.nuvio.mobilemedia.youtube.YouTubeAccountState
import com.nuvio.mobilemedia.youtube.YtAccount
import com.nuvio.mobilemedia.youtube.YtItem
import com.nuvio.mobilemedia.youtube.YtItemMenu
import com.nuvio.mobilemedia.youtube.YtKind
import com.nuvio.mobilemedia.youtube.YtPlaylistRow
import com.nuvio.mobilemedia.youtube.YtTab
import com.nuvio.mobilemedia.youtube.YtUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Music and NuTube pages drawn with made-up songs and videos. The check can print the pictures. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MediaLooksTest {
    @get:Rule
    val compose = createComposeRule()

    private val shades = listOf(0xFF7E57C2, 0xFF26A69A, 0xFFEF6C00, 0xFF5C6BC0, 0xFFD81B60, 0xFF43A047).map { it.toInt() }

    @Before
    fun fakeCovers() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(app).components {
            add(Interceptor { chain ->
                SuccessResult(ColorImage(shades[Math.floorMod(chain.request.data.hashCode(), shades.size)]), chain.request)
            })
        }.build())
    }

    @After
    fun reset() {
        SingletonImageLoader.reset()
        MusicRuntime::class.java.getDeclaredField("current").apply { isAccessible = true }.set(null, null)
    }

    /** The test machine has no Android key store: the logins of Music are read from plain (empty) files here. */
    private fun plainKeys(runtime: MusicRuntime) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = runtime.musicSecurePreferences
        store::class.java.getDeclaredField("opened").apply { isAccessible = true }.set(store, object : HashMap<String, android.content.SharedPreferences>() {
            override fun get(key: String): android.content.SharedPreferences = app.getSharedPreferences(key, 0)
        })
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        MaterialTheme(darkColorScheme(
            primary = Color(0xFF4DD0B5), onPrimary = Color(0xFF00382D), background = Color(0xFF0B0F0F), surface = Color(0xFF141A1A),
            surfaceVariant = Color(0xFF232B2B), onBackground = Color(0xFFF1F5F4), onSurface = Color(0xFFF1F5F4), onSurfaceVariant = Color(0xFFA9B5B3),
        )) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) { content() }
            }
        }
    }

    private val songs = listOf("Neon Harbour" to "The Paper Boats", "Slow Train Home" to "Mira Vale", "Glass Garden" to "Odd Lanterns",
        "Every Little Signal" to "Mira Vale", "Midnight Bakery" to "Copper & Pine", "Long Way Round" to "The Paper Boats", "Low Tide" to "Fern Atlas")
        .mapIndexed { i, (title, artist) -> Song("song$i", title, artist, "https://example.com/$i.jpg", durationText = "3:4$i") }

    @Test
    fun queue() {
        MusicRuntime.attach(1, AccountScope(Any()))
        var asked: Song? = null
        show { MusicTheme {
            MediaHeader("Queue", {})
            Queue(MusicPlayerStore.State(song = songs[1], queue = songs, index = 1, durationMs = 224_000, positionMs = 81_000,
                sleepTimerMinutes = 30, sleepTimerRemainingMs = 1_500_000)) { asked = it }
        } }
        compose.onNodeWithText("Up next").assertIsDisplayed()
        compose.onNodeWithText("Glass Garden").assertIsDisplayed()
        picture("music-queue")
        compose.onAllNodesWithContentDescription("Song options").onFirst().performClick()
        assertEquals("Slow Train Home", asked?.title)
    }

    @Test
    fun libraryListsTheArtistsOfLikedSongs() {
        MusicRuntime.attach(1, AccountScope(Any()))
        fun song(id: Int, title: String, artist: String) = Song("lib$id", title, artist, "https://example.com/l$id.jpg", "3:20")
        val videos = listOf(song(8, "Harbour walk, episode 4", "Door Workshop"), song(9, "A long evening", "Whatever").copy(durationText = "18:27"))
        val liked = videos + listOf(song(1, "Night Drive", "Neon Harbour"), song(2, "Last Light", "Paper Lanterns"), song(3, "Signals", "Neon Harbour"),
            song(4, "Undertow", "The Quiet Miles"), song(5, "Glass", "Mara Vale"))
        val taste = AccountTaste(
            history = listOf(StoredSong("h1", "Embers", "Coastline Radio", "https://example.com/h1.jpg")),
            links = mapOf("lib3" to SongLinks(artistId = "UCnh")),
            lists = mapOf("PLv" to com.nuvio.mobilemedia.music.AccountListSongs(emptyList(), 1L, 1, 1), "PLm" to com.nuvio.mobilemedia.music.AccountListSongs(emptyList(), 1L, 0, 0)),
            followed = listOf(SavedLibraryItem("UC1", "Iron Meadow", thumbnailUrl = "https://example.com/a1.jpg")),
        )
        var opened = ""
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            MusicLibraryScreen(
                liked = emptyList(), recents = emptyList(), playlists = emptyList(), accountName = "You", accountLiked = liked,
                accountPlaylists = listOf("LL" to "Liked videos", "WL" to "Watch later", "PLv" to "Monster movie", "PLm" to "Road trip")
                    .map { com.nuvio.mobilemedia.music.MusicAccountPlaylist(it.first, it.second, null) }, accountTaste = taste, accountLoading = false, onRefreshAccount = {}, onSignIn = {},
                onPlay = { _, _ -> }, onOpenAccountPlaylist = {}, onOpenPlaylist = {}, onCreatePlaylist = {},
                onOpenAlbum = { _, _, _, _ -> }, onOpenArtist = { id, name, _ -> opened = "$name $id" }, onOpenDownloaded = {},
            )
        } } }
        // The account's videos are no music: not their lists, nor who made them.
        compose.onNodeWithText("Road trip").performScrollTo().assertIsDisplayed()
        listOf("Liked videos", "Watch later", "Monster movie", "Whatever", "Door Workshop").forEach { compose.onAllNodesWithText(it).assertCountEquals(0) }
        // Among everything there are artists, not their albums as well: each of those opens the same kind of page.
        compose.onNodeWithText("Neon Harbour").performScrollTo().performClick()
        assertEquals("Neon Harbour UCnh", opened)
        compose.onAllNodesWithText("Album ·", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Artists").performClick()
        listOf("Neon Harbour", "Iron Meadow", "Coastline Radio", "2 songs").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("music-artists")
        compose.onNodeWithText("Neon Harbour").performClick()
        // Followed or not: the artist's page opens, by its id when one of the songs names it.
        assertEquals("Neon Harbour UCnh", opened)
        compose.onNodeWithText("Mara Vale").performClick()
        assertEquals("Mara Vale ", opened)
    }

    @Test
    fun yourSongsByAnArtistAreOnePageAway() {
        MusicRuntime.attach(1, AccountScope(Any()))
        fun song(id: String, title: String, artist: String) = Song(id, title, artist, "https://example.com/$id.jpg", "3:20")
        val liked = mergeLiked(emptyList(), listOf(song("1", "Night Drive", "Neon Harbour"), song("2", "Glass", "Mara Vale"), song("3", "Nova", "N. Harbour")), emptySet())
        val all = keptSongs(liked, listOf(song("4", "Embers", "Neon Harbour"), song("1", "Night Drive", "Neon Harbour")), emptyList(), mapOf("3" to SongLinks(artistId = "UCnh")))
        val mine = songsBy(all, "NEON HARBOUR", "UCnh")
        assertEquals(listOf("Night Drive", "Nova", "Embers"), mine.map { it.song.title })
        assertEquals("", pageIdOf(listOf(song("5", "Duet", "Neon Harbour & Mara Vale").copy(artistId = "UCguest"))))
        var list by mutableStateOf(false)
        val offline = MusicDetailState(open = true, browseId = "UCnh", title = "Neon Harbour", type = BrowseType.ARTIST, thumbnailUrl = "https://example.com/a2.jpg", error = "No connection")
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            if (list) YourArtistSongs("Neon Harbour", offline.thumbnailUrl, mine, { list = false }) { _, _ -> }
            else MusicDetailScreen(offline, {}, {}, {}, { _, _ -> }, {}, {}, yours = mine.map { it.song }, artistActions = ArtistActions(onOpenYours = { list = true }))
        } } }
        compose.onNodeWithText("3 songs by Neon Harbour in your library").performClick()
        compose.onNodeWithText("Night Drive").assertIsDisplayed()
        picture("music-artist-songs")
    }

    @Test
    fun artistPageShowsAlbumsAndTheArtist() {
        MusicRuntime.attach(1, AccountScope(Any()))
        fun item(title: String, about: String, id: String, video: Boolean = false) =
            ShelfItem(title, about, "https://example.com/$id.jpg", if (video) id else null, if (video) null else id, video)
        val albums = HomeShelf("Albums", listOf(item("Open Water", "2025", "MPREa1"), item("Lanterns", "2022", "MPREa2"), item("First Light", "2019", "MPREa3")))
        val state = MusicDetailState(
            open = true, browseId = "UCx", title = "Neon Harbour", type = BrowseType.ARTIST, thumbnailUrl = "https://example.com/a2.jpg", songs = songs,
            description = "Neon Harbour started in a garage by the sea and still write every song together. ".repeat(6),
            sections = listOf(albums, HomeShelf("Singles & EPs", listOf(item("Tide", "Single • 2026", "MPREs1"), item("Signals", "Single • 2024", "MPREs2"))),
                HomeShelf("Fans might also like", listOf(item("Paper Lanterns", "", "UCa"), item("Mara Vale", "", "UCb"), item("Iron Meadow", "", "UCc")))),
            artist = ArtistDetails("3.4M monthly audience", "1.2M subscribers", "VLall", radio = WatchTarget("RDx")),
        )
        assertEquals("Tide", latestRelease(state.sections)?.title)
        var now by mutableStateOf(state)
        var opened = ""
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            MusicDetailScreen(now, {}, {}, {}, { shelf, i -> opened = shelf.items[i].title }, {}, {}, yours = songs.take(2))
        } } }
        compose.onNodeWithText("Latest release").assertIsDisplayed()
        picture("music-artist-page")
        compose.onNodeWithText("Latest release").performClick()
        assertEquals("Tide", opened)
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("Popular songs"))
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("About Neon Harbour"))
        compose.onNodeWithText("Read more").performScrollTo().assertIsDisplayed()
        picture("music-artist-page-2")
        now = state.copy(artist = state.artist!!.copy(openShelves = setOf("Albums")))
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("First Light"))
        compose.onNodeWithText("First Light").assertIsDisplayed()
        now = MusicDetailState(open = true, browseId = "MPREa1", title = "Open Water", subtitle = "Neon Harbour • 2025", type = BrowseType.ALBUM,
            thumbnailUrl = "https://example.com/a1.jpg", songs = songs)
        compose.onNodeWithText("Album • Neon Harbour • 2025").assertIsDisplayed()
        picture("music-album-page")
    }

    @Test
    fun geminisRowShowsItsSongsOrWhatItNeeds() {
        var asked = 0
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            GeminiPicksRow(GeminiPicksState(songs), {}, { asked++ }) {}
            GeminiPicksRow(GeminiPicksState(problem = GeminiPicksProblem.KEY), {}, {}) {}
        } } }
        picture("music-gemini")
        compose.onNodeWithText("New picks").performClick()
        assertEquals(1, asked)
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun songRowsHaveAMenuButton() {
        val asked = mutableListOf<String>()
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides { asked += it.title }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                songs.forEachIndexed { i, song -> MusicTrackRow(song, i, i == 1, i == 1, {}, compact = true) }
            }
        } } }
        picture("music-songs")
        compose.onAllNodesWithContentDescription("Song options").onFirst().performClick()
        assertEquals(listOf("Neon Harbour"), asked)
    }

    private fun video(i: Int, title: String, author: String) = YtItem(YtKind.VIDEO, "video$i", title, author,
        thumbnail = "https://example.com/v$i.jpg", badge = "12:0$i", isLive = false, channelId = null, percentWatched = if (i == 0) 40 else 0,
        source = YouTubeMediaItem.fromIds("video$i", null))

    @Test
    fun videoFeed() {
        var asked: YtItem? = null
        var place = ""
        show { CompositionLocalProvider(LocalVideoMenu provides { asked = it }) {
            Column {
            MediaHeader("Free-Tube", {}) { MediaIconButton(MediaIcons.Account, "Account") {}; MediaIconButton(MediaIcons.Settings, "Settings") {} }
            MediaTabRow { listOf("Home", "Live", "Music", "Gaming", "News", "Sports").forEachIndexed { i, tab -> MediaChip(tab, i == 0) {} } }
            Box(Modifier.weight(1f)) { FeedGrid(YtUiState(loading = false, grid = listOf(video(0, "How a lighthouse keeper spends a winter alone", "Coastline • 1.2M views • 3 days ago"),
                video(1, "I rebuilt a 1970s synth from parts", "Bench Notes • 88K views • 1 week ago"))), false, { null }, {}, {}) }
            SectionRow(tubeTabs(YtTab.entries, TubeSection.HOME)) { place = it }
            }
        } }
        picture("nutube-feed")
        compose.onAllNodesWithContentDescription("More options").onFirst().performClick()
        assertEquals("video0", asked?.videoId)
        compose.onNodeWithText("Library").performClick()
        assertEquals("LIBRARY", place)
    }

    @Test
    fun theFeedsAreSpreadOverTheBottomRow() {
        assertEquals(TubeSection.entries, tubeSections(YtTab.entries))
        YtTab.entries.forEach { assertEquals(true, it in sectionOf(it).feeds) }
        // Feeds switched off in Settings: Search and Library stay.
        assertEquals(listOf(TubeSection.HOME, TubeSection.SEARCH, TubeSection.LIBRARY), tubeSections(listOf(YtTab.GAMING, YtTab.NEWS)))
        assertEquals(YtTab.GAMING, TubeSection.HOME.opensOn(listOf(YtTab.GAMING, YtTab.NEWS)))
        assertEquals(null, TubeSection.LIBRARY.opensOn(listOf(YtTab.GAMING)))
    }

    @Test
    fun importsAreInTheMusicSettings() {
        plainKeys(MusicRuntime.attach(1, AccountScope(Any())))
        show { MusicOptions(appSwitches = false) }
        compose.onNodeWithText("Imports").assertIsDisplayed()
        picture("music-settings")
        compose.onNodeWithText("Imports").performClick()
        compose.onNodeWithText("From Spotify").assertIsDisplayed()
    }

    @Test
    fun videoMenu() {
        val acts = mutableListOf<VideoMenuAction>()
        show { MusicTheme { Column {
            VideoMenuRows(YtItemMenu(video(0, "How a lighthouse keeper spends a winter alone", "Coastline").copy(channelId = "c"), signedIn = true,
                subscribed = false, playlists = listOf(YtPlaylistRow("1", "Sea stories", true), YtPlaylistRow("2", "For the train", false))),
                {}, { acts += it }, {}, {})
        } } }
        picture("nutube-menu")
        compose.onNodeWithText("Watch later").performClick()
        compose.onNodeWithText("Not interested").performClick()
        assertEquals(listOf(VideoMenuAction.WatchLater, VideoMenuAction.NotInterested), acts)
    }

    @Test
    fun signIn() {
        show {
            MediaHeader("Account", {})
            AccountPage(YouTubeAccountState(signedIn = true, checked = true, accounts = listOf(YtAccount(1, "Sam", "sam@example.com", null, true),
                YtAccount(2, "Family", null, null, false)), code = "ABCD-EFGH"), "Free-Tube", {}, {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("ABCD-EFGH").assertIsDisplayed()
        picture("nutube-account")
    }

    @Test
    fun emptyPageSaysWhatToDo() {
        var signIn = false
        show { MediaNotice(MediaIcons.Account, "Sign in to see this page", "Your subscriptions show up here.", "Sign in") { signIn = true } }
        picture("nutube-signin")
        compose.onNodeWithText("Sign in").performClick()
        assertEquals(true, signIn)
    }

    /** A page that fills the screen, without the side margins. */
    private fun showFull(content: @Composable () -> Unit) = compose.setContent {
        MaterialTheme(darkColorScheme(primary = Color.White, onPrimary = Color.Black)) { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) { Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0E))) { content() } } } }
    }

    private val playing = MusicPlayerStore.State(
        song = songs[1].copy(title = "The Final Episode (Let's Change the Channel)", artist = "Asking Alexandria"), queue = songs, index = 1,
        playbackSource = "YouTube", audioCodec = "opus", audioSampleRateHz = 48_000, positionMs = 81_000, durationMs = 224_000, shuffle = true, videoSong = songs[2])
    private val words = MusicLyricsViewModel.State.Ready(MusicLyricsRepository.Lyrics("test", listOf("Walking down the empty road tonight",
        "Every window has a different light", "Tell me where the river goes", "We are never coming home again", "Hold the lantern closer to me", "Until the morning finds us")
        .mapIndexed { i, text -> LyricLine(60_000L + i * 8_000L, text) }, mayBeOff = true))

    @Test
    fun nowPlayingUpright() {
        MusicRuntime.attach(1, AccountScope(Any()))
        var liked = 0
        showFull { NowPlayingContent(playing, liked = true, download = SongDownloadState(progress = 0.4f), lyrics = words, actions = NowPlayingActions(like = { liked++ })) }
        listOf("Lyrics", "Radio", "Save", "1:21", "3:44", "Asking Alexandria", "Glass Garden").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("player-upright")
        compose.onNodeWithContentDescription("Liked").performClick()
        assertEquals(1, liked)
    }

    private val episodes = listOf(
        Song("e1", "The lighthouse keeper who never left", "Salt and Stories", "https://example.com/p1.jpg", "52:10", isEpisode = true),
        Song("e2", "What the tide brought back", "Salt and Stories", "https://example.com/p2.jpg", "1:04:00", isEpisode = true),
        Song("e3", "A map without a north", "Salt and Stories", "https://example.com/p3.jpg", "38:00", isEpisode = true),
    )

    @Test
    fun podcastPageAndPlayer() {
        MusicRuntime.attach(1, AccountScope(Any()))
        com.nuvio.mobilemedia.music.MusicEpisodes.note(episodes[0], 1_500_000L, 3_130_000L)
        com.nuvio.mobilemedia.music.MusicEpisodes.mark(episodes[2], true)
        val show = MusicDetailState(open = true, browseId = "MPSPPL1", title = "Salt and Stories", subtitle = "Harbour Radio", type = BrowseType.PODCAST,
            thumbnailUrl = "https://example.com/p1.jpg", songs = episodes)
        var speed = 1.5f
        var player by mutableStateOf(false)
        showFull {
            if (!player) MusicDetailScreen(show, {}, {}, {}, { _, _ -> }, {}, {})
            else NowPlayingContent(playing.copy(song = episodes[0], queue = episodes, index = 0, videoSong = episodes[0], positionMs = 1_500_000, durationMs = 3_130_000, shuffle = false),
                false, SongDownloadState(), MusicLyricsViewModel.State.Idle, speed = speed, actions = NowPlayingActions(speed = { speed = it }))
        }
        listOf("Follow", "27 min left", "Played").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("podcast-page")
        player = true
        listOf("Sound", "Video", "1.5×").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Forward 30 seconds").assertIsDisplayed()
        picture("podcast-player")
        compose.onNodeWithText("1.5×").performClick()
        compose.onNodeWithText("2×").performClick()
        assertEquals(2f, speed)
    }

    @Test
    fun podcastsInTheLibrary() {
        MusicRuntime.attach(1, AccountScope(Any()))
        com.nuvio.mobilemedia.music.MusicEpisodes.note(episodes[1], 900_000L, 3_840_000L)
        com.nuvio.mobilemedia.music.MusicLibrary.toggleShow(SavedLibraryItem("MPSPPL1", "Salt and Stories", thumbnailUrl = "https://example.com/p1.jpg"))
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            MusicLibraryScreen(
                liked = emptyList(), recents = emptyList(), playlists = emptyList(), accountName = "You", accountLiked = songs, accountPlaylists = emptyList(),
                accountTaste = AccountTaste(), accountLoading = false, onRefreshAccount = {}, onSignIn = {}, onPlay = { _, _ -> }, onOpenAccountPlaylist = {}, onOpenPlaylist = {},
                onCreatePlaylist = {}, onOpenAlbum = { _, _, _, _ -> }, onOpenArtist = { _, _, _ -> }, onOpenDownloaded = {}, likesWhole = false,
            )
        } } }
        compose.onAllNodesWithText("Import from Spotify").assertCountEquals(0)
        compose.onNodeWithText("Podcasts").performScrollTo().performClick()
        listOf("Continue listening", "What the tide brought back", "Podcasts you follow", "Salt and Stories").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("library-podcasts")
    }

    @Test
    fun spotifyImport() {
        MusicRuntime.attach(1, AccountScope(Any()))
        fun song(id: String, title: String, artist: String) = StoredSong(id, title, artist, "https://example.com/$id.jpg", "3:20")
        val job = com.nuvio.mobilemedia.music.ImportJob("j", "Road trip", List(40) { com.nuvio.mobilemedia.music.ImportSong(
            com.nuvio.mobilemedia.music.ImportTrack("Song $it", "Neon Harbour"), com.nuvio.mobilemedia.music.ImportState.FOUND, song("s$it", "Song $it", "Neon Harbour")) } +
            com.nuvio.mobilemedia.music.ImportSong(com.nuvio.mobilemedia.music.ImportTrack("Glass", "Mara Vale"), com.nuvio.mobilemedia.music.ImportState.UNSURE,
                choices = listOf(song("g1", "Glass (Live)", "Mara Vale"), song("g2", "Glass", "Paper Lanterns"))))
        var picked = ""
        var account by mutableStateOf(com.nuvio.mobilemedia.music.SpotifyState())
        var links = ""
        show { MusicTheme { com.nuvio.mobilemedia.music.MusicImportContent(account, com.nuvio.mobilemedia.music.SpotifyState(), com.nuvio.mobilemedia.music.ImportStatus(listOf(job)), null,
            com.nuvio.mobilemedia.music.ImportActions(pick = { _, track, song -> picked = "${track.title} ${song?.videoId}" }, links = { links = it })) } }
        compose.onNodeWithText("40 of 41 songs found").assertIsDisplayed()
        picture("spotify-import")
        compose.onNodeWithText("Songs to check: 1").performClick()
        compose.onNodeWithText("Mara Vale · Not sure").performClick()
        compose.onNodeWithText("Glass (Live)").performClick()
        assertEquals("Glass g1", picked)
        val page = compose.onAllNodes(hasScrollToIndexAction()).onFirst()
        page.performScrollToNode(hasText("Link, or several under each other"))
        compose.onNodeWithText("Link, or several under each other").performTextInput("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
        page.performScrollToNode(hasText("Import"))
        compose.onNodeWithText("Import").performClick()
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", links)
        page.performScrollToNode(hasText("Other ways"))
        compose.onNodeWithText("Other ways").performClick()
        page.performScrollToNode(hasText("Pick files"))
        account = com.nuvio.mobilemedia.music.SpotifyState(signedIn = true, missed = listOf("Harbour Radio"), lists = listOf(
            com.nuvio.mobilemedia.music.SpotifyList("1", "Gym", null, "https://example.com/g.jpg"), com.nuvio.mobilemedia.music.SpotifyList("2", "Late night", null, "https://example.com/n.jpg"),
            com.nuvio.mobilemedia.music.SpotifyList("3", "Salt and Stories", null, "https://example.com/p1.jpg", show = true, by = "Shoreline Audio")))
        page.performScrollToNode(hasText("Salt and Stories"))
        compose.onNodeWithText("Salt and Stories").performClick()
        page.performScrollToNode(hasText("Import 1 chosen"))
        picture("spotify-lists")
    }

    private fun concert(id: String, band: String, place: String, date: String) =
        com.nuvio.mobilemedia.music.ArchiveShow(id, "$band Live at $place on $date", band, date, "https://example.com/$id.jpg")
    private fun archiveSong(key: String, title: String, seconds: Int, vararg forms: com.nuvio.mobilemedia.music.ArchiveFormat) =
        com.nuvio.mobilemedia.music.ArchiveTrack(key, title, seconds, forms.map { com.nuvio.mobilemedia.music.ArchiveFile("$key.${it.name}", it, if (it.lossless) 870 else 192, 1_000) })

    @Test
    fun internetArchivePages() {
        MusicRuntime.attach(1, AccountScope(Any()))
        val shows = listOf(concert("c1", "Neon Harbour", "Barton Hall", "1977-05-08"), concert("c2", "Mara Vale", "The Saint", "2017-08-29"), concert("c3", "Paper Lanterns", "Red Rocks", "2023-05-12"))
        val bands = listOf("Neon Harbour", "Mara Vale").map { com.nuvio.mobilemedia.music.ArchiveShow(it, it, "", "", "https://example.com/$it.jpg", "collection", 420) }
        fun list(shows: List<com.nuvio.mobilemedia.music.ArchiveShow>) = com.nuvio.mobilemedia.music.ArchiveList(shows, loading = false)
        val flac = com.nuvio.mobilemedia.music.ArchiveFormat.FLAC
        val mp3 = com.nuvio.mobilemedia.music.ArchiveFormat.MP3
        val album = com.nuvio.mobilemedia.music.ArchiveAlbum(shows[0], listOf(archiveSong("t01", "Glass Garden", 329, flac, mp3), archiveSong("t02", "Lantern Road", 419, flac, mp3)))
        val songs = album.tracks.map { com.nuvio.mobilemedia.music.ArchiveRead.song(album.show, it, it.pick(true)) }
        var searched = ""
        var opened = ""
        var played = -1
        var page by mutableStateOf(0)
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            when (page) {
                0 -> com.nuvio.mobilemedia.music.ArchiveStartContent(com.nuvio.mobilemedia.music.ArchiveStart(list(shows), list(bands), com.nuvio.mobilemedia.music.ArchiveList(loading = false, failed = true)),
                    com.nuvio.mobilemedia.music.ArchiveAccount("Harbour fan", "harbour_fan", "a", "b"), com.nuvio.mobilemedia.music.ArchiveQuality.AUTO, null,
                    com.nuvio.mobilemedia.music.ArchiveActions(search = { searched = it }, open = { opened = it.id }))
                1 -> com.nuvio.mobilemedia.music.ArchiveListContent(list(shows), "", bands[0], false, com.nuvio.mobilemedia.music.ArchiveActions(open = { opened = it.id }))
                2 -> com.nuvio.mobilemedia.music.ArchiveShowContent(shows[0], Result.success(album), songs, songs[1].videoId, true, true, com.nuvio.mobilemedia.music.ArchiveActions(play = { _, index -> played = index }))
                else -> com.nuvio.mobilemedia.music.ArchiveSignInContent(com.nuvio.mobilemedia.music.ArchiveAccount(), false, com.nuvio.mobilemedia.music.ArchiveSignIn.WRONG_PASSWORD, {}, {}) { _, _ -> }
            }
        } } }
        compose.onNodeWithText("Harbour fan").assertIsDisplayed()
        picture("archive-start")
        compose.onNodeWithText("Barton Hall", substring = true).performClick()
        assertEquals("c1", opened)
        page = 1
        compose.onNodeWithText("420 recordings").assertIsDisplayed()
        picture("archive-band")
        compose.onNodeWithText("The Saint").performClick()
        assertEquals("c2", opened)
        page = 2
        compose.onNodeWithText("FLAC · MP3").assertIsDisplayed()
        picture("archive-concert")
        compose.onNodeWithText("Lantern Road").performClick()
        assertEquals(1, played)
        page = 3
        compose.onNodeWithText("That password is not right.").assertIsDisplayed()
        picture("archive-sign-in")
    }

    @Test
    fun aFreeSongKeepsItsAddressInTheDownloads() {
        val song = songs[0].copy(videoId = "jamendo:1", localUri = "https://example.com/1.mp3")
        // So it still plays when the download is removed.
        assertEquals(song.localUri, com.nuvio.mobilemedia.music.songFromData(com.nuvio.mobilemedia.music.songToData(song))!!.localUri)
        assertEquals(null, com.nuvio.mobilemedia.music.songFromData(com.nuvio.mobilemedia.music.songToData(song.copy(videoId = "abc")))!!.localUri)
    }

    @Test
    fun youTubeSignInOnTheTv() {
        var link = ""
        MobileMedia.signInQr = { link = it; androidx.compose.material3.Text("The code to scan") }
        try {
            show { AccountPage(com.nuvio.mobilemedia.youtube.YouTubeAccountState(checked = true, code = "AB CD"), "Music", {}, {}, {}, {}, {}, {}, {}) }
            compose.onNodeWithText("The code to scan").assertIsDisplayed()
            compose.onNodeWithText("AB CD").assertIsDisplayed()
            assertEquals("https://www.youtube.com/activate?user_code=AB-CD", link)
        } finally { MobileMedia.signInQr = null }
    }

    @Test
    fun theMusicBarIsClosedWithTheRemote() {
        MusicRuntime.attach(1, AccountScope(Any()))
        show { MusicTheme { MiniPlayerCard(songs[0], true, .4f, androidx.compose.ui.Modifier, false) {} } }
        try {
            compose.onNodeWithContentDescription("Close").assertDoesNotExist()
            compose.runOnIdle { MobileMedia.onTv = true }
            compose.onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        } finally { MobileMedia.onTv = false }
    }

    @Test
    fun theTimeBarMovesWithTheArrows() {
        var went = -1L
        MobileMedia.onTv = true
        try {
            show { MusicTheme { com.nuvio.mobilemedia.music.PlayerSeekBar(60_000, 200_000, { went = it }) } }
            val bar = compose.onNode(androidx.compose.ui.test.isFocusable())
            bar.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
            repeat(3) { bar.performKeyInput { pressKey(androidx.compose.ui.input.key.Key.DirectionRight) } }
            bar.performKeyInput { pressKey(androidx.compose.ui.input.key.Key.DirectionLeft) }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(700)
            compose.waitForIdle()
            assertEquals(80_000L, went)
        } finally { MobileMedia.onTv = false }
    }

    @Test
    fun musicAccounts() {
        fun service(name: String, about: Int, color: Long, who: String?) =
            MusicService(name, about, androidx.compose.ui.graphics.Color(color), who) { androidx.compose.material3.Text("Inside $name") }
        show { MusicAccountsContent(listOf(
            service("YouTube Music", R.string.macc_youtube, 0xFFD93025, "Harbour fan"), service("Spotify", R.string.macc_spotify, 0xFF1B8A45, null),
            service("Internet Archive", R.string.macc_archive, 0xFF6B6F80, null), service("Jamendo", R.string.macc_jamendo, 0xFFC2185B, "Connected"),
            service("Last.fm", R.string.macc_lastfm, 0xFFB3261E, null))) }
        compose.onNodeWithText("Harbour fan").assertIsDisplayed()
        compose.onNodeWithText("Internet Archive").performClick()
        compose.onNodeWithText("Inside Internet Archive").assertIsDisplayed()
        picture("music-accounts")
        compose.onNodeWithText("Spotify").performClick()
        compose.onNodeWithText("Inside Internet Archive").assertDoesNotExist()
    }

    @Test
    fun jamendoPages() {
        MusicRuntime.attach(1, AccountScope(Any()))
        val list = com.nuvio.mobilemedia.music.JamendoList(songs.mapIndexed { i, song -> song.copy(videoId = "jamendo:$i") }, loading = false)
        var page by mutableStateOf(0)
        var key = ""
        var genre = ""
        var played = -1
        show { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}) {
            if (page == 0) com.nuvio.mobilemedia.music.JamendoKeyContent(false, false, null, {}, {}) { key = it }
            else com.nuvio.mobilemedia.music.JamendoContent(list, "", "", "jamendo:0", true, {}, { genre = it }, {}, {}) { played = it }
        } } }
        compose.onNodeWithText("Client ID").performTextInput("abc")
        picture("jamendo-key")
        compose.onNodeWithText("Connect").performClick()
        assertEquals("abc", key)
        page = 1
        compose.onNodeWithText("Metal").performClick()
        assertEquals("metal", genre)
        picture("jamendo-page")
        compose.onNodeWithText(songs[1].title).performClick()
        assertEquals(1, played)
    }

    @Test
    fun aSongCanBePlayedFromYouTubeOrTheArchive() {
        MusicRuntime.attach(1, AccountScope(Any()))
        val flac = com.nuvio.mobilemedia.music.ArchiveFormat.FLAC
        val mp3 = com.nuvio.mobilemedia.music.ArchiveFormat.MP3
        val first = com.nuvio.mobilemedia.music.ArchiveVersion(concert("c1", "Neon Harbour", "Barton Hall", "1977-05-08"), archiveSong("t01", "Glass Garden", 329, flac, mp3))
        val second = com.nuvio.mobilemedia.music.ArchiveVersion(concert("c2", "Neon Harbour", "The Saint", "2017-08-29"), archiveSong("t05", "Glass Garden", 301, mp3))
        val studio = Song("abcdefghijk", "Glass Garden", "Neon Harbour", null, "3:20")
        var youtube: com.nuvio.mobilemedia.music.MusicAudioQuality? = null
        var archive = ""
        show { MusicTheme { com.nuvio.mobilemedia.music.SongVersionsContent(studio, com.nuvio.mobilemedia.music.SongVersions(studio, recordings = listOf(first, second), current = studio.videoId, loading = false,
            own = com.nuvio.mobilemedia.music.OwnCopy(studio, "flac", 940), ownNow = true),
            {}, {}, { youtube = it }, {}, {}) { version, file -> archive = version.show.id + file.format } } }
        compose.onNodeWithText("FLAC · 940 kbps").assertIsDisplayed()
        picture("song-versions")
        compose.onNodeWithText("Low").performClick()
        assertEquals(com.nuvio.mobilemedia.music.MusicAudioQuality.LOW, youtube)
        compose.onNodeWithText("FLAC · 870 kbps").performClick()
        assertEquals("c1FLAC", archive)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun nowPlayingSideways() {
        MusicRuntime.attach(1, AccountScope(Any()))
        showFull { NowPlayingContent(playing, liked = false, download = SongDownloadState(), lyrics = words, actions = NowPlayingActions()) }
        listOf("1:21", "3:44", "Lyrics", "Download").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
        picture("player-sideways")
    }

    @Test
    fun lyricsCanBeMovedAndAskedAgain() {
        MusicRuntime.attach(1, AccountScope(Any()))
        var lyrics by mutableStateOf<MusicLyricsViewModel.State>(words)
        var shift by mutableStateOf(0L)
        var asked = 0
        var place = 0L
        showFull { NowPlayingContent(playing, false, SongDownloadState(done = true), lyrics, lyricsShiftMs = shift, startPanel = NowPlayingPanel.LYRICS,
            actions = NowPlayingActions(shiftLyrics = { shift = it }, retryLyrics = { asked++ }, seek = { place = it })) }
        picture("player-lyrics")
        compose.onNodeWithContentDescription("Lyrics half a second later").performClick()
        assertEquals(500L, shift)
        compose.onNodeWithText("Tell me where the river goes").performClick()
        assertEquals(76_500L, place)
        lyrics = MusicLyricsViewModel.State.Unavailable
        compose.onNodeWithText("No lyrics found").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, asked)
        picture("player-no-lyrics")
    }

    @Composable
    private fun VideoPage() = MusicVideoContent(songs[2], playing = false, waiting = false, positionMs = 81_000, durationMs = 224_000, error = null, state = playing,
        liked = true, lyrics = words, lyricsShiftMs = 0L, actions = MusicVideoActions(), picture = { Box(it.background(Color(0xFF2A4A6A))) })

    @Test
    fun musicVideoUpright() {
        MusicRuntime.attach(1, AccountScope(Any()))
        showFull { VideoPage() }
        compose.onNodeWithText("1:21").assertIsDisplayed()
        compose.onNodeWithText("Midnight Bakery").assertIsDisplayed()
        picture("video-upright")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun musicVideoSideways() {
        MusicRuntime.attach(1, AccountScope(Any()))
        showFull { VideoPage() }
        listOf("1:21", "3:44", "Glass Garden").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("video-sideways")
    }

    @Test
    fun yourListening() {
        MusicRuntime.attach(1, AccountScope(Any()))
        val now = java.time.LocalDateTime.of(2026, 12, 30, 20, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val log = (0 until 60).map { i ->
            val song = songs[(i * i) % songs.size]
            MusicPlay(now - (i % 13) * 86_400_000L - i * 60_000L, song.videoId, song.title, song.artist, album = "Album ${i % 3}", art = song.thumbnailUrl,
                length = "3:20", ms = 60_000L + (i % 5) * 35_000L)
        }.sortedBy { it.at }
        showFull { MusicStatsPage(log, { _, _ -> }, { _, _, _ -> }, { _, _, _, _ -> }, {}, now = now) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("listened").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Top artists").assertIsDisplayed()
        picture("music-stats")
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 75, it) }
    }
}
