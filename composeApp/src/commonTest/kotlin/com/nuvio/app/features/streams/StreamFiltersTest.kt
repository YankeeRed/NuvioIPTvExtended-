package com.nuvio.app.features.streams

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StreamFiltersTest {
    private fun stream(name: String) = StreamItem(name = name, addonName = "Addon", addonId = "addon")

    private val uhd = stream("Film.2024.2160p.BluRay.REMUX.HEVC.DV.HDR10.TrueHD.Atmos.7.1.English 62.4 GB")
    private val web = stream("Film.2024.1080p.WEB-DL.H264.DDP5.1.French 4.2 GB")
    private val plain = stream("Film")

    @AfterTest
    fun reset() = StreamFilters.clear()

    private fun shown() = StreamFilters.apply(listOf(uhd, web, plain))

    @Test
    fun `no filter shows everything`() = assertEquals(listOf(uhd, web, plain), shown())

    @Test
    fun `quality and language narrow the list`() {
        StreamFilters.toggle(StreamFilterGroup.RESOLUTION, "2160p")
        assertEquals(listOf(uhd), shown())
        StreamFilters.toggle(StreamFilterGroup.RESOLUTION, "1080p")
        assertEquals(listOf(uhd, web), shown())
        StreamFilters.toggle(StreamFilterGroup.LANGUAGE, "French")
        assertEquals(listOf(web), shown())
        assertEquals(3, StreamFilters.count)
        StreamFilters.toggle(StreamFilterGroup.LANGUAGE, "French")
        assertEquals(listOf(uhd, web), shown())
    }

    @Test
    fun `sources that do not say can be kept`() {
        StreamFilters.toggle(StreamFilterGroup.LANGUAGE, "English")
        assertEquals(listOf(uhd), shown())
        StreamFilters.toggle(StreamFilterGroup.LANGUAGE, STREAM_FILTER_UNKNOWN)
        assertEquals(listOf(uhd, plain), shown())
    }

    @Test
    fun `video type and size come from the text`() {
        val tags = streamFilterTags(uhd)
        assertTrue("Dolby Vision" in tags.getValue(StreamFilterGroup.VIDEO))
        assertTrue("HDR" in tags.getValue(StreamFilterGroup.VIDEO))
        assertEquals(setOf("20"), tags.getValue(StreamFilterGroup.SIZE))
        assertEquals(setOf("SDR"), streamFilterTags(web).getValue(StreamFilterGroup.VIDEO))
        assertEquals(setOf("2"), streamFilterTags(web).getValue(StreamFilterGroup.SIZE))
    }

    @Test
    fun `only options that make a difference are offered`() {
        val same = streamFilterOptions(listOf(streamFilterTags(web), streamFilterTags(web)), emptyMap())
        assertFalse(StreamFilterGroup.RESOLUTION in same)
        val mixed = streamFilterOptions(listOf(web, plain, uhd).map(::streamFilterTags), emptyMap())
        assertEquals(listOf("2160p", "1080p", STREAM_FILTER_UNKNOWN), mixed[StreamFilterGroup.RESOLUTION])
        // A pick stays on offer where nothing has it, so it can be taken back.
        val picked = streamFilterOptions(listOf(streamFilterTags(web)), mapOf(StreamFilterGroup.LANGUAGE to setOf("German")))
        assertEquals(listOf("French", "German"), picked[StreamFilterGroup.LANGUAGE])
    }
}
