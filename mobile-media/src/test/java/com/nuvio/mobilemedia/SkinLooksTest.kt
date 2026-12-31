package com.nuvio.mobilemedia

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.music.AccountTaste
import com.nuvio.mobilemedia.music.ArtistActions
import com.nuvio.mobilemedia.music.LocalTrackMenu
import com.nuvio.mobilemedia.music.MusicDetailScreen
import com.nuvio.mobilemedia.music.MusicDetailState
import com.nuvio.mobilemedia.music.MusicExploreScreen
import com.nuvio.mobilemedia.music.MusicExploreState
import com.nuvio.mobilemedia.music.MusicHomeScreen
import com.nuvio.mobilemedia.music.MusicHomeState
import com.nuvio.mobilemedia.music.MusicLibraryScreen
import com.nuvio.mobilemedia.music.MusicLyricsRepository
import com.nuvio.mobilemedia.music.MusicLyricsViewModel
import com.nuvio.mobilemedia.music.MusicPlayerStore
import com.nuvio.mobilemedia.music.MusicRuntime
import com.nuvio.mobilemedia.music.MusicTab
import com.nuvio.mobilemedia.music.MusicTheme
import com.nuvio.mobilemedia.music.NowPlayingActions
import com.nuvio.mobilemedia.music.NowPlayingContent
import com.nuvio.mobilemedia.music.NowPlayingPanel
import com.nuvio.mobilemedia.music.SongDownloadState
import com.nuvio.mobilemedia.music.armAngle
import com.nuvio.mobilemedia.music.armLift
import com.nuvio.mobilemedia.music.flipMove
import com.nuvio.mobilemedia.music.flipWay
import com.nuvio.mobilemedia.youtube.AccountScope
import com.nuvio.mobilemedia.youtube.ChannelStrip
import com.nuvio.mobilemedia.youtube.FeedRows
import com.nuvio.mobilemedia.youtube.LocalVideoMenu
import com.nuvio.mobilemedia.youtube.YouTubeHistoryItem
import com.nuvio.mobilemedia.youtube.YouTubeSettings
import com.nuvio.mobilemedia.youtube.YtItem
import com.nuvio.mobilemedia.youtube.YtKind
import com.nuvio.mobilemedia.youtube.YtRow
import com.nuvio.mobilemedia.youtube.YtSearch
import com.nuvio.mobilemedia.youtube.YtTab
import com.nuvio.mobilemedia.youtube.YtUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The new look of Music (a hi-fi with a turntable) and Free-Tube (film), with made up songs and videos. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkinLooksTest {
    @get:Rule
    val compose = createComposeRule()

    /** A hill under an evening sky in the picture's own colors, so a turned record shows. */
    private fun cover(seed: Int): Bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888).also { bitmap ->
        val hue = (seed and 0xffff) * 47 % 360f
        fun color(shift: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + shift) % 360f, s, v))
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, 320f, color(0f, .75f, .4f), color(30f, .6f, .95f), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = color(50f, .3f, 1f); canvas.drawCircle(225f, 105f, 42f, paint)
        paint.color = color(10f, .8f, .22f); canvas.drawCircle(120f, 430f, 230f, paint)
    }

    @Before
    fun fakeCovers() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(app).components {
            add(Interceptor { chain -> SuccessResult(cover(chain.request.data.hashCode()).asImage(), chain.request) })
        }.build())
        MusicRuntime.attach(1, AccountScope(Any()))
    }

    @After
    fun reset() {
        SingletonImageLoader.reset()
        MusicRuntime::class.java.getDeclaredField("current").apply { isAccessible = true }.set(null, null)
    }

    private fun page(skin: MediaSkin, side: Int = 16, content: @Composable ColumnScope.() -> Unit) = compose.setContent {
        MediaSkinned(skin) { MusicTheme { CompositionLocalProvider(LocalTrackMenu provides {}, LocalVideoMenu provides {}) {
            Box(Modifier.fillMaxSize().background(SkinGround).padding(horizontal = side.dp)) { Column { content() } }
        } } }
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    private val songs = listOf("Neon Harbour" to "The Paper Boats", "Slow Train Home" to "Mira Vale", "Glass Garden" to "Odd Lanterns",
        "Every Little Signal" to "Mira Vale", "Midnight Bakery" to "Copper & Pine", "Long Way Round" to "The Paper Boats", "Low Tide" to "Fern Atlas")
        .mapIndexed { i, (title, artist) -> Song("song$i", title, artist, "https://example.com/$i.jpg", durationText = "3:4$i") }
    private val playing = MusicPlayerStore.State(song = songs[1], queue = songs, index = 1, playbackSource = "YouTube", audioCodec = "opus",
        audioSampleRateHz = 48_000, positionMs = 81_000, durationMs = 224_000)
    private val words = MusicLyricsViewModel.State.Ready(MusicLyricsRepository.Lyrics("test", listOf("Walking down the empty road tonight",
        "Every window has a different light", "Tell me where the river goes", "We are never coming home again", "Hold the lantern closer to me")
        .mapIndexed { i, text -> LyricLine(60_000L + i * 8_000L, text) }))

    @Test
    fun musicHome() {
        fun item(i: Int) = ShelfItem("Album $i", "The Paper Boats", "https://example.com/al$i.jpg", null, "MPREa$i", false)
        page(MediaSkin.HIFI) {
            MediaHeader("Music", {}) { MediaIconButton(MediaIcons.Account, "Account") {}; MediaIconButton(MediaIcons.Settings, "Settings") {} }
            Box(Modifier.weight(1f)) {
                MusicHomeScreen(MusicHomeState(loading = false, shelves = listOf(HomeShelf("Albums for you", List(5, ::item)))), recentSongs = songs,
                    onShelfItemClick = { _, _ -> }, onLoadMore = {}, onRetry = {})
            }
        }
        picture("hifi-home")
        compose.onNodeWithText("Music").assertIsDisplayed()
    }

    @Test
    fun theRecordFlipsToTheNextSong() {
        var state by mutableStateOf(playing)
        compose.mainClock.autoAdvance = false
        page(MediaSkin.HIFI, side = 0) { NowPlayingContent(state, liked = true, download = SongDownloadState(), lyrics = words, actions = NowPlayingActions()) }
        compose.mainClock.advanceTimeBy(500)
        picture("hifi-turntable")
        listOf("Lyrics", "Radio", "1:21", "3:44", "Mira Vale").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Liked").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dislike").assertIsDisplayed()
        state = playing.copy(song = songs[2], index = 2, positionMs = 0)
        compose.mainClock.advanceTimeBy(560)
        picture("hifi-flip")
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Odd Lanterns").assertIsDisplayed()
        picture("hifi-flipped")
    }

    @Test
    fun theArmIsNearTheLabelAtTheEnd() {
        page(MediaSkin.HIFI, side = 0) { NowPlayingContent(playing.copy(positionMs = 215_000), true, SongDownloadState(), words, actions = NowPlayingActions()) }
        compose.mainClock.advanceTimeBy(1_500)
        picture("hifi-arm-end")
    }

    @Test
    fun theSleepTimerWaitsForTheSong() {
        page(MediaSkin.HIFI) { MediaHeader("Queue", {}); Queue(playing.copy(sleepAfterSong = true)) {} }
        compose.onNodeWithText("Music stops after this song").assertIsDisplayed()
        compose.onNodeWithText("End of song").assertIsDisplayed()
        compose.onNodeWithText("Let the last song finish").assertIsDisplayed()
        picture("hifi-sleep")
    }

    @Test
    fun aDislikedSong() {
        var asked = 0
        page(MediaSkin.HIFI, side = 0) { NowPlayingContent(playing, false, SongDownloadState(), words, disliked = true, actions = NowPlayingActions(dislike = { asked++ })) }
        compose.onNodeWithContentDescription("Disliked").performClick()
        assertEquals(1, asked)
        picture("hifi-disliked")
    }

    @Test
    fun lyricsOnTheHiFi() {
        page(MediaSkin.HIFI, side = 0) { NowPlayingContent(playing, false, SongDownloadState(), words, startPanel = NowPlayingPanel.LYRICS, actions = NowPlayingActions()) }
        compose.onNodeWithText("Tell me where the river goes").assertIsDisplayed()
        picture("hifi-lyrics")
    }

    @Test
    fun theQueueOnTheDisplay() {
        page(MediaSkin.HIFI) { MediaHeader("Queue", {}); Queue(playing) {} }
        compose.onNodeWithText("Glass Garden").assertIsDisplayed()
        picture("hifi-queue")
    }

    @Test
    fun theLibraryOnTheDisplay() {
        page(MediaSkin.HIFI) {
            MediaHeader("Library", {}) { listOf(MediaIcons.Party, MediaIcons.Listening, MediaIcons.Account, MediaIcons.Settings).forEach { MediaIconButton(it, "") {} } }
            MusicLibraryScreen(
                liked = emptyList(), recents = songs, playlists = emptyList(), accountName = "You", accountLiked = songs, accountPlaylists = emptyList(),
                accountTaste = AccountTaste(), accountLoading = false, onRefreshAccount = {}, onSignIn = {}, onPlay = { _, _ -> }, onOpenAccountPlaylist = {}, onOpenPlaylist = {},
                onCreatePlaylist = {}, onOpenAlbum = { _, _, _, _ -> }, onOpenArtist = { _, _, _ -> }, onOpenDownloaded = {}, likesWhole = true,
            )
        }
        picture("hifi-library")
        compose.onNodeWithText("Songs").performClick()
        compose.onNodeWithText("Slow Train Home").assertIsDisplayed()
        picture("hifi-library-songs")
    }

    @Test
    fun anAlbumComesOutOfItsSleeve() {
        var artist = ""
        page(MediaSkin.HIFI, side = 0) {
            MusicDetailScreen(MusicDetailState(open = true, browseId = "MPREa1", title = "Open Water", subtitle = "Mira Vale • 2025", type = BrowseType.ALBUM,
                thumbnailUrl = "https://example.com/a1.jpg", songs = songs.map { it.copy(artist = "Mira Vale", artistId = "UCmv") }), {}, {}, {}, { _, _ -> }, {}, {},
                artistActions = ArtistActions(onArtist = { artist = it.artistId.orEmpty() }))
        }
        compose.onNodeWithText("Open Water").assertIsDisplayed()
        picture("hifi-album")
        compose.onNodeWithText("Mira Vale ›").performClick()
        assertEquals("UCmv", artist)
    }

    @Test
    fun moodsAreKeys() {
        var opened = ""
        val moods = listOf("Chill", "Energize", "Feel good", "Focus", "Gaming", "Party").mapIndexed { i, it -> MoodGenre(it, "mood$i", null) }
        page(MediaSkin.HIFI) {
            MediaHeader("Explore", {})
            MusicExploreScreen(MusicExploreState(loading = false, sections = listOf(MoodGenreSection("Moods & moments", moods))), onMoodClick = { opened = it.title }, onMoodBack = {},
                onShelfItemClick = { _, _ -> }, onPlayShelfItem = { _, _ -> }, onRetry = {})
        }
        picture("hifi-explore")
        compose.onNodeWithText("Energize").performClick()
        assertEquals("Energize", opened)
    }

    private fun video(i: Int, title: String, author: String, watched: Int = 0) = YtItem(YtKind.VIDEO, "video$i", title, author,
        thumbnail = "https://example.com/v$i.jpg", badge = "14:20", isLive = false, channelId = null, percentWatched = watched, source = YouTubeMediaItem.fromIds("video$i", null))
    private val videos = listOf(video(0, "How a lighthouse keeper spends a winter alone", "Coastline • 1.2M views • 3 days ago"),
        video(1, "I rebuilt a 1970s synth from parts", "Bench Notes • 88K views • 1 week ago", 55), video(2, "Every bridge in the city", "Long Walks • 9K views • 2 hours ago"))
    private val channels = listOf("Coastline", "Bench Notes", "Long Walks", "Night Bakery").mapIndexed { i, name ->
        YtItem(YtKind.CHANNEL, null, name, null, thumbnail = "https://example.com/c$i.jpg", badge = null, isLive = false, channelId = "UC$i", percentWatched = 0,
            source = YouTubeMediaItem.fromIds("c$i", null), hasNew = i < 2) }

    @Test
    fun freeTubeHomeIsAFilm() {
        var opened = ""
        var feed: YtTab? = null
        val rows = listOf(YtRow("", videos), YtRow("Shorts", List(5) { video(10 + it, "Short $it", "Coastline").copy(isShorts = true) }))
        page(MediaSkin.FILM) {
            MediaHeader("Free-Tube", {}) { MediaIconButton(MediaIcons.Account, "Account") {}; MediaIconButton(MediaIcons.Settings, "Settings") {} }
            MediaTabRow { listOf("Home", "Live", "Music", "Gaming", "News").forEachIndexed { i, tab -> MediaChip(tab, i == 0) {} } }
            Box(Modifier.weight(1f)) {
                FeedRows(YtUiState(loading = false, rows = rows), false, { null }, { it, _ -> opened = it.videoId.orEmpty() }, {},
                    keepWatching = List(4) { YouTubeHistoryItem("keep$it", "Video $it", "Coastline", "https://example.com/k$it.jpg", 480_000, 860_000, 0) }, openFeed = { feed = it })
            }
            MediaSkinned(MediaSkin.FILM) { SectionBar(true, tubeTabs(YtTab.entries, TubeSection.HOME), {}, PaddingValues(0.dp)) { MiniPlayerCard(songs[1], true, .4f, Modifier, true) {} } }
        }
        compose.onNodeWithText("1 ▸ 1.2M VIEWS · 3 DAYS AGO").assertIsDisplayed()
        picture("film-home")
        compose.onNodeWithText("How a lighthouse keeper spends a winter alone").performClick()
        assertEquals("video0", opened)
        compose.onRoot().performTouchInput { swipe(Offset(center.x, 1_200f), Offset(center.x, 80f), 1_500) }
        picture("film-home-2")
        compose.onNodeWithText("Keep watching").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Video 0").onFirst().assertExists()
        assertNull(feed)
    }

    @Test
    fun searchResultsAreSmallPiecesOfFilm() {
        page(MediaSkin.FILM) {
            MediaHeader("Search", {})
            SearchBox("lighthouse", "Search videos and channels", {}) {}
            Strip { listOf("All", "Videos", "Channels", "Shorts", "Live").forEachIndexed { i, tab -> Choice(tab, i == 0) {} } }
            FeedRows(YtUiState(loading = false, rows = listOf(YtRow("", listOf(channels[0]) + videos)), search = YtSearch("lighthouse"), subTitle = "x"), false, { null }, { _, _ -> }, {})
        }
        compose.onNodeWithText("Every bridge in the city").assertExists()
        picture("film-results")
    }

    @Test
    fun searchStartsWithWhatYouLookedFor() {
        var searched = ""
        var forgotten = ""
        page(MediaSkin.FILM) {
            MediaHeader("Search", {})
            SearchBox("", "Search videos and channels", {}) {}
            FilmSearchStart(listOf("lighthouse", "synth repair"), videos, { searched = it }, { forgotten = it }, {}, {}) {}
        }
        picture("film-search")
        compose.onNodeWithText("synth repair").performClick()
        compose.onNodeWithContentDescription("Forget lighthouse").performClick()
        assertEquals("synth repair lighthouse", "$searched $forgotten")
        compose.onNodeWithText("New from your channels").assertIsDisplayed()
    }

    @Test
    fun channelsAreReels() {
        page(MediaSkin.FILM) {
            MediaHeader("Subscriptions", {})
            ChannelStrip(channels, null, {}, {})
            CompositionLocalProvider(LocalChoiceButtons provides true) {
                OptionGroup("Watching") {
                    Toggle("Autoplay next video", true) {}
                    Toggle("Hide Shorts", false) {}
                    Strip { listOf("Auto", "1080p", "720p").forEachIndexed { i, it -> Choice(it, i == 1) {} } }
                }
            }
            MediaNotice(MediaIcons.Play, "Nothing here yet", "Videos show up here.", "Try again") {}
        }
        compose.onNodeWithText("Coastline").assertIsDisplayed()
        picture("film-reels")
    }

    @Test
    fun musicBar() {
        var picked = ""
        page(MediaSkin.HIFI, side = 0) {
            Box(Modifier.weight(1f))
            SectionBar(false, musicTabs(MusicTab.HOME), { picked = it }, PaddingValues(0.dp)) { MiniPlayerCard(songs[1], true, .4f, Modifier, true) {} }
        }
        compose.onNodeWithText("Slow Train Home").assertIsDisplayed()
        picture("hifi-bar")
        compose.onNodeWithText("Explore").performClick()
        assertEquals("EXPLORE", picked)
    }

    @Test
    fun aFlipLiftsTheArmFirst() {
        assertEquals(0f, armLift(0f), .001f)
        assertEquals(1f, armLift(.5f), .001f)
        // Inward as the song goes on, and clear of the record while it is up, wherever it was.
        assertTrue(armAngle(0f, 0f) < armAngle(.5f, 0f) && armAngle(.5f, 0f) < armAngle(1f, 0f))
        assertEquals(armAngle(0f, 1f), armAngle(1f, 1f), .001f)
        assertEquals(0f, armLift(1f), .001f)
        assertEquals(0f, flipMove(.1f), .001f)
        assertEquals(1f, flipMove(.9f), .001f)
        // On and back in the queue, also over its ends.
        assertEquals(listOf(1, -1, 1, -1), listOf(flipWay(2, 3, 9), flipWay(3, 2, 9), flipWay(9, 0, 9), flipWay(0, 9, 9)))
    }

    @Test
    fun wordsOnTheFilm() {
        assertEquals("1.2M VIEWS · 3 DAYS AGO", filmWords("Coastline • 1.2M views • 3 days ago", null, false))
        assertEquals("4K VIEWS", filmWords("Coastline", "4K views", false))
        assertEquals("LIVE", filmWords("Coastline", null, true))
        assertEquals(6, minutesLeft("14:20", 55))
        assertEquals(32, minutesLeft("1:05:23", 50))
        assertNull(minutesLeft("14:20", 0))
        assertNull(minutesLeft("LIVE", 40))
        assertEquals(listOf("b", "a"), YouTubeSettings.withSearch(listOf("a", "B"), " b "))
    }
}
