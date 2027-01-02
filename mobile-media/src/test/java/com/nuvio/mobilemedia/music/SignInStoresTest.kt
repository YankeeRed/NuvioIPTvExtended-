/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import org.junit.Assert.assertEquals
import org.junit.Test

class SignInStoresTest {
    @Test fun wordsAndSwitchesComeBackAsTheyWere() {
        val held = mapOf("username" to "a \"b\" ♥", "session_key" to "1234", "enabled" to true)
        assertEquals(held, SignInStores.unpack(SignInStores.pack(held + ("until" to 12L) + ("nothing" to null))))
        assertEquals(emptyMap<String, Any>(), SignInStores.unpack("[]"))
    }

    @Test fun everySignInHasItsPlace() {
        assertEquals(
            setOf("youtube", "youtube_music", "media_sources", "spotify", "spotify_app", "lastfm", "music_keys", "webdav", "navidrome", "google_drive", "internet_archive"),
            SignInStores.ids,
        )
    }
}
