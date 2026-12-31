package com.nuvio.mobilemedia.music

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicBackupTest {
    private fun song(id: String, path: String? = null, uri: String? = null) = StoredSong(id, "Song $id", "Artist", localUri = uri, localPath = path)

    @Test fun nothingIsDoubledOrTakenAway() {
        val own = SavedMusicLibrary(liked = listOf(song("a")), playlists = listOf(StoredPlaylist("1", "Mine", listOf(song("a")))))
        val saved = SavedMusicLibrary(liked = listOf(song("b"), song("a")),
            playlists = listOf(StoredPlaylist("1", "Old name", listOf(song("a"), song("c"))), StoredPlaylist("2", "Other")),
            artists = listOf(SavedLibraryItem("x", "Artist")))
        val both = own.plus(saved)
        assertEquals(listOf("a", "b"), both.liked.map { it.videoId })
        assertEquals(listOf("Mine", "Other"), both.playlists.map { it.name })
        assertEquals(listOf("a", "c"), both.playlists.first().songs.map { it.videoId })
        assertEquals(1, both.artists.size)
        assertEquals(both, both.plus(saved))
    }

    @Test fun whatThisPhoneSaysAboutASongCounts() {
        val own = SavedMusicLibrary(liked = listOf(song("a")), disliked = listOf(song("b")))
        val both = own.plus(SavedMusicLibrary(liked = listOf(song("b"), song("c")), disliked = listOf(song("a"), song("d"))))
        assertEquals(listOf("a", "c"), both.liked.map { it.videoId })
        assertEquals(listOf("b", "d"), both.disliked.map { it.videoId })
    }

    @Test fun filesOfTheOldPhoneStayBehind() {
        val library = SavedMusicLibrary(liked = listOf(song("a", path = "/old/a.m4a"), song("local:1"), song("b", uri = "content://b"))).withoutLocalFiles()
        assertEquals(listOf(song("a")), library.liked)
    }

    @Test fun thePlaysOfTwoPhonesBecomeOneLine() {
        fun play(at: Long, id: String, before: Int = 0) = MusicPlay(at, id, id, "Artist", before = before)
        val own = listOf(play(10, "a"), play(30, "b"), play(40, "c", before = 3))
        val all = withPlays(own, listOf(play(10, "a"), play(20, "a"), play(5, "c", before = 9)))
        assertEquals(listOf(10L, 20L, 30L, 40L), all.map { it.at })
        assertEquals(all, withPlays(all, own))
    }
}
