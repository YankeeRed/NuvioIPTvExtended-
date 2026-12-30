package com.nuvio.mobilemedia.music

import com.music.bitchord.data.model.Song
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicImportTest {
    private fun song(id: String, title: String, artist: String, duration: String = "3:30") = Song(id, title, artist, null, duration)
    private fun stored(id: String) = StoredSong(id, id, "x", null)

    @Test
    fun exportifyFilesAreRead() {
        val csv = "\uFEFF\"Track URI\",\"Track Name\",\"Artist URI(s)\",\"Artist Name(s)\",\"Album Name\",\"Track Duration (ms)\"\r\n" +
            "\"spotify:track:1\",\"Hey, \"\"You\"\"\",\"a\",\"Neon Harbour,Mara Vale\",\"Open Water\",\"210500\"\r\n\"spotify:track:2\",\"Glass\",\"b\",\"Mara Vale\",\"\",\"\"\n"
        val list = MusicImportFiles.read("road_trip.csv", csv.toByteArray()).single()
        assertEquals("road trip", list.name)
        assertEquals(listOf(ImportTrack("Hey, \"You\"", "Neon Harbour, Mara Vale", "Open Water", 210), ImportTrack("Glass", "Mara Vale")), list.tracks)
    }

    @Test
    fun oneTableCanHoldSeveralPlaylists() {
        val csv = "Track name,Artist name,Album,Playlist name\nA,X,,Gym\nB,Y,,Sleep\nC,Z,,Gym"
        assertEquals(listOf("Gym" to 2, "Sleep" to 1), MusicImportFiles.readText("My Library.csv", csv).map { it.name to it.tracks.size })
    }

    @Test
    fun spotifysOwnDataIsReadFromItsZip() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                listOf(
                    "Spotify Account Data/Playlist1.json" to """{"playlists":[{"name":"Gym","items":[{"track":{"trackName":"A","artistName":"X","albumName":"L"}},{"track":null}]}]}""",
                    "Spotify Account Data/YourLibrary.json" to """{"tracks":[{"artist":"Y","album":"M","track":"B"}],"albums":[]}""",
                    "Spotify Account Data/StreamingHistory0.json" to """[{"endTime":"2026","trackName":"Z"}]""",
                    "Spotify Account Data/Read Me.pdf" to "x",
                ).forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
            }
        }.toByteArray()
        assertEquals(listOf(ImportList("Gym", listOf(ImportTrack("A", "X", "L"))), ImportList(MusicImportFiles.LIKED, listOf(ImportTrack("B", "Y", "M")))),
            MusicImportFiles.read("my_spotify_data.zip", zip))
    }

    @Test
    fun pastedLinesAreRead() {
        assertEquals(listOf(ImportTrack("Night Drive", "Neon Harbour"), ImportTrack("Glass - Live", "Mara Vale")),
            MusicImportFiles.lines("1. Neon Harbour - Night Drive\n\nnothing here\nMara Vale – Glass - Live"))
    }

    @Test
    fun onlySongsOfTheRightArtistAreTakenUnasked() {
        val track = ImportTrack("Night Drive", "Neon Harbour", seconds = 210)
        val right = song("1", "Night Drive", "Neon Harbour")
        assertEquals("1", decide(track, listOf(song("0", "Night Drive", "Somebody Else"), right), emptyList()).song?.videoId)
        assertEquals("1", decide(track, listOf(song("0", "Other", "Somebody Else")), listOf(right)).song?.videoId)
        val unsure = decide(track, listOf(song("0", "Night Drive", "Somebody Else")), emptyList())
        assertEquals(ImportState.UNSURE to listOf("0"), unsure.state to unsure.choices.map { it.videoId })
        assertEquals(ImportState.MISSING, decide(track, emptyList(), emptyList()).state)
    }

    @Test
    fun songsKeepTheirOrderAndThePlaylistsOwnChanges() {
        val job = ImportJob("j", "Gym", listOf("a", "b", "c", "d").map { ImportSong(ImportTrack(it, "x"), ImportState.FOUND, stored(it)) })
        // "b" was found last, "mine" was added by hand and "c" was taken out again.
        assertEquals(listOf("a", "b", "mine", "d"), placed(listOf("a", "mine", "d").map(::stored), job, 1).map { it.videoId })
        assertEquals(listOf("a", "mine"), placed(listOf(stored("mine")), job, 0).map { it.videoId })
        assertEquals(listOf("a"), placed(listOf(stored("a")), job, 0).map { it.videoId })
    }

    @Test
    fun importingAgainOnlyLooksForNewSongs() {
        val before = ImportJob("j", "Gym", listOf(ImportSong(ImportTrack("A", "X"), ImportState.FOUND, stored("a"))))
        val again = jobFor(ImportList("Gym", listOf(ImportTrack("New", "X"), ImportTrack("A", "X"), ImportTrack("a", "x"))), before)
        assertEquals("j", again.id)
        assertEquals(listOf(ImportState.WAITING, ImportState.FOUND), again.songs.map { it.state })
    }

    @Test
    fun spotifysAnswersAreReadInBothShapes() {
        val lists = SpotifyAnswers.root("""{"items":[{"id":"1","name":"Gym","images":[{"url":"https://c/1"}],"tracks":{"total":3}},{"id":"2","name":"New","images":null,"items":{"total":5}},null]}""")!!
        assertEquals(listOf(SpotifyList("1", "Gym", 3, "https://c/1"), SpotifyList("2", "New", 5)), SpotifyAnswers.lists(lists))
        val track = """{"type":"track","name":"A","artists":[{"name":"X"},{"name":"Y"}],"album":{"name":"L"},"duration_ms":200500}"""
        val page = SpotifyAnswers.root("""{"items":[{"track":$track},{"track":true,"item":$track},{"track":null},{"item":{"type":"episode","name":"E","artists":[]}}],"next":"https://evil.example/x"}""")!!
        assertEquals(List(2) { ImportTrack("A", "X, Y", "L", 200) }, SpotifyAnswers.tracks(page))
        assertNull(SpotifyAnswers.next(page))
        assertTrue(SpotifyAnswers.next(SpotifyAnswers.root("""{"next":"https://api.spotify.com/v1/x"}""")!!) != null)
    }
}
