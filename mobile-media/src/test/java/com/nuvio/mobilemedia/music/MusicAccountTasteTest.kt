package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicAccountTasteTest {
    private var next = 0
    private fun song(title: String, artist: String, duration: String? = "3:30", album: String? = null) =
        Song(videoId = "v${next++}", title = title, artist = artist, thumbnailUrl = null, durationText = duration, albumName = album, albumId = album)

    @Test
    fun onlySongsAreTakenFromTheHistory() {
        val watched = listOf(
            song("Creep", "Radiohead"),
            song("Pain", "Three Days Grace - Topic"),
            song("Watch The World Burn", "FallingInReverseVEVO"),
            song("Treaty Oak Revival - Missed Call (Official Video)", "Somebody"),
            song("I built a house in 100 days", "Some YouTuber", "14:10"),
            song("Radiohead talk for an hour", "Radiohead", "14:10"),
            song("Pain live interview", "Three Days Grace - Topic"),
        )
        assertEquals(watched.take(4), songsIn(watched, setOf("radiohead")))
    }

    @Test
    fun likedSongsWithoutLinksStillGiveArtists() {
        val songs = listOf(song("Creep", "Radiohead"), song("HEY MISTER", "Sueco"), song("Karma Police", "Radiohead"), song("Song", "Followed Band"))
        val artists = namedArtists(songs, setOf("followed band"))
        assertEquals(listOf("Radiohead" to 2, "Sueco" to 1), artists.map { it.name to it.songs.size })
    }

    @Test
    fun singlesAreNoAlbums() {
        assertTrue(isLibraryAlbum(listOf(song("Pain", "Three Days Grace", album = "One-X"))))
        assertFalse(isLibraryAlbum(listOf(song("HEY MISTER", "Sueco", album = "Hey Mister"))))
        assertTrue(isLibraryAlbum(listOf(song("One", "A", album = "One"), song("Two", "A", album = "One"))))
    }

    @Test
    fun foundLinksAreAdded() {
        val linked = song("Pain", "Three Days Grace").with(SongLinks("UC1", "MPRE1", "One-X"))
        assertEquals(listOf("UC1", "MPRE1", "One-X"), listOf(linked.artistId, linked.albumId, linked.albumName))
    }

    @Test
    fun songsYouTubeMusicDoesntKnowAreNotAskedForAgain() {
        val links = linksOf(listOf("a", "b"), listOf(Song("a", "Pain", "Three Days Grace", null, artistId = "UC1", albumId = "MPRE1", albumName = "One-X")))
        assertEquals(mapOf("a" to SongLinks("UC1", "MPRE1", "One-X", asked = 1), "b" to SongLinks(asked = 1)), links)
        val types = mapOf("a" to "MUSIC_VIDEO_TYPE_OMV", "b" to "MUSIC_VIDEO_TYPE_UGC")
        assertEquals(listOf(true, false, false), linksOf(listOf("a", "b", "c"), emptyList(), types).values.map { it.official })
    }

    @Test
    fun geminisAnswerIsRead() {
        val answer = "```json\n{\"songs\":[{\"title\":\"Animals\",\"artist\":\"Nickelback\"},{\"title\":\"\",\"artist\":\"x\"},{\"title\":\"animals\",\"artist\":\"nickelback\"}]}\n```"
        assertEquals(listOf(SongIdea("Animals", "Nickelback")), MusicGeminiPicks.ideasIn(answer))
        assertEquals(emptyList<SongIdea>(), MusicGeminiPicks.ideasIn("Sorry"))
    }

    @Test
    fun onlyTheRightSongIsTaken() {
        val right = song("Hip To Be Scared (feat. Jacoby Shaddix)", "Ice Nine Kills")
        val results = listOf(song("Hip To Be Scared", "Cover Band"), song("The Shower Scene", "Ice Nine Kills"), right).map { SearchResult.Track(it) }
        assertEquals(right, MusicGeminiPicks.songFor(SongIdea("Hip to Be Scared", "Ice Nine Kills"), results))
        assertNull(MusicGeminiPicks.songFor(SongIdea("Hip to Be Scared", "Ice Nine"), listOf(SearchResult.Track(song("Other", "Ice Nine")))))
    }

    @Test
    fun knownSongsAndTooManyOfOneArtistAreLeftOut() {
        val known = listOf(song("Creep", "Radiohead"))
        val found = listOf(song("Creep", "Radiohead"), song("A", "Band"), song("B", "Band"), song("C", "Band"), song("A", "Other"))
        assertEquals(listOf(found[1], found[2], found[4]), MusicGeminiPicks.newSongs(found, known))
    }

    @Test
    fun theGeminiRowStartsOffAlsoAfterAnUpdate() {
        assertFalse(MusicHomeLayout().shows(MusicHomeRow.GEMINI))
        val old = homeLayoutOf(listOf(MusicHomeRow.SERVICE, MusicHomeRow.MADE_FOR_YOU, MusicHomeRow.QUICK_PICKS), setOf(MusicHomeRow.RECENTS))
        assertEquals(listOf(MusicHomeRow.SERVICE, MusicHomeRow.MADE_FOR_YOU, MusicHomeRow.GEMINI, MusicHomeRow.QUICK_PICKS), old.order.take(4))
        assertEquals(setOf(MusicHomeRow.RECENTS, MusicHomeRow.GEMINI), old.hidden)
        assertEquals(MusicHomeRow.entries.toSet(), old.order.toSet())
        assertTrue(homeLayoutOf(MusicHomeRow.entries, emptySet()).shows(MusicHomeRow.GEMINI))
    }
}
