package com.nuvio.app.features.downloads

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.CloudFixNames
import com.nuvio.app.features.library.EpisodePickList
import com.nuvio.app.features.library.FixResult
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The downloads as posters, and the page of one show, with made-up titles. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadLooksTest {
    @get:Rule val compose = createComposeRule()

    @Before fun fakeCovers() {
        val covers = Interceptor { chain ->
            val hue = (chain.request.data.toString().hashCode() * 47 and 0xffff) % 360f
            SuccessResult(ColorImage(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.6f)), 200, 300), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(covers) }.build())
    }

    @After fun realCovers() = SingletonImageLoader.reset()

    private fun item(show: String, episode: Int?, name: String? = null) = DownloadItem(
        id = "$show:$episode", contentType = if (episode == null) "movie" else "series", parentMetaId = show, parentMetaType = if (episode == null) "movie" else "series",
        videoId = "$show:1:$episode", title = show, poster = "poster $show", background = "banner $show", seasonNumber = episode?.let { 1 }, episodeNumber = episode,
        episodeTitle = name, episodeThumbnail = "still $show $episode", streamTitle = "", providerName = "", sourceUrl = "", fileName = "",
        status = DownloadStatus.Completed, downloadedBytes = 440_000_000, totalBytes = 440_000_000, createdAtEpochMs = 0, updatedAtEpochMs = 0,
    )

    private fun page(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }

    @Test fun aLongFolderNameLeavesRoomForTheText() {
        val name = "Internal shared storage / .downloads"
        page {
            com.nuvio.app.features.settings.SettingsNavigationRow(
                title = "Movies & TV", description = "On Demand downloads save here; add-ons and debrid stay in the app", isTablet = false,
                trailingContent = { DownloadSettingValue(name) }, onClick = {},
            )
        }
        val text = compose.onNodeWithText("On Demand", substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val value = compose.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        kotlin.test.assertTrue(text.width > value.width, "$text beside $value")
        kotlin.test.assertTrue(text.right <= value.left)
    }

    @Test fun downloadsArePostersThatOpen() {
        fun show(name: String, count: Int, downloading: Int = 0) = DownloadedEntry.Show((1..count).map { item(name, it) }, downloading)
        val entries = listOf(show("Stuck in a Game Where Nobody Knows the Rules", 12), show("Skyline", 10, 2), DownloadedEntry.Movie(item("The Long Way", null)), show("Gold", 8), show("Harbour", 3))
        val opened = mutableListOf<String>()
        page {
            entries.chunked(3).forEach { row ->
                DownloadedPosters(row, 3, { DownloadWatchStatus(isWatched = it.title == "Gold" || (it.episodeNumber ?: 9) < 3) }, { it === entries[1] }, { opened += it.key }, {})
            }
        }
        picture("downloads-posters")
        compose.onNodeWithText("The Long Way").performClick()
        compose.onNodeWithText("Harbour").performClick()
        assertEquals(listOf("The Long Way:null", "show:Harbour"), opened)
    }

    @Test fun aShowGoesOnWithTheNextEpisode() {
        val names = listOf("The First Morning", "A Very Long Name That Needs a Second Line to Be Read in Full", "Duel at Noon", "The Festival")
        val episodes = names.mapIndexed { i, name -> item("Stuck in a Game Where Nobody Knows the Rules", i + 1, name) }
        val status = { item: DownloadItem -> DownloadWatchStatus(isWatched = item.episodeNumber!! < 3, progress = if (item.episodeNumber == 3) 0.4f else 0f) }
        var played: DownloadItem? = null
        page {
            DownloadedShowHero(episodes, status, onPlay = { played = it })
            episodes.forEach { DownloadedEpisodeRow(it, status(it), {}, {}, locked = it.episodeNumber == 4) }
        }
        picture("downloads-show")
        compose.onNodeWithText("Play", substring = true).assertIsDisplayed().performClick()
        assertEquals(3, played?.episodeNumber)
        assertEquals(1, nextToWatch(episodes) { DownloadWatchStatus(isWatched = true) }?.episodeNumber)
        assertEquals(listOf(3, 3, 6, 8), listOf(320.dp, 411.dp, 800.dp, 2000.dp).map(::downloadColumns))
    }

    @Test fun aWrongEpisodeIsPickedFromTheSpecials() {
        fun video(season: Int, episode: Int, title: String, day: String) = MetaVideo("s:$season:$episode", title, day, thumbnail = "still $season $episode", season = season, episode = episode, runtime = 24)
        val videos = (1..4).map { video(1, it, "Episode name $it", "2016-01-1$it") } + video(0, 1, "The Picnic", "2016-06-24") + video(0, 2, "A Second Picnic With a Name That Is Rather Long", "2017-07-24")
        var picked: MetaVideo? = null
        page { EpisodePickList(videos) { picked = it } }
        picture("episode-pick")
        compose.onNodeWithText("The Picnic", substring = true).performClick()
        assertEquals("s:0:1", picked?.id)
        compose.onNodeWithText("Season 1").performClick()
        compose.onNodeWithText("Episode name 3", substring = true).assertIsDisplayed()
    }

    @Test fun anotherNameOfAnUnknownFileIsATapAway() {
        var searched = "Sky Sword"
        val names = listOf(searched, "Sora no Tsurugi to Totemo Nagai Namae no Bouken wo Hajimemashita")
        page {
            CloudFixNames(names, searched) { searched = it }
            listOf(MetaPreview("1", "series", "Sky Sword", "sky", releaseInfo = "2024"), MetaPreview("2", "movie", "Sky Sword: The Long Way Home", "home", releaseInfo = "2025"))
                .forEach { FixResult(it, enabled = true) {} }
        }
        picture("cloud-names")
        compose.onNodeWithText("Sora no Tsurugi", substring = true).performClick()
        assertEquals(names[1], searched)
        compose.onNodeWithText("Sky Sword: The Long Way Home").assertIsDisplayed()
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
