/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InternetArchiveTest {
    private val concert = ArchiveRead.album(ArchiveRead.tree("""{"metadata":{"identifier":"bs2017","title":"Billy Example Live at The Saint on 2017-08-29","creator":"Billy Example",
        "date":"2017-08-29","mediatype":"etree","collection":["BillyExample","etree","fav-somebody"]},"files":[
        {"name":"10 Ripple.mp3","format":"VBR MP3","original":"10 Ripple.flac","title":"Ripple","length":"05:29","bitrate":"182","size":"7000000"},
        {"name":"10 Ripple.flac","format":"Flac","title":"Ripple","length":"329.09","size":"35000000"},
        {"name":"10 Ripple.ogg","format":"Ogg Vorbis","original":"10 Ripple.flac","length":"327"},
        {"name":"10 Ripple.png","format":"PNG","original":"10 Ripple.flac"},
        {"name":"2 Loser.shn","format":"Shorten","title":"Loser","length":"232.58","private":"true"},
        {"name":"2 Loser.mp3","format":"VBR MP3","original":"2 Loser.shn","length":"08:52","bitrate":"179"},
        {"name":"3 Hidden.flac","format":"24bit Flac","title":"Hidden","private":"true"},
        {"name":"info.txt","format":"Text"}]}"""))!!

    @Test fun aConcertIsItsSongsInOrderInEveryFormThatPlays() {
        assertEquals(listOf("Loser" to 532, "Ripple" to 329), concert.tracks.map { it.title to it.seconds })
        assertEquals(listOf(ArchiveFormat.FLAC, ArchiveFormat.MP3, ArchiveFormat.OGG), concert.tracks[1].files.map { it.format })
        assertEquals("The Saint", ArchiveRead.place(concert.show))
        assertEquals("https://archive.org/services/img/BillyExample", concert.show.cover)
    }

    @Test fun theFormFollowsTheConnection() {
        val ripple = concert.tracks[1]
        assertEquals("10 Ripple.flac", ripple.pick(lossless = true).name)
        assertEquals("10 Ripple.mp3", ripple.pick(lossless = false).name)
        assertEquals("2 Loser.mp3", concert.tracks[0].pick(lossless = true).name)
        val song = ArchiveRead.song(concert.show, ripple, ripple.pick(true))
        assertEquals("https://archive.org/download/bs2017/10%20Ripple.flac", song.localUri)
        assertEquals("bs2017", ArchiveRead.showOf(song.videoId))
        assertEquals("5:29", song.durationText)
    }

    @Test fun whatIsTypedIsNeverACommand() {
        assertEquals("(title:(grateful dead) OR creator:(grateful dead)) AND (year:1977 OR title:1977)", ArchiveRead.searchFor("Grateful Dead 1977"))
        assertEquals("(title:(a or b) OR creator:(a or b))", ArchiveRead.searchFor("a) OR (b:*"))
        assertEquals("", ArchiveRead.searchFor("  \"(* "))
        assertNull(ArchiveRead.songSearch("***", "Somebody"))
        assertTrue("creator:(\"smashing pumpkins\")" in ArchiveRead.songSearch("1979 (Remastered)", "The Smashing Pumpkins")!!)
    }

    @Test fun theSameSongUnderAnotherSpelling() {
        assertEquals(ArchiveRead.plain("Dust in a Baggie"), ArchiveRead.plain("Dust In A Baggie > Meet Me at the Creek"))
        assertFalse(ArchiveRead.plain("Fire") == ArchiveRead.plain("Fire on the Mountain"))
    }

    @Test fun signInAnswers() {
        assertEquals(ArchiveSignIn.NO_ACCOUNT, ArchiveRead.account(ArchiveRead.tree("""{"success":false,"values":{"reason":"account_not_found"},"version":1}""")).first)
        assertEquals(ArchiveSignIn.WRONG_PASSWORD, ArchiveRead.account(ArchiveRead.tree("""{"success":false,"values":{"reason":"account_bad_password"}}""")).first)
        assertEquals(ArchiveSignIn.REFUSED, ArchiveRead.account(null).first)
        val (result, account) = ArchiveRead.account(ArchiveRead.tree("""{"success":true,"values":{"screenname":"Harbour Fan","itemname":"@harbour_fan",
            "cookies":{"logged-in-user":"a%40b.c; expires=Thu; path=/","logged-in-sig":"123 456; path=/"}}}"""))
        assertEquals(ArchiveSignIn.OK, result)
        assertEquals(ArchiveAccount("Harbour Fan", "harbour_fan", "a%40b.c", "123 456"), account)
    }

    @Test fun aRefusedFavoriteIsNotTakenForSaved() {
        assertTrue(InternetArchiveStore.refused("""<result type="error" code="internal_error"><message>You must be logged in</message></result>"""))
        assertTrue(InternetArchiveStore.refused("""{"success": false}"""))
        assertTrue(InternetArchiveStore.refused(""))
        assertFalse(InternetArchiveStore.refused("""{"success":true}"""))
    }

    @Test fun someBandsOnlyAllowListening() {
        fun album(collection: String) = ArchiveRead.album(ArchiveRead.tree("""{"metadata":{"identifier":"a","title":"A","mediatype":"etree","collection":["etree"$collection]},"files":[]}"""))!!
        assertTrue(album("").downloads)
        assertEquals(false, album(""","stream_only"""").downloads)
        assertTrue(concert.downloads)
    }

    @Test fun freeSongsCanBeDownloaded() {
        val song = ArchiveRead.song(concert.show, concert.tracks[0], concert.tracks[0].pick(true))
        assertTrue(song.canDownload())
        assertEquals(false, song.copy(videoId = "local:1").canDownload())
    }

    @Test fun jamendoSaysWhatCanBeDownloaded() {
        fun answer(track: String) = JamendoRead.download("""{"headers":{"status":"success","code":0},"results":[$track]}""")
        assertEquals("https://prod-1.storage.jamendo.com/download/track/1/flac/", answer("""{"id":"1","audiodownload":"https:\/\/prod-1.storage.jamendo.com\/download\/track\/1\/flac\/","audiodownload_allowed":true}"""))
        assertEquals(null, answer("""{"id":"1","audiodownload":"","audiodownload_allowed":false}"""))
    }
}
