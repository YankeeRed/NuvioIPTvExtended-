package com.nuvio.app.features.livetv

import com.nuvio.app.features.livetv.data.XmltvParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class XmltvCutOffTest {
    private val show = "<programme channel=\"one\" start=\"20261108010000 +0200\" stop=\"20261108020000 +0200\"><title>A</title></programme>"

    private fun parse(xml: String) =
        XmltvParser.parse(xml.chunked(5).asSequence(), Long.MIN_VALUE, Long.MAX_VALUE) { null }

    @Test
    fun completeGuideHasNoError() {
        val result = parse("<?xml version=\"1.0\"?><tv>$show$show</tv>\n")
        assertNull(result.error)
        assertEquals(2, result.programs["one"]?.size)
    }

    @Test
    fun guideCutOffBeforeClosingTvIsBrokenButKeepsWhatWasRead() {
        val result = parse("<tv>$show$show<programme channel=\"one\" start=\"2026")
        assertNotNull(result.error)
        assertEquals(2, result.programs["one"]?.size)
    }

    @Test
    fun guideWithoutTvWrapperIsNotFlagged() {
        assertNull(parse(show).error)
    }
}
