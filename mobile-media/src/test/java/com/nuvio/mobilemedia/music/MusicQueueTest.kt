package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import com.nuvio.mobilemedia.queueKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class MusicQueueTest {
    private fun song(id: String) = Song(id, "Song $id", "Artist", null)
    private fun queue(ids: String) = ids.map { song(it.toString()) }
    private fun List<Song>.ids() = joinToString("") { it.videoId }

    @Test
    fun aFailedSongGoesToTheNextOne() {
        assertEquals(1, nextAfterFailure(0, 3, RepeatMode.OFF, 0))
        assertNull(nextAfterFailure(2, 3, RepeatMode.OFF, 0))
        assertEquals(0, nextAfterFailure(2, 3, RepeatMode.ALL, 0))
        // Repeat one doesn't keep trying the broken song.
        assertEquals(1, nextAfterFailure(0, 3, RepeatMode.ONE, 0))
    }

    @Test
    fun manyFailuresInARowStop() {
        assertNull(nextAfterFailure(0, 20, RepeatMode.OFF, 5))
        // With repeat all, every song once is enough.
        assertNull(nextAfterFailure(0, 3, RepeatMode.ALL, 2))
        assertNull(nextAfterFailure(0, 1, RepeatMode.ALL, 0))
    }

    @Test
    fun playNextPutsTheSongAfterThePlayingOne() {
        assertEquals("abxcd" to 1, queueWithNext(queue("abcd"), 1, song("x")).let { it.first.ids() to it.second })
        // Already coming up: moved, not doubled.
        assertEquals("abdc" to 1, queueWithNext(queue("abcd"), 1, song("d")).let { it.first.ids() to it.second })
        // Already played: the playing song moves up one place.
        assertEquals("bacd" to 0, queueWithNext(queue("abcd"), 1, song("a")).let { it.first.ids() to it.second })
        assertEquals("abcd" to 1, queueWithNext(queue("abcd"), 1, song("b")).let { it.first.ids() to it.second })
    }

    @Test
    fun onlySongsStillComingCanBeMoved() {
        assertEquals("abdc", queueWithMove(queue("abcd"), 1, 2, 3)!!.ids())
        assertEquals("abdc", queueWithMove(queue("abcd"), 1, 3, 2)!!.ids())
        assertNull(queueWithMove(queue("abcd"), 1, 1, 2))
        assertNull(queueWithMove(queue("abcd"), 1, 2, 1))
        assertNull(queueWithMove(queue("abcd"), 1, 3, 4))
    }

    @Test
    fun autoplayLeavesOutWhatIsInTheQueueOrWasJustHeard() {
        assertEquals("cd", moreSongs(queue("ab"), listOf(queue("bcdc")), emptySet()) { false }.ids())
        // In turn from each radio.
        assertEquals("cxd", moreSongs(queue("ab"), listOf(queue("cd"), queue("x")), emptySet()) { false }.ids())
        assertEquals("d", moreSongs(queue("ab"), listOf(queue("cde")), setOf(song("c").sameSong())) { it.videoId == "e" }.ids())
        assertTrue(moreSongs(queue("ab"), listOf(queue("ab")), emptySet()) { false }.isEmpty())
        // Nothing new at all: something heard earlier is better than silence, but not the end of this queue.
        assertEquals("c", moreSongs(queue("ab"), listOf(queue("abc")), setOf(song("c").sameSong())) { false }.ids())
    }

    @Test
    fun autoplayKnowsTheMusicVideoOfASongAndMixesArtists() {
        fun by(id: String, title: String, artist: String) = Song(videoId = id, title = title, artist = artist, thumbnailUrl = null)
        val queue = listOf(by("a1", "Last Night", "Morgan Wallen"))
        val radio = listOf(by("v1", "Last Night (Official Video)", "Morgan Wallen")) + (1..6).map { by("m$it", "Song $it", "Midland") }
        assertEquals(listOf("m1", "m2", "m3"), moreSongs(queue, listOf(radio), emptySet()) { false }.map { it.videoId })
    }

    @Test
    fun aRowGoesOnWithoutWhatWasJustHeard() {
        fun heard(vararg ids: String) = ids.withIndex().associate { (i, id) -> song(id).sameSong() to i.toLong() }
        assertEquals("cdab", mixFrom(queue("abcd"), 2, emptyMap()).ids())
        assertEquals("cdb", mixFrom(queue("abcd"), 2, heard("a")).ids())
        // Mostly heard songs, as in Recently played: they stay, longest ago first.
        assertEquals("adbc", mixFrom(queue("abcd"), 0, heard("b", "c")).ids())
    }

    @Test
    fun theSameSongTwiceKeepsTwoKeys() {
        assertEquals(listOf("a#1", "b#1", "a#2"), queueKeys(queue("aba")))
    }

    @Test
    fun aSavedPositionCountsOnlyForItsSong() {
        assertEquals(1500L, savedPosition("1500 abc", "abc"))
        assertNull(savedPosition("1500 abc", "xyz"))
        assertNull(savedPosition(null, "abc"))
        assertNull(savedPosition("abc", "abc"))
    }

    @Test
    fun aPausedDownloadCarriesOnWithoutDoublingWhatItHas() {
        // The file is ahead of the list: carry on where the list ends and cut the rest.
        assertEquals(6L, resumeAt(6L, 9L))
        assertEquals(4L, resumeAt(6L, 4L))
        assertEquals(0L, resumeAt(6L, -1L))
        val file = File.createTempFile("song", ".part")
        try {
            file.writeText("abcdefxyz")
            RandomAccessFile(file, "rw").use { open ->
                cutAt(open.channel, 6L)
                open.write("ghi".toByteArray())
            }
            assertEquals("abcdefghi", file.readText())
        } finally {
            file.delete()
        }
    }
}
