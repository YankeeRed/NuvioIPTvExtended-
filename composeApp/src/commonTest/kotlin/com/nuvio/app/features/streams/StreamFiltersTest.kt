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
    fun `statistics stay unless nothing is left`() {
        val stats = stream("Torrentio: 40").copy(isNotice = true)
        StreamFilters.toggle(StreamFilterGroup.RESOLUTION, "2160p")
        assertEquals(listOf(stats, uhd), StreamFilters.apply(listOf(stats, web, uhd)))
        assertEquals(emptyList(), StreamFilters.apply(listOf(stats, web)))
        assertEquals(listOf(stats), StreamFilters.apply(listOf(stats)))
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

    private fun dub(name: String) = streamFilterTags(stream(name)).getValue(StreamFilterGroup.DUB).single()

    @Test
    fun `dub and sub are told apart`() {
        assertEquals(STREAM_FILTER_ENGLISH_DUB, dub("Show - 01 [English Dub] 1080p"))
        assertEquals(STREAM_FILTER_ENGLISH_DUB, dub("Show.S01E01.DUBBED.1080p"))
        assertEquals(STREAM_FILTER_DUAL_AUDIO, dub("[Group] Show - 01 [Dual-Audio][Multi-Subs]"))
        assertEquals(STREAM_FILTER_DUAL_AUDIO, dub("Show.S01E01.1080p.WEB.DUAL.H.264"))
        assertEquals(STREAM_FILTER_SUBBED, dub("Show - 01 English Subs"))
        assertEquals(STREAM_FILTER_UNKNOWN, dub("Show - 01 Hindi Dubbed"))
        assertEquals(STREAM_FILTER_UNKNOWN, dub("Dual.Survival.S01E01.1080p"))
        assertEquals(STREAM_FILTER_UNKNOWN, dub("Dublin.Murders.S01E01.1080p"))
    }

    @Test
    fun `flags name languages and a dotted codec counts`() {
        val tags = streamFilterTags(stream("Show S01E01 1080p H.265\n🇬🇧 / 🇯🇵"))
        assertEquals(setOf("English", "Japanese"), tags.getValue(StreamFilterGroup.LANGUAGE))
        assertEquals(setOf("HEVC"), tags.getValue(StreamFilterGroup.CODEC))
        assertEquals(setOf("AV1"), streamFilterTags(stream("Show 1080p AV1")).getValue(StreamFilterGroup.CODEC))
    }

    @Test
    fun `smart downloads can prefer everything but size`() {
        val options = streamPreferenceOptions()
        assertFalse(StreamFilterGroup.SIZE in options)
        assertTrue("AV1" in options.getValue(StreamFilterGroup.CODEC))
        assertTrue(options.values.none { "Unknown" in it })
    }

    @Test
    fun `filters are still there after the app was closed`() {
        StreamFilters.toggle(StreamFilterGroup.RESOLUTION, "1080p")
        StreamFilters.provider = "addon:one"
        StreamFilters.reload()
        assertEquals(mapOf(StreamFilterGroup.RESOLUTION to setOf("1080p")), StreamFilters.picked)
        assertEquals("addon:one", StreamFilters.provider)
        StreamFilters.clear()
        StreamFilters.provider = null
        StreamFilters.reload()
        assertEquals(0, StreamFilters.count)
        assertEquals(null, StreamFilters.provider)
    }
}
