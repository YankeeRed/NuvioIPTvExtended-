package com.nuvio.app.features.streams.useful

import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddonUsefulnessTest {
    private val konosuba = WantedVideo(listOf("KONOSUBA - God's blessing on this wonderful world!"), 2016, isMovie = false, season = 1, episode = 1)
    private val film = WantedVideo(listOf("Blade Runner 2049"), 2017, isMovie = true)

    private fun source(addon: String, file: String, size: Long? = null) = StreamItem(
        name = "[TB⚡] $addon 1080p", description = "📁 $file", addonName = "AIOStreams", addonId = "addon:aio",
        behaviorHints = StreamBehaviorHints(filename = file, videoSize = size),
    )

    private fun summary(name: String, found: Int, time: String = "58.00ms") = StreamItem(
        name = "🟢 [$name] Scrape Summary",
        description = "✔ Status      : SUCCESS\n📦 Streams    : $found\n📋 Details    : Successfully fetched streams.\n⏱️ Time       : $time\n",
        addonName = "AIOStreams", addonId = "addon:aio", isNotice = true,
    )

    private fun failure(name: String, text: String) =
        StreamItem(name = "[❌] $name", description = text, addonName = "AIOStreams", addonId = "addon:aio", isNotice = true)

    @Test
    fun openingsAndOtherEpisodesAreWrong() {
        assertEquals(SourceProblem.EXTRA, problemOf("Konosuba S1 NCOP 01 BD_1080p LPCM.mkv", null, konosuba))
        assertEquals(SourceProblem.WRONG_EPISODE, problemOf("KonoSuba.S01E02.1080p.mkv", null, konosuba))
        assertEquals(SourceProblem.WRONG_EPISODE, problemOf("[Group] KonoSuba - 05 (1080p).mkv", null, konosuba))
        assertEquals(SourceProblem.OTHER_NUMBERING, problemOf("KonoSuba.S02E01.1080p.mkv", null, konosuba))
        listOf(
            "Kono Subarashii Sekai ni Shukufuku wo! - 01.mkv",
            "KonoSuba.S01E01.1080p.WEB.mkv",
            "KonoSuba.S01E01-E03.1080p.mkv",
            "KonoSuba.S01E01.The.Trailer.mkv",
            "Kono Subarashii Sekai ni Shukufuku wo! (KonoSuba) (S1+S2) [kuchikirukia]",
        ).forEach { assertNull(problemOf(it, null, konosuba), it) }
    }

    @Test
    fun numbersThatCountOnFromAnotherSeasonAreOnlyDoubtful() {
        val later = konosuba.copy(season = 3, episode = 2)
        assertEquals(SourceProblem.OTHER_NUMBERING, problemOf("[Group] KonoSuba - 22 (1080p).mkv", null, later))
        assertNull(problemOf("KonoSuba.S03E02.mkv", null, later))
    }

    @Test
    fun moviesAreCheckedByYearAndKind() {
        assertNull(problemOf("Blade.Runner.2049.2017.1080p.BluRay.mkv", null, film))
        assertEquals(SourceProblem.WRONG_YEAR, problemOf("Blade.Runner.1982.Final.Cut.1080p.mkv", null, film))
        assertEquals(SourceProblem.NOT_A_MOVIE, problemOf("Blade.Runner.Black.Lotus.S01E01.1080p.mkv", null, film))
        assertEquals(SourceProblem.TOO_SMALL, problemOf("Blade.Runner.2049.2017.1080p.mkv", 3_000_000, film))
    }

    @Test
    fun anUnknownNameIsOnlyDoubtfulWhenNobodyElseUsesIt() {
        val right = List(5) { source("Torrentio", "KonoSuba.S01E01.1080p.G$it.mkv") }
        val japanese = List(3) { source("Comet", "[G$it] Kono Subarashii Sekai ni Shukufuku wo! - 01 [1080p].mkv") }
        val other = source("Zilean", "Totally.Different.Show.S01E01.1080p.mkv")
        val problems = problemsOf(right + japanese + other, konosuba)
        assertEquals(List(8) { null } + SourceProblem.OTHER_NAME, problems)
    }

    @Test
    fun statisticsAndErrorsAreRead() {
        val pulls = pullsFrom(listOf(summary("Torrentio TB", 72), summary("Sootio TB | HTTP", 13, "1.52s"), failure("Meteor TB", "Request timed out")))
        assertEquals(listOf("Torrentio TB", "Sootio TB | HTTP", "Meteor TB"), pulls.map { it.name })
        assertEquals(listOf(72, 13, 0), pulls.map { it.found })
        assertEquals(listOf(58L, 1_520L, null), pulls.map { it.ms })
        assertEquals("Request timed out", pulls.last().error)
    }

    @Test
    fun sourcesAreLinkedToTheirAddon() {
        val names = listOf("Torrentio TB", "StremThru Torz TB", "Sootio TB | HTTP", "Comet TB")
        assertEquals("StremThru Torz TB", addonOf(source("StremThru Torz", "a.mkv"), names))
        assertEquals("Sootio TB | HTTP", addonOf(source("Sootio", "a.mkv"), names))
        assertNull(addonOf(source("Meteor", "a.mkv"), names))
        assertEquals("Comet TB", addonOf(StreamItem(name = "1080p", addonName = "A", addonId = "a", sourceAddon = "Comet"), names))
    }

    private fun search(number: Int): SourceSearch = searchOf(
        listOf(summary("Torrentio TB", 40, "900.00ms"), summary("Comet TB", 30), summary("Zilean TB", 4), summary("Cauldron TB", 0), failure("Meteor TB", "HTTP 500")) +
            List(6) { source("Torrentio", "KonoSuba.S01E01.1080p.T$it.mkv") } +
            source("Zilean", "Konosuba S1 NCOP 01.mkv"),
        konosuba, key = "k$number", profileId = 1, at = number.toLong(),
    )!!

    @Test
    fun adviceNeedsEnoughSearches() {
        val early = addonReports(List(4, ::search), emptyMap()).associateBy { it.name }
        assertEquals(AddonAdvice.WAIT, early.getValue("Comet TB").advice)
        assertEquals(AddonReason.ONLY_ONE, early.getValue("Torrentio TB").reason)

        val reports = addonReports(List(5, ::search), emptyMap()).associateBy { it.name }
        assertEquals(AddonAdvice.KEEP, reports.getValue("Torrentio TB").advice)
        assertEquals(900L, reports.getValue("Torrentio TB").typicalMs)
        assertEquals(AddonReason.NOTHING_LEFT, reports.getValue("Comet TB").reason)
        assertNull(reports.getValue("Comet TB").typicalMs)
        assertEquals(AddonReason.WRONG, reports.getValue("Zilean TB").reason)
        assertEquals(AddonReason.NOTHING, reports.getValue("Cauldron TB").reason)
        assertEquals(AddonReason.ERRORS, reports.getValue("Meteor TB").reason)
    }

    @Test
    fun anAddonWhoseSourcesArePickedIsKept() {
        val reports = addonReports(List(5, ::search), mapOf("Comet TB" to 2)).associateBy { it.name }
        assertEquals(AddonReason.PICKED, reports.getValue("Comet TB").reason)
    }

    @Test
    fun withoutStatisticsNothingIsCounted() =
        assertNull(searchOf(listOf(source("Torrentio", "KonoSuba.S01E01.mkv")), konosuba, "k", 1, 0))
}
