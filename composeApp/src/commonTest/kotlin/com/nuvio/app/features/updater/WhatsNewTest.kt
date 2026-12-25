package com.nuvio.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class WhatsNewTest {
    private var saved: String? = null
    private var fetched = 0
    private var answer: () -> String = { "fetched" }
    private val notes = WhatsNewNotes({ saved }, { saved = it }, { fetched++; answer() })

    @Test
    fun `notes kept with the download are used without asking again`() = runTest {
        notes.remember("1.2", "kept")
        assertEquals("kept", notes.of("1.2"))
        assertEquals(0, fetched)
    }

    @Test
    fun `another version's notes are fetched once and kept`() = runTest {
        notes.remember("1.3", "of an update that wasn't installed")
        assertEquals("fetched", notes.of("1.2"))
        assertEquals("fetched", notes.of("1.2"))
        assertEquals(1, fetched)
    }

    @Test
    fun `without notes or a connection there is nothing`() = runTest {
        answer = { error("offline") }
        assertNull(notes.of("1.2"))
        answer = { " " }
        assertNull(notes.of("1.2"))
        assertNull(saved)
        saved = "broken"
        answer = { "fetched" }
        assertEquals("fetched", notes.of("1.2"))
    }
}
