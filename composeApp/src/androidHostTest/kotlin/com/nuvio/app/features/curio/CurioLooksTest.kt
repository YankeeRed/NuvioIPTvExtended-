package com.nuvio.app.features.curio

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import com.nuvio.app.features.curio.engine.CurioDiceFilter
import com.nuvio.app.features.curio.engine.CurioDiceLoosen
import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.engine.CurioTasteBar
import com.nuvio.app.features.curio.engine.CurioTasteSummary
import com.nuvio.app.features.curio.engine.CurioTitleKind
import com.nuvio.app.features.insights.HistoryTitle
import com.nuvio.app.features.insights.HoursCard
import com.nuvio.app.features.insights.MostWatchedCard
import com.nuvio.app.features.insights.SpanStats
import com.nuvio.app.features.insights.StatsBar
import com.nuvio.app.features.insights.StatsHighlights
import com.nuvio.app.features.insights.StatsTimeCard
import com.nuvio.app.features.insights.WatchPlay
import com.nuvio.app.features.insights.historyTotals
import com.nuvio.app.features.insights.localEpochDay
import com.nuvio.app.features.insights.spanStats
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.curio_love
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

/** Curio's pages drawn with made-up titles. The check can print the pictures (its "screenshots" box). */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1300dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurioLooksTest {
    @get:Rule val compose = createComposeRule()

    /** Plain colours for covers: nothing is loaded. */
    @Before fun fakeCovers() {
        val covers = Interceptor { chain ->
            val hue = (chain.request.data.toString().hashCode() and 0xffff) % 360f
            SuccessResult(ColorImage(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.55f)), 200, 300), chain.request)
        }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(covers) }.build())
    }

    @After fun realCovers() = SingletonImageLoader.reset()

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }

    @Test fun thePageShowsAPickThatCanBeRatedWithOneTap() {
        val rated = mutableListOf<CurioRating>()
        show {
            MoodRow(CurioMoodId.Cozy) {}
            DeckCard(curioTestPick(1), CurioRating.Liked, CurioMoodId.Cozy.color, onOpen = {}, onRate = { rated += it }, onMore = {})
            Shortcuts(onDice = {}, onStats = {})
        }
        compose.onNodeWithText("Because you loved Title 2").assertIsDisplayed()
        compose.onNodeWithText("Watch stats").assertIsDisplayed()
        picture("curio-page")
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Love", substring = true) and hasClickAction()).performClick()
        assertEquals(listOf(CurioRating.Loved), rated)
    }

    @Test fun aQuestionShowsHowManyFitAndBlocksWhatHasNone() {
        val answers = mutableListOf<CurioDiceFilter>()
        show { DiceQuestion(CurioDiceStep.Type, AnyDiceFilter, countOf = { if (it.kind == CurioTitleKind.Movie) 0 else 42 }, onAnswer = { answers += it }) }
        compose.onNode(hasText("0 fit") and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText("Series").performClick()
        assertEquals(CurioTitleKind.Series, answers.single().kind)
        picture("curio-dice-type")
    }

    @Test fun theMoodQuestionFits() {
        show { DiceQuestion(CurioDiceStep.Mood, AnyDiceFilter.copy(mood = CurioMoodId.Scary), countOf = { 12 }, onAnswer = {}) }
        compose.onNodeWithText("Any mood").assertIsDisplayed()
        picture("curio-dice-mood")
    }

    @Test fun readyToRollHasTheAnswersAndTheDie() {
        val opened = mutableListOf<CurioDiceStep>()
        show {
            DiceReady(
                AnyDiceFilter.copy(kind = CurioTitleKind.Movie, mood = CurioMoodId.MindBending), (1..5).map(::curioTestPick), matches = 0,
                loosen = CurioDiceLoosen("mood", 40), genres = listOf("Comedy", "Drama"), side = 5, color = CurioMoodId.MindBending.color,
                onStep = { opened += it }, onAnswer = {}, onRoll = {},
            )
        }
        compose.onNode(hasText("Mood") and hasClickAction()).performClick()
        assertEquals(listOf(CurioDiceStep.Mood), opened)
        picture("curio-dice-ready")
    }

    @Test fun theStatsOpenAGenreWithItsTitles() {
        val stats = CurioStats(
            filmMinutes = 2_400, showMinutes = 9_000, films = 21, episodes = 240, othersPercent = 12,
            genres = listOf("Anime" to 38, "Drama" to 22, "Comedy" to 16, "Horror" to 12).map { (name, percent) ->
                CurioGenre(name, percent, (1..4).map { HistoryTitle("$name$it", "series", "$name $it", "https://example.com/$name$it.jpg") })
            },
        )
        var rolled: CurioDiceFilter? = null
        show {
            LevelCard(CurioLevels.points(stats), listOf(CurioTrait.AnimeFan, CurioTrait.Binger, CurioTrait.Streak))
            GenresCard(stats, diceFor = { AnyDiceFilter.copy(genre = it) }, onOpenTitle = {}, onDice = { rolled = it })
        }
        compose.onNodeWithText("Drama").performClick()
        compose.waitForIdle()
        picture("curio-stats")
        compose.onNodeWithText("Roll one like this").performClick()
        assertEquals("Drama", rolled?.genre)
    }

    @Test fun theStatsPageShowsTimeHighlightsAndTopTitles() {
        val day = 86_400_000L
        val now = com.nuvio.app.core.time.EpisodeReleaseDatePlatform.nowEpochMs()
        val plays = (0..26).map { i ->
            val film = i % 9 == 4
            WatchPlay(
                title = if (film) "movie:f" else "series:s${i % 3}", videoId = "$i", season = 1, episode = i, startedAtMs = now - (i % 7) * day - (i % 5) * 3_600_000L,
                endedAtMs = now - (i % 7) * day - (i % 5) * 3_600_000L + 1, watchedMs = (24 + i * 3) * 60_000L, finished = true,
            )
        }
        val week = spanStats(plays, 7, now, ::localEpochDay, hourOf = { ((it / 3_600_000) % 24).toInt() }, monthOf = { "" })
        val titles = (0..2).map { HistoryTitle("s$it", "series", "A show with a name $it", "https://example.com/s$it.jpg") } + HistoryTitle("f", "movie", "One film", null)
        show {
            LevelCard(110_383, listOf(CurioTrait.SeriesFan, CurioTrait.AnimeFan), titles.mapNotNull { it.poster })
            StatsTimeCard(week, 7, null, plays.minOf { it.startedAtMs })
            StatsHighlights(week, historyTotals(plays, now, ::localEpochDay), null)
        }
        compose.onNodeWithText("Longest sitting").assertIsDisplayed()
        picture("stats-overview")
    }

    @Test fun theStatsPageShowsTopTitlesAndHours() {
        val titles = (0..3).map { HistoryTitle("s$it", if (it == 2) "movie" else "series", "A show with a name $it", "https://example.com/s$it.jpg") }
        val hours = List(24) { hour -> if (hour in 1..7) 0L else hour * hour * 60_000L }
        val month = SpanStats(9_000_000, 90_000_000, 60_000_000, List(30) { StatsBar(20_000L + it, if (it % 6 == 0) 5_000_000L else 0L, (it % 5) * 2_000_000L) }, false, 25, 80, 4, null, 0, hours, emptyList())
        var opened = ""
        show {
            StatsTimeCard(month, 30, null, null)
            MostWatchedCard(titles.mapIndexed { i, title -> title to (9L - i * 2) * 3_600_000 }, estimated = false) { opened = it }
            HoursCard(hours)
        }
        compose.onNodeWithText("When you watch").assertIsDisplayed()
        picture("stats-top")
        compose.onNodeWithText("A show with a name 2").performClick()
        assertEquals("movie:s2", opened)
    }

    @Test fun ratingsAndTasteFit() {
        show {
            RatingsCard(listOf(RatedList(Res.string.curio_love, Icons.Default.Favorite, List(12) { "movie:tt$it" })))
            LearnedCard(
                CurioTasteSummary(
                    genres = listOf(CurioTasteBar("Drama", 0.4f), CurioTasteBar("Sci-Fi", 0.2f)), decades = listOf(CurioTasteBar("2010s", 0.6f)), languages = emptyList(),
                    people = listOf("Ann Example" to null, "Bo Sample" to "https://example.com/bo.jpg"), lately = "Lately: slow-burn sci-fi",
                ),
                health = null,
            )
        }
        compose.onNodeWithText("Genres, decades and languages").performClick()
        compose.onNodeWithText("2010s").assertIsDisplayed()
        picture("curio-taste")
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
