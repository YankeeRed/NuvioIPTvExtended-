package com.nuvio.mobilemedia.music

import com.music.bitchord.data.lyrics.LrcLib
import com.music.bitchord.data.lyrics.LrcLib.isFor
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class MusicPlayerLogicTest {
    private fun song(id: String, title: String, artist: String, length: String? = "3:20", video: Boolean = false) =
        Song(id, title, artist, null, length, isVideo = video)

    // ---- likes

    @Test
    fun aSongAndItsVideoAreOneLike() {
        val video = song("v", "Asking Alexandria - Not The American Average (Official Music Video)", "Asking Alexandria • 42M views")
        val track = song("a", "Not The American Average", "Asking Alexandria")
        assertEquals("Asking Alexandria", video.tidy().artist)
        assertEquals(sameSongKey(track.title, track.artist), sameSongKey(video.title, video.artist))
        assertTrue(track in Likes(emptyList(), listOf(video)))
        assertFalse(song("b", "Not The American Average (Live)", "Asking Alexandria") in Likes(emptyList(), listOf(video)))
        assertFalse(song("c", "Not The American Average", "Somebody Else") in Likes(emptyList(), listOf(video)))
        assertEquals("", sameSongKey("Not The American Average", ""))

        val merged = mergeLiked(listOf(track), listOf(video, song("d", "Moving On", "Asking Alexandria")), emptySet())
        assertEquals(2, merged.size)
    }

    @Test
    fun spotifyLikesJoinTheOthers() {
        fun stored(id: String, title: String) = StoredSong(videoId = id, title = title, artist = "Doobie")
        val lists = listOf(
            StoredPlaylist("import-1", MusicImportFiles.LIKED, listOf(stored("s1", "Nikki Sixx"), stored("s2", "On YouTube too"))),
            StoredPlaylist("import-2", "Fall in the Fall", listOf(stored("p1", "Camo Bikini"))),
            StoredPlaylist("own", MusicImportFiles.LIKED, listOf(stored("o1", "Named the same"))),
        )
        val spotify = spotifyLikes(lists)
        assertEquals(listOf("s1", "s2"), spotify.map { it.videoId })
        assertTrue(song("s1", "Nikki Sixx", "Doobie") in Likes(emptyList(), emptyList(), spotify))
        assertTrue(song("other", "Nikki Sixx", "Doobie") in Likes(emptyList(), emptyList(), spotify))

        val liked = mergeLiked(listOf(song("h", "Here", "Doobie")), listOf(song("y", "On YouTube too", "Doobie")), setOf("s1"), spotify.map { it.toSong() })
        assertEquals(listOf("h", "y", "s1"), liked.map { it.song.videoId })
        assertEquals(listOf("y", "s1"), liked.filter { it.isFrom(LibrarySource.SPOTIFY) }.map { it.song.videoId })
        assertEquals(listOf("y"), liked.filter { it.isFrom(LibrarySource.YOUTUBE) }.map { it.song.videoId })
        assertEquals(listOf("h"), liked.filter { it.isFrom(LibrarySource.PHONE) }.map { it.song.videoId })
        assertEquals(LibrarySource.entries.toList(), sourcesOf(liked))

        val all = keptSongs(liked, emptyList(), lists, emptyMap())
        assertEquals(listOf("h", "y", "s1", "p1", "o1"), all.map { it.song.videoId })
        assertEquals(listOf("y", "s1", "p1"), all.filter { it.spotify }.map { it.song.videoId })
    }

    @Test
    fun videosAreRecognised() {
        assertTrue(song("aaaaaaaaaaa", "Song", "Band", video = true).isMusicVideo())
        assertTrue(song("aaaaaaaaaaa", "Band - Song (Official Video)", "Band").isMusicVideo())
        assertFalse(song("aaaaaaaaaaa", "Song", "Band").isMusicVideo())
        assertFalse(song("local:1", "Band - Song (Official Video)", "Band").isMusicVideo())
    }

    // ---- lyrics

    @Test
    fun lyricsAreAskedByCleanNames() {
        val asked = lyricsQueries("Asking Alexandria - The Final Episode (Let's Change The Channel) (Official Music Video)", "Asking Alexandria • 42M views")
        assertTrue(asked.all { it.artist == "Asking Alexandria" })
        assertTrue(asked.any { it.title == "The Final Episode" })
        assertTrue(asked.none { "official" in it.title.lowercase() || "views" in it.artist })
    }

    @Test
    fun lrcLibTakesTimingsOnlyFromTheSameLength() {
        val hits = LrcLib.parseHits("""[
            {"trackName":"The Final Episode (Let's Change the Channel)","artistName":"Asking Alexandria","duration":230.0,"syncedLyrics":"[00:10.00] One\n[00:14.00] Two","plainLyrics":"One\nTwo"},
            {"trackName":"Another Song","artistName":"Asking Alexandria","duration":230.0,"syncedLyrics":null,"plainLyrics":"No"}]""")
        assertTrue(hits[0].isFor("The Final Episode", "Asking Alexandria"))
        assertFalse(hits[1].isFor("The Final Episode", "Asking Alexandria"))
        val same = LrcLib.best(hits.take(1), 232)!!
        assertTrue(same.first)
        assertTrue(same.second.any { it.timeMs == 14_000L && it.text == "Two" })
        val longer = LrcLib.best(hits.take(1), 290)!!
        assertFalse(longer.first)
        assertEquals(listOf("One", "Two"), longer.second.map { it.text })
    }

    private val sung = listOf("Walking down the empty road tonight", "Every window has a different light", "Tell me where the river goes",
        "We are never coming home again", "Hold the lantern closer to me", "We are never coming home again")
        .mapIndexed { i, text -> LyricLine(10_000L + i * 7_300L, text) }

    @Test
    fun captionsTellHowMuchLaterAVideoSings() {
        val captions = listOf(LyricLine(1_000L, "[Music]")) + sung.map { LyricLine(it.timeMs + 41_000L + (it.timeMs % 300), it.text.lowercase() + "!") }
        val shift = captionShift(sung, captions)
        assertNotNull(shift)
        assertEquals(41_000.0, shift!!.toDouble(), 400.0)
        assertNull(captionShift(sung, listOf("something else entirely here", "nothing that was ever sung", "just people talking a while", "and then it ends there").mapIndexed { i, t -> LyricLine(i * 5_000L, t) }))
    }

    @Test
    fun movingALineMovesItsWords() {
        val line = LyricLine(1_000L, "One two", listOf(LyricWord(1_000L, 1_400L, "One"), LyricWord(1_500L, 2_000L, "two")), sungUntilMs = 2_000L).retimed { it + 500L }
        assertEquals(listOf(1_500L, 2_000L), line.words.map { it.startMs })
        assertEquals(2_500L, line.sungUntilMs)
    }

    // ---- the cover's colour

    @Test
    fun coverColourIsTheMainOneAndDark() {
        val red = coverColor(IntArray(100) { if (it < 40) 0xFFD01020.toInt() else if (it < 45) 0xFF2050E0.toInt() else 0xFFE8E8E8.toInt() })!!
        assertTrue(red.red > red.blue * 2 && red.red < 0.6f)
        assertNull(coverColor(IntArray(100) { 0xFF808080.toInt() }))
    }

    // ---- listening

    private val now = LocalDateTime.of(2026, 12, 30, 20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun play(daysAgo: Int, title: String, artist: String, minutes: Int = 3, id: String = title, hour: Int = 18) =
        MusicPlay(LocalDateTime.of(2026, 12, 30, hour, 0).minusDays(daysAgo.toLong()).toInstant(ZoneOffset.UTC).toEpochMilli() + title.hashCode() % 1000,
            id, title, artist, length = "3:20", ms = minutes * 60_000L)

    @Test
    fun statsCountPlaysTimeAndStreaks() {
        val log = listOf(
            play(20, "Old One", "Band A"), play(9, "Tide", "Band B"), play(8, "Tide", "Band B"),
            play(2, "Tide", "Band B"), play(1, "Glass", "Band C"), play(1, "Tide (Official Video)", "Band B", id = "video"), play(0, "Tide", "Band B"),
            play(0, "Skipped", "Band D").copy(skipped = true),
            MusicPlay(now - 90L * 86_400_000, "old", "Before", "Band A", before = 7),
        )
        val week = listeningStats(log, StatsRange.WEEK, now, ZoneOffset.UTC)
        assertEquals(4, week.plays)
        assertEquals(12 * 60_000L, week.ms)
        assertEquals("Tide", week.songs.first().name)
        assertEquals(3, week.songs.first().plays)
        assertEquals(listOf("Band B", "Band C"), week.artists.map { it.name })
        assertEquals(3, week.streak)
        assertEquals(18, week.hour)
        assertEquals(1, week.newArtists)
        assertEquals(6 * 60_000L, week.msBefore)
        assertEquals(7, week.bars.size)
        assertFalse(week.counted)
        val all = listeningStats(log, StatsRange.ALL, now, ZoneOffset.UTC)
        assertEquals(14, all.plays)
        assertEquals("Band A", all.artists.first().name)
        assertTrue(all.counted)
        assertEquals(12, all.bars.size)
        assertEquals(0, listeningStats(emptyList(), StatsRange.MONTH, now, ZoneOffset.UTC).plays)
    }

    @Test
    fun aDuoKeepsItsNameAndADuetCountsForTheFirst() {
        val log = listOf(play(1, "One", "Brooks & Dunn"), play(1, "Two", "Brooks & Dunn"), play(1, "Three", "Mara Vale & Odd Lanterns"), play(1, "Four", "Mara Vale"))
        assertEquals(setOf("Brooks & Dunn", "Mara Vale"), listeningStats(log, StatsRange.WEEK, now, ZoneOffset.UTC).artists.map { it.name }.toSet())
    }

    @Test
    fun aLongerListenReplacesItsLine() {
        val line = """{"at":5,"id":"a","title":"T","artist":"A","ms":30000}"""
        val read = readPlays(listOf(line, line.replace("30000", "90000"), """{"at":9,"id":"b","ti"""))
        assertEquals(listOf(90_000L), read.map { it.ms })
    }

    @Test
    fun tasteFollowsListeningTime() {
        fun skip(title: String, days: Int) = play(days, title, "Band").copy(skipped = true, ms = 4_000L)
        val taste = ListenTaste(listOf(play(1, "Whole", "Band"), play(1, "Half", "Band", minutes = 1), skip("Bad", 1), skip("Bad", 2), skip("Once", 1)), now)
        assertTrue(taste.of("Whole")!! > taste.of("Half")!!)
        assertTrue(taste.isUnwanted(song("other id", "Bad", "Band")))
        assertFalse(taste.isUnwanted(song("Once", "Once", "Band")))
        assertNull(taste.of("Unknown"))
        assertNotEquals(taste.of("Whole"), taste.of("Bad"))
    }
}
