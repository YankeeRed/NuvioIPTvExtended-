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

    @Test
    fun linksAreFoundInWhatWasPasted() {
        val list = "37i9dQZF1DXcBWIGoYBM5M"
        assertEquals(
            listOf(SpotifyLink("playlist", list), SpotifyLink("album", "4aawyAB9vmqN3uQ7FjRGTy"), SpotifyLink("show", "4rOoJ6Egrf8K2IrywzwOMk")),
            SpotifyLinks.read("Listen: https://open.spotify.com/intl-de/playlist/$list?si=abc\nspotify:album:4aawyAB9vmqN3uQ7FjRGTy https://open.spotify.com/show/4rOoJ6Egrf8K2IrywzwOMk\nhttps://open.spotify.com/user/me/playlist/$list"),
        )
        assertTrue(SpotifyLinks.read("https://example.com/playlist/$list").isEmpty())
        assertEquals(listOf("https://spotify.link/AbC1"), SpotifyLinks.short("see https://spotify.link/AbC1 ok"))
    }

    @Test
    fun spotifysPublicPageGivesItsKey() {
        fun page(anonymous: Boolean) = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"episode","name":"One","subtitle":"Salt and Stories"}},""" +
            """"settings":{"session":{"accessToken":"abc","accessTokenExpirationTimestampMs":1,"isAnonymous":$anonymous}}}}}}</script></html>"""
        assertEquals("abc" to true, SpotifyWebAnswers.key(page(true)))
        assertEquals("abc" to false, SpotifyWebAnswers.key(page(false)))
        assertEquals("Salt and Stories", SpotifyWebAnswers.showName(page(true)))
        assertNull(SpotifyWebAnswers.key("<html></html>"))
    }

    @Test
    fun theWebPlayersAnswersAreRead() {
        val artists = """"artists":{"items":[{"profile":{"name":"Neon Harbour"},"uri":"a"},{"profile":{"name":"Mara Vale"},"uri":"b"}]}"""
        fun row(text: String) = SpotifyAnswers.root(text)!!
        val song = ImportTrack("Glass", "Neon Harbour, Mara Vale", "Open Water", 210)
        // A playlist's row, one of Liked songs, and one of an album.
        assertEquals(song, SpotifyWebAnswers.track(row("""{"itemV2":{"__typename":"TrackResponseWrapper","data":{"__typename":"Track","name":"Glass",$artists,"albumOfTrack":{"name":"Open Water"},"trackDuration":{"totalMilliseconds":210500}}}}""")))
        assertEquals(song, SpotifyWebAnswers.track(row("""{"track":{"_uri":"x","data":{"__typename":"Track","name":"Glass",$artists,"albumOfTrack":{"name":"Open Water"},"duration":{"totalMilliseconds":210500}}}}""")))
        assertEquals(song.copy(album = ""), SpotifyWebAnswers.track(row("""{"track":{"name":"Glass",$artists,"duration":{"totalMilliseconds":210500}}}""")))
        assertNull(SpotifyWebAnswers.track(row("""{"itemV2":{"data":{"__typename":"Episode","name":"One"}}}""")))
        val library = row("""{"totalCount":3,"items":[{"item":{"data":{"__typename":"PseudoPlaylist","uri":"spotify:collection","name":"Liked Songs","count":4}}},""" +
            """{"item":{"data":{"__typename":"Playlist","uri":"spotify:playlist:p1","name":"Gym","images":{"items":[{"sources":[{"url":"https://i/1","width":null}]}]}}}},""" +
            """{"item":{"data":{"__typename":"Podcast","uri":"spotify:show:s1","name":"Salt and Stories","publisher":{"name":"Shoreline"},"coverArt":{"sources":[{"url":"https://i/s","width":64},{"url":"https://i/b","width":300}]}}}}]}""")
        assertEquals(listOf(SpotifyList("p1", "Gym", null, "https://i/1"), SpotifyList("s1", "Salt and Stories", null, "https://i/b", show = true, by = "Shoreline")), SpotifyWebAnswers.library(library))
        assertEquals(mapOf("fetchPlaylist" to "a".repeat(64)), SpotifyWebAnswers.hashes("x=new l(\"fetchPlaylist\",\"query\",\"${"a".repeat(64)}\",null)"))
    }

    @Test
    fun aPodcastIsOnlyFollowedWhenItsNameFits() {
        fun podcast(id: String, title: String, by: String) = com.music.bitchord.data.model.BrowseItem(id, title, by, null, com.music.bitchord.data.model.BrowseType.PODCAST)
        val found = listOf(podcast("1", "Salt & Stories", "Somebody"), podcast("2", "Salt and Stories!", "Someone else"), podcast("3", "Salt and Stories", "Podcast • Shoreline"))
        assertEquals("3", podcastFor(SpotifyList("s", "Salt and Stories", null, show = true, by = "Shoreline"), found)?.browseId)
        assertEquals("2", podcastFor(SpotifyList("s", "Salt and Stories", null, show = true), found)?.browseId)
        assertNull(podcastFor(SpotifyList("s", "Night Ferry", null, show = true, by = "Shoreline"), found))
    }
}
