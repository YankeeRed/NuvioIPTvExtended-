/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnCopiesTest {
    private fun song(id: String, title: String, artist: String = "Neon Harbour", length: String? = "3:20") = Song(id, title, artist, null, length)
    private fun copy(id: String, title: String, suffix: String = "flac", kbps: Int = 900, length: String = "3:21") = OwnCopy(song("navidrome:$id", title, length = length), suffix, kbps)

    @Test fun theSameRecordingInItsBestForm() {
        val wanted = song("abcdefghijk", "Glass Garden")
        val copies = listOf(copy("1", "Glass Garden", "mp3", 320), copy("2", "Glass Garden"), copy("3", "Glass Garden (Live)"), copy("4", "Glass House"))
        assertEquals("navidrome:2", OwnCopies.best(wanted, copies)?.song?.videoId)
    }

    @Test fun anotherRecordingIsNotTakenForIt() {
        val wanted = song("abcdefghijk", "Glass Garden")
        assertNull(OwnCopies.best(wanted, listOf(copy("1", "Glass Garden (Live)"), copy("2", "Glass Garden", length = "6:02"))))
        assertNull(OwnCopies.best(wanted, listOf(OwnCopy(song("navidrome:3", "Glass Garden", "Somebody Else"), "flac", 900))))
        assertNull(OwnCopies.best(song("abcdefghijk", "Glass Garden", artist = ""), listOf(copy("2", "Glass Garden"))))
    }

    @Test fun aSmallFileIsNotBetterThanYouTube() {
        assertTrue(copy("1", "a").better)
        assertTrue(copy("1", "a", "mp3", 320).better)
        assertFalse(copy("1", "a", "mp3", 128).better)
        assertEquals("FLAC · 900 kbps", copy("1", "a").label)
    }

    @Test fun oneListOutOfAllPlaces() {
        val youtube = (1..10).map { SearchResult.Track(song("youtube0000".dropLast(2) + "%02d".format(it), "Song $it")) }
        val concert = archiveRow(ArchiveShow("c1", "Neon Harbour Live at Barton Hall on 1977-05-08", "Neon Harbour", "1977-05-08", "cover"))
        val list = oneList(emptyList(), youtube, OtherResults(own = listOf(song("navidrome:1", "Song 2")), free = listOf(concert)))
        assertEquals("navidrome:1", (list[0] as SearchResult.Track).song.videoId)
        assertEquals(11, list.size)
        assertEquals(1, list.count { it is SearchResult.Track && it.song.title == "Song 2" })
        assertEquals(concert, list[9])
        val opened = archiveShow((concert as SearchResult.Browse).item)!!
        assertEquals(listOf("c1", "Barton Hall", "Neon Harbour", "1977-05-08"), listOf(opened.id, opened.title, opened.by, opened.date))
        assertNull(archiveShow(BrowseItem("MPREb_1", "Album", "", null, BrowseType.ALBUM)))
    }

    @Test fun jamendoAnswers() {
        val songs = JamendoRead.tracks("""{"headers":{"status":"success","code":0},"results":[{"id":"1848357","name":"Glass Garden","duration":272,"artist_name":"Neon Harbour",
            "album_name":"","album_image":"","image":"https://example.com/i.jpg","audio":"https://prod-1.storage.jamendo.com/?trackid=1848357&format=mp32&from=app-devsite"},{"id":"2","name":"No sound","audio":""}]}""")
        val song = songs.single()
        assertEquals(listOf("jamendo:1848357", "4:32", "https://example.com/i.jpg", null), listOf(song.videoId, song.durationText, song.thumbnailUrl, song.albumName))
        assertEquals("https://prod-1.storage.jamendo.com/?trackid=1848357&from=app-devsite&format=flac", JamendoRead.link(song.localUri!!, ArchiveFormat.FLAC))
        assertTrue(song.isFree())
        val error = runCatching { JamendoRead.tracks("""{"headers":{"status":"failed","code":5},"results":[]}""") }.exceptionOrNull() as JamendoError
        assertTrue(error.wrongKey)
    }
}
