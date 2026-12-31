/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicOrVideoTest {
    private fun song(title: String, artist: String, duration: String = "3:30", id: String = title) = Song(id, title, artist, null, duration)

    @Test
    fun videosAreRecognized() {
        listOf(song("Action Monster Big Movie", "Anime Made By", "18:27"), song("Season recap, episode 3", "Somebody"), song("Elden Ring gameplay", "Somebody"),
            song("Door repair tutorial", "Somebody"), song("Official Trailer", "Studio"), song("My day #shorts", "Somebody", "0:40")).forEach { assertTrue(it.title, isClearlyVideo(it)) }
        listOf(song("How to Save a Life", "The Fray"), song("Trailer Park Queen", "Somebody"), song("Popular Monster (Official Video)", "Falling In Reverse"),
            song("Chain Reaction", "Somebody"), song("Rain", "Somebody - Topic", "21:00"), song("Reckless & Relentless (Full Album)", "Somebody", "48:10"),
            song("Unknown upload", "Somebody")).forEach { assertFalse(it.title, isClearlyVideo(it)) }
        assertFalse("A song on an album", isClearlyVideo(song("Episode 1", "A Band").copy(albumId = "MPRE1")))
    }

    @Test
    fun onlyWhoeverMakesMusicIsAnArtist() {
        val checked = SongLinks(official = false, asked = 1)
        val songs = listOf(song("One", "Album Band"), song("Two", "Video Band"), song("Three", "Whatever"), song("Four", "Not asked yet"),
            song("Bandit Hill - Five (Official Video)", "A Label"), song("Five Again", "Album Band"))
        val links = mapOf("One" to SongLinks(albumId = "MPRE1", asked = 1), "Two" to SongLinks(official = true, asked = 1), "Three" to checked,
            songs[4].videoId to checked, "Five Again" to checked)
        val sense = MusicSense(songs, links)
        assertEquals(setOf("album band", "video band"), sense.artists)
        assertEquals(listOf("One", "Two", "Four", "Five Again"), songs.filter(sense::givesArtist).map { it.title })
        // Out of a playlist an unknown upload needs a title like a song's.
        assertEquals(songs.map { it.title } - "Three", songs.filter(sense::isSongOfList).map { it.title })
        // What YouTube Music calls a song is one, whatever its name.
        assertFalse(MusicSense(emptyList(), mapOf("x" to SongLinks(official = true))).isVideo(song("Interview", "Band", id = "x")))
    }

    @Test
    fun aPlaylistOfVideosIsNoMusic() {
        assertTrue(AccountListSongs(total = 1, videos = 1).isVideos)
        assertFalse(AccountListSongs(total = 0, videos = 0).isVideos)
        assertFalse(AccountListSongs(total = 10, videos = 2).isVideos)
        assertFalse(AccountListSongs(listOf(StoredSong("a", "A", "B")), total = 9, videos = 8).isVideos)
        assertFalse("Read before videos were counted", AccountListSongs().isVideos)
    }
}
