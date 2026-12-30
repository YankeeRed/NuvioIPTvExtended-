package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class SeasonPacksTest {
    private fun stream(text: String, cloud: String? = null) =
        StreamItem(name = "Addon", description = text, addonName = "Addon", addonId = "addon", cloudFileKey = cloud)

    private fun kind(text: String) = streamPackKind(stream(text))

    @Test
    fun packsAreToldFromSingleEpisodes() {
        listOf(
            "Show.S01.1080p.WEB-DL\nShow.S01E02.1080p.mkv\n👤 12 💾 1.2 GB",
            "Show Season 1 Complete 720p",
            "Show The Complete Series\nS02E03.mkv",
            "Show.S01E01-E10.1080p",
            "[Group] Show (01-12) [1080p]",
            "[Group] Show [Batch]",
        ).forEach { assertEquals(STREAM_FILTER_SEASON_PACK, kind(it), it) }
        listOf(
            "Show.S01E02.1080p.WEB-DL.mkv",
            "[Group] Show - 05 (1080p)",
            "Show Season 1 Episode 2",
            "Show S01 E02 1080p x264-10bit",
            "Show S01E05 - 12 Monkeys",
        ).forEach { assertEquals(STREAM_FILTER_SINGLE_EPISODE, kind(it), it) }
        listOf("The.Film.2019.1080p.BluRay.x264-10bit", "").forEach { assertNull(kind(it), it) }
    }

    @Test
    fun resolutionsAreRead() {
        assertEquals("1080p", releaseResolution("Film.1080p.UHD.x265"))
        assertEquals("2160p", releaseResolution("Film 4K HDR"))
        assertNull(releaseResolution("Film x264"))
    }

    private val uhd = stream("Show.S01E02.2160p.mkv")
    private val single = stream("Show.S01E02.1080p.mkv")
    private val pack = stream("Show.S01.1080p")
    private val cloud = stream("Show.S01E02.1080p.WEB.mkv", cloud = "torbox:1")
    private val smallPack = stream("Show.S01.480p")

    @Test
    fun packsMoveUpWithinTheirResolutionOnly() {
        val streams = listOf(uhd, single, pack, smallPack)
        assertEquals(listOf(uhd, pack, single, smallPack), preferCloudAndPacks(streams, packsFirst = true))
        assertSame(streams, preferCloudAndPacks(streams, packsFirst = false))
    }

    @Test
    fun statisticsStayWhereTheAddonPutThem() {
        val stats = stream("Torrentio: 40").copy(isNotice = true)
        val error = stream("Meteor didn't answer").copy(isNotice = true)
        val unnamedPack = stream("Show S01 Complete")
        assertEquals(
            listOf(stats, uhd, pack, single, unnamedPack, error),
            preferCloudAndPacks(listOf(stats, uhd, single, pack, unnamedPack, error), packsFirst = true),
        )
    }

    @Test
    fun whatIsInTheCloudComesBeforeAPackThatWouldBeAdded() {
        assertEquals(listOf(uhd, cloud, pack, single), preferCloudAndPacks(listOf(uhd, single, pack, cloud), packsFirst = true))
        assertEquals(listOf(uhd, cloud, single, pack), preferCloudAndPacks(listOf(uhd, single, pack, cloud), packsFirst = false))
    }
}
