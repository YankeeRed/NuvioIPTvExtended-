package com.nuvio.app.features.streams

import android.app.Application
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BadSourcesTest {
    @Before @After fun clean() = BadSources.clear()

    private fun stream(url: String, file: String? = null, hash: String? = null, index: Int? = null, size: Long? = null, name: String = "1080p", addon: String = "AddonA") = StreamItem(
        name = name, url = url, infoHash = hash, fileIdx = index, addonName = addon, addonId = "addon:$addon",
        behaviorHints = StreamBehaviorHints(filename = file, videoSize = size),
    )

    private fun pick(vararg streams: StreamItem) = StreamAutoPlaySelector.selectAutoPlayStream(
        streams = streams.toList(), mode = StreamAutoPlayMode.FIRST_STREAM, regexPattern = "", source = StreamAutoPlaySource.ALL_SOURCES,
        installedAddonNames = setOf("AddonA", "AddonB"), selectedAddons = emptySet(), selectedPlugins = emptySet(),
    )

    @Test fun aBadSourceIsNotPickedUntilTheMarkIsTakenBack() {
        val wrong = stream("https://example.com/1", "Some.Show.S01E03.1080p.mkv")
        val right = stream("https://example.com/2", "Some.Show.S01E03.720p.mkv")
        assertEquals(wrong, pick(wrong, right))
        assertTrue(BadSources.toggle(wrong))
        assertEquals(right, pick(wrong, right))
        assertFalse(BadSources.toggle(wrong))
        assertEquals(wrong, pick(wrong, right))
    }

    @Test fun theSameFileIsKnownFromAnotherAddonWithANewLink() {
        BadSources.toggle(stream("https://example.com/old", "Some.Show.S01E03.1080p.mkv"))
        assertTrue(BadSources.isBad(stream("https://example.com/new", "some.show.s01e03.1080p.mkv", addon = "AddonB")))
        assertFalse(BadSources.isBad(stream("https://example.com/new", "Some.Show.S01E04.1080p.mkv")))
    }

    @Test fun oneFileOfATorrentDoesNotMarkTheOthers() {
        BadSources.toggle(stream("https://example.com/a", hash = "ABC", index = 3))
        assertTrue(BadSources.isBad(stream("https://example.com/b", hash = "abc", index = 3)))
        assertFalse(BadSources.isBad(stream("https://example.com/b", hash = "abc", index = 4)))
    }

    @Test fun aShortNameCountsWithItsSize() {
        BadSources.toggle(stream("https://example.com/a", "video.mp4", size = 100))
        assertTrue(BadSources.isBad(stream("https://example.com/b", "video.mp4", size = 100)))
        assertFalse(BadSources.isBad(stream("https://example.com/b", "video.mp4", size = 101)))
    }
}
