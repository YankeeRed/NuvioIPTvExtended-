package com.nuvio.app.features.downloads

import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLaunch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadPicksTest {
    private fun pick(episode: Int, source: String = "Source $episode", profile: Int = 1) = DownloadPick(
        episode = StreamLaunch(
            profileId = profile, type = "series", videoId = "tt1:1:$episode", parentMetaId = "tt1",
            title = "Show", seasonNumber = 1, episodeNumber = episode,
        ),
        videoId = "tt1:1:$episode",
        stream = StreamItem(name = source, addonName = "Addon", addonId = "addon"),
    ).also(DownloadPicks::put)

    private fun listed(profile: Int = 1) = DownloadPicks.of(profile, "tt1").map { it.stream.name }

    @AfterTest
    fun reset() = (1..2).forEach { profile -> DownloadPicks.of(profile, "tt1").forEach(DownloadPicks::remove) }

    @Test
    fun `each episode keeps its last pick, in order and per profile`() {
        pick(2)
        pick(1)
        pick(1, "Better")
        pick(1, "Other profile", profile = 2)
        assertEquals(listOf<String?>("Better", "Source 2"), listed())
        assertEquals(listOf<String?>("Other profile"), listed(2))
    }

    @Test
    fun `started picks leave the list and failed ones stay`() = runTest {
        val picks = (1..4).map { pick(it) }
        val started = DownloadPicks.start(picks) {
            when (it.episode.episodeNumber) {
                2 -> false
                3 -> error("server gone")
                else -> true
            }
        }
        assertEquals(2, started)
        assertEquals(listOf<String?>("Source 2", "Source 3"), listed())
        assertEquals(setOf(DownloadPickState.FAILED), DownloadPicks.of(1, "tt1").map { it.state }.toSet())
    }

    @Test
    fun `a pick changed meanwhile is not started`() = runTest {
        val picks = (1..2).map { pick(it) }
        val begun = mutableListOf<String?>()
        DownloadPicks.start(picks) {
            begun += it.stream.name
            pick(2, "Changed")
            true
        }
        assertEquals(listOf<String?>("Source 1"), begun)
        assertEquals(listOf<String?>("Changed"), listed())
    }
}
