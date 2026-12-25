package com.nuvio.app.features.search

import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryItemType
import com.nuvio.app.features.downloads.fileDownloadName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EverythingSearchTest {
    private fun item(name: String, vararg files: String) = CloudLibraryItem(
        providerId = "torbox", providerName = "TorBox", id = name, type = CloudLibraryItemType.Torrent, name = name,
        files = files.mapIndexed { index, file -> CloudLibraryFile("$index", file, playable = file.endsWith(".mkv")) },
    )

    private fun kind(file: String, folder: String = "Folder") =
        EverythingSearch.kindOfFile(CloudLibraryFile("1", file, playable = file.endsWith(".mkv")), folder)

    @Test
    fun `files are sorted by what they are`() {
        assertEquals(EverythingKind.Video, kind("Dune.2021.mkv"))
        assertEquals(EverythingKind.Books, kind("Dune.epub"))
        assertEquals(EverythingKind.Games, kind("Zelda.nsp"))
        assertEquals(EverythingKind.Music, kind("01 Track.flac"))
        assertEquals(EverythingKind.Books, kind("Chapter 01.mp3", "Dune Audiobook"))
        assertEquals(EverythingKind.Games, kind("setup-1.bin", "The Witcher 3 [FitGirl Repack]"))
        assertEquals(EverythingKind.Other, kind("photos.zip"))
        assertEquals(EverythingKind.Other, kind("README"))
    }

    @Test
    fun `catalogs keep the kind their add-on gives them`() {
        assertEquals(EverythingKind.Video, EverythingSearch.kindOfCatalog("series"))
        assertEquals(EverythingKind.Books, EverythingSearch.kindOfCatalog("Audiobooks"))
        assertEquals(EverythingKind.Games, EverythingSearch.kindOfCatalog("games"))
        assertEquals(EverythingKind.Music, EverythingSearch.kindOfCatalog("podcast"))
        assertEquals(EverythingKind.Other, EverythingSearch.kindOfCatalog("other"))
    }

    @Test
    fun `every word of the search has to be there`() {
        assertTrue(EverythingSearch.matches("witcher 3", "The.Witcher.3.Wild.Hunt.GOTY"))
        assertTrue(EverythingSearch.matches("witcher", "TheWitcher3"))
        assertFalse(EverythingSearch.matches("witcher 2", "The.Witcher.3.Wild.Hunt"))
        assertFalse(EverythingSearch.matches("it", "Orbit"))
        assertFalse(EverythingSearch.matches("...", "Anything"))
    }

    @Test
    fun `a folder brings its files but not its extras`() {
        val items = listOf(
            item("Brandon Sanderson Collection", "Mistborn.epub", "Elantris.epub", "cover.jpg", "info.nfo"),
            item("Other", "Sanderson interview.txt"),
        )
        assertEquals(
            listOf("Sanderson interview.txt", "Mistborn.epub", "Elantris.epub"),
            EverythingSearch.cloudFiles(items, "sanderson").map { it.file.name },
        )
        assertEquals(listOf("Mistborn.epub"), EverythingSearch.cloudFiles(items, "sanderson mistborn").map { it.file.name })
    }

    @Test
    fun `a downloaded file keeps its ending`() {
        assertEquals("My Book_a1.epub", fileDownloadName("My Book.epub", "a1"))
        assertEquals("game_a1.7z", fileDownloadName("game.7z", "a1"))
        assertEquals("README_a1.bin", fileDownloadName("README", "a1"))
        assertEquals("a_b_a1.zip", fileDownloadName("a/b.zip", "a1"))
    }
}
