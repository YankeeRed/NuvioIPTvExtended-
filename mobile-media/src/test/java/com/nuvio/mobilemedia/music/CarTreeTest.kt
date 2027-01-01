/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Android Auto is shown, and what a tap or a spoken request plays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CarTreeTest {
    private fun song(id: String, title: String = "Song $id") = Song(videoId = id, title = title, artist = "Band", thumbnailUrl = "https://example.com/$id.jpg")
    private var asked = 0
    private val music = object : CarMusic {
        override fun recent() = listOf(song("r"))
        override fun liked() = listOf(song("a"), song("b"), song("b"), song("c"))
        override fun downloaded() = emptyList<Song>()
        override fun ownPlaylists() = listOf(
            StoredPlaylist("p|1", "Road Trip", listOf(StoredSong("x", "X", "Band"), StoredSong("y", "Y", "Band"))), StoredPlaylist("p2", "Empty"),
        )
        override fun accountPlaylists() = listOf(MusicAccountPlaylist("PL1", "Gym", null))
        override suspend fun accountSongs(id: String) = listOf(song("g1"), song("g2")).also { asked++ }
        override suspend fun search(words: String) = if (words == "nothing") emptyList() else listOf(song("found", words))
    }
    private val tree = CarTree(music, CarWords("Recent", "Liked songs", "Playlists", "Downloaded", "Shuffle all", "In the app", "YouTube Music"))

    @Test fun fourTabsAndTheirLists() = runBlocking {
        val tabs = tree.children(CarTree.ROOT)
        assertEquals(listOf("Recent", "Liked songs", "Playlists", "Downloaded"), tabs.map { it.title })
        assertTrue(tabs.all { it.opens })
        assertEquals(listOf("Shuffle all", "Song a", "Song b", "Song c"), tree.children(CarTree.LIKED).map { it.title })
        assertEquals(listOf("Song r"), tree.children(CarTree.RECENT).map { it.title })
        assertEquals(listOf("Road Trip" to "In the app", "Gym" to "YouTube Music"), tree.children(CarTree.PLAYLISTS).map { it.title to it.group })
    }

    @Test fun aTapPlaysTheWholeListFromThere() = runBlocking {
        val second = tree.children(CarTree.LIKED)[2]
        val queue = tree.tapped(second.id)!!
        assertEquals(listOf("a", "b", "c"), queue.songs.map { it.videoId })
        assertEquals(1, queue.start)
        assertFalse(queue.shuffle)
        assertTrue(tree.tapped(tree.children(CarTree.LIKED)[0].id)!!.shuffle)
        // A playlist whose id has the separator in it.
        val own = tree.children(CarTree.PLAYLISTS)[0]
        assertEquals("y", tree.tapped(tree.children(own.id)[2].id)!!.let { it.songs[it.start].videoId })
        assertNull(tree.tapped("song|liked|gone"))
        assertNull(tree.tapped("rubbish"))
    }

    @Test fun aPlaylistOnYouTubeIsAskedForOnce() = runBlocking {
        val gym = tree.children(CarTree.PLAYLISTS)[1]
        val songs = tree.children(gym.id)
        assertEquals("g2", tree.tapped(songs[2].id)!!.let { it.songs[it.start].videoId })
        assertEquals(1, asked)
    }

    @Test fun spokenRequests() = runBlocking {
        assertEquals(listOf("x", "y"), tree.spoken("road trip playlist")!!.songs.map { it.videoId })
        assertEquals(listOf("g1", "g2"), tree.spoken("Gym")!!.songs.map { it.videoId })
        assertEquals("found", tree.spoken("Popular Monster")!!.songs.single().videoId)
        assertTrue(tree.spoken(null)!!.shuffle)
        assertTrue(tree.spoken("liked songs")!!.shuffle)
        assertNull(tree.spoken("nothing"))
    }

    @Test fun onlyPicturesFromAListCanBeOpened() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val link = CarArt.link(context, "https://example.com/a.jpg")!!
        assertEquals("content", link.scheme)
        assertEquals("https://example.com/a.jpg", CarArt.picture(link.lastPathSegment))
        assertNull(CarArt.picture(Uri.parse("content://x/else").lastPathSegment))
        assertNull(CarArt.link(context, "file:///data/secret"))
        assertFalse(CarMusicService.mayLook(context, "com.example.nosy", 12345))
        // Calling itself Android Auto isn't enough.
        assertFalse(CarMusicService.mayLook(context, "com.google.android.projection.gearhead", 12345))
    }
}
