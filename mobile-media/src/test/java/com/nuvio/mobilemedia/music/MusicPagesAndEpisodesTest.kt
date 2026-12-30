package com.nuvio.mobilemedia.music

import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPagesAndEpisodesTest {
    private class Page(val items: List<Int>, val next: String?)
    private val pages = mapOf("a" to Page(listOf(3, 4), "b"), "b" to Page(listOf(5), null))

    private fun read(maxPages: Int = 10, waits: MutableList<Long> = mutableListOf(), answer: (String) -> Page?) =
        readPages(Page(listOf(1, 2), "a"), { it.items }, { it.next }, { answer(it.next!!) }, maxPages, retries = listOf(1, 2), wait = { waits += it })

    @Test
    fun aMissingPageIsAskedForAgain() {
        var misses = 0
        val waits = mutableListOf<Long>()
        val all = read(waits = waits) { if (it == "b" && misses++ < 2) error("no answer") else pages[it] }
        assertEquals(listOf(1, 2, 3, 4, 5), all.items)
        assertTrue(all.whole)
        assertEquals(listOf(1L, 2L), waits)
    }

    @Test
    fun aListThatBreaksOffIsNotTheWholeList() {
        val cut = read { if (it == "b") null else pages[it] }
        assertEquals(listOf(1, 2, 3, 4), cut.items)
        assertFalse(cut.whole)
        assertFalse(read(maxPages = 1) { pages[it] }.whole)
        assertTrue(read { Page(emptyList(), "a") }.whole)
    }

    private fun song(id: String, title: String, artist: String, duration: String = "3:30") = Song(id, title, artist, null, duration)

    @Test
    fun songsKnownBeforeStay() {
        val known = listOf("1", "2", "3").map { song(it, it, "x") }
        assertEquals(listOf("new", "1", "2", "3"), keepKnown(listOf(song("new", "n", "x"), known[0]), known).map { it.videoId })
    }

    @Test
    fun playlistSongsCountInTheLibraryOnce() {
        val liked = mergeLiked(emptyList(), listOf(song("1", "Night Drive", "Neon Harbour")), emptySet())
        val lists = listOf(song("1v", "Neon Harbour - Night Drive (Official Video)", "Neon Harbour"), song("2", "Glass", "Mara Vale"), song("2", "Glass", "Mara Vale"))
        assertEquals(listOf("1", "2"), keptSongs(liked, emptyList(), emptyList(), emptyMap(), lists).map { it.song.videoId })
    }

    @Test
    fun onlyMusicIsTakenFromVideoLists() {
        val talk = (1..6).map { song("t$it", "How to fix a door $it", "Handy Channel", "9:10") }
        val music = song("m", "Glass", "Mara Vale - Topic")
        assertEquals(listOf("m"), musicOfList(talk + music, emptySet()).map { it.videoId })
        // A list of mostly songs is a music list: its unknown uploads count too.
        assertEquals(listOf("m", "u"), musicOfList(listOf(music, song("u", "Rare Song", "Uploader")), emptySet()).map { it.videoId })
        assertEquals(listOf(true, false, false, false), listOf("PLx", "LM", "WL", "RDCLAK").map(::isMusicList))
    }

    private val episode = StoredSong("e", "Episode 1", "The Show", null, isEpisode = true)

    @Test
    fun placesInEpisodes() {
        assertNull(placeIn(episode, 2_000L, 3_600_000L, 1L))
        val half = placeIn(episode, 1_800_000L, 3_600_000L, 1L)!!
        assertEquals(0.5f, half.fraction, 0.001f)
        assertEquals(1_800_000L, half.leftMs)
        assertTrue(placeIn(episode, 3_550_000L, 3_600_000L, 1L)!!.done)
        val places = listOf(half, half.copy(song = episode.copy(videoId = "f"), at = 5L), half.copy(song = episode.copy(videoId = "g"), done = true)).associateBy { it.song.videoId }
        assertEquals(listOf("f", "e"), places.unfinished().map { it.song.videoId })
    }

    @Test
    fun anEpisodeStaysOneWhenKept() {
        assertTrue(episode.toSong().isEpisode)
        assertTrue(episode.toSong().toStoredSong().isEpisode)
        assertFalse(episode.toSong().copy(isVideo = true).isMusicVideo())
        assertEquals("1.5×", speedLabel(1.5f))
        assertEquals("2×", speedLabel(2f))
    }

    private fun row(title: String, page: String, id: String, about: String) = """{"musicResponsiveListItemRenderer":{
        "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$about"}]}}}],
        "navigationEndpoint":{"browseEndpoint":{"browseId":"$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$page"}}}}}}"""

    @Test
    fun podcastsAndEpisodesAreFound() {
        fun rows(vararg rows: String) = Json.parseToJsonElement("""{"contents":[${rows.joinToString(",")}]}""").jsonObject
        val show = InnertubeParser.parseSearchPage(rows(row("The Video Podcast", "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE", "MPSPPL1", "Sam"))).rows.single() as SearchResult.Browse
        assertEquals(BrowseType.PODCAST to "MPSPPL1", show.item.type to show.item.browseId)
        val found = InnertubeParser.parseSearchPage(rows(row("Episode 7", "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE", "MPEDabc", "The Show")), episodes = true).rows.single() as SearchResult.Track
        assertEquals("abc", found.song.videoId)
        assertTrue(found.song.isEpisode)
    }
}
