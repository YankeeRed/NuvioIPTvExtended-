/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nuvio.mobilemedia.music.EpisodePlace
import com.nuvio.mobilemedia.music.StoredSong
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UnfinishedTest {
    @Test
    fun onlyBegunEpisodesOfTheProfileTheLastOneFirst() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        fun place(id: String, at: Long, done: Boolean = false) = EpisodePlace(StoredSong(id, "Episode $id", "The Show", null, isEpisode = true), 60_000L, 3_600_000L, at, done)
        app.getSharedPreferences("nuvio_music_episodes_p7", Context.MODE_PRIVATE).edit()
            .putString("places", Json.encodeToString(listOf(place("a", 1), place("b", 3), place("c", 2, done = true), place("d", 4).copy(watched = true)))).commit()
        val found = MobileMedia.unfinished(app, 7, music = true, videos = false)
        assertEquals(listOf("b", "a"), found.map { it.id })
        assertTrue(found.all { it.podcast && it.positionMs == 60_000L && it.maker == "The Show" })
        assertEquals(emptyList<String>(), MobileMedia.unfinished(app, 8, music = true, videos = false).map { it.id })
        assertEquals(emptyList<String>(), MobileMedia.unfinished(app, 7, music = false, videos = false).map { it.id })
    }
}
