package com.nuvio.app.features.search

import com.nuvio.app.features.cloud.playbackVideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InternetArchiveFilesTest {
    @Test
    fun `what somebody types is no command`() {
        val query = InternetArchiveFiles.queryOf("Dune: (part) \"two\" ", "movies")!!
        assertTrue(query.startsWith("(title:(dune part two) OR creator:(dune part two)) AND mediatype:movies"))
        assertNull(InternetArchiveFiles.queryOf(" ?! ", "movies"))
    }

    @Test
    fun `results are sorted by what they are`() {
        val finds = InternetArchiveFiles.finds(
            """{"response":{"docs":[
            {"identifier":"a","title":"A film","mediatype":"movies","year":1968,"creator":["One","Two","Three"]},
            {"identifier":"b","title":["A book read aloud"],"mediatype":"audio","collection":["librivoxaudio"]},
            {"identifier":"c","mediatype":"software","collection":["softwarelibrary_msdos_games"]},
            {"identifier":"d","title":"A tool","mediatype":"software"},{"title":"No identifier"}]}}""",
        )
        assertEquals(listOf(EverythingKind.Video, EverythingKind.Books, EverythingKind.Games, EverythingKind.Other), finds.map { it.kind })
        assertEquals(ArchiveFind("a", "A film", "One, Two", "1968", EverythingKind.Video), finds[0])
        assertEquals("c", finds[2].title)
        assertFails { InternetArchiveFiles.finds("""{"error":"bad query"}""") }
    }

    @Test
    fun `an item shows what can be used`() {
        val item = InternetArchiveFiles.item(
            """{"metadata":{"identifier":"film_1","title":"A film"},"files":[
            {"name":"Disc 1/A film & more.mp4","size":"100"},{"name":"book.epub","size":"5"},{"name":"book_lcp.epub"},{"name":"book_encrypted.pdf"},
            {"name":"locked.pdf","private":"true"},{"name":"book_jp2.zip"},{"name":"film_1_meta.xml"},{"name":"film_1.thumbs/1.jpg"}]}""",
        )!!
        assertEquals(listOf("A film & more.mp4", "book.epub"), item.files.map { it.name })
        assertEquals(listOf(true, false), item.files.map { it.playable })
        assertEquals("https://archive.org/download/film_1/Disc%201/A%20film%20%26%20more.mp4", item.files[0].playbackUrl)
        assertEquals("film_1", InternetArchiveFiles.idOf(item.stableKey))
        assertTrue(item.playbackVideoId(item.files[0]).startsWith(item.stableKey))
        assertNull(InternetArchiveFiles.idOf("torbox:Torrent:5"))
        assertNull(InternetArchiveFiles.item("{}"))
    }
}
