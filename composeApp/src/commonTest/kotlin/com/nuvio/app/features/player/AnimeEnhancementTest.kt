package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnimeEnhancementTest {
    @Test
    fun `only SDR anime is enhanced`() {
        assertEquals(AnimeEnhancement(upscale = true, sharpen = true), animeEnhancementFor(true, true, isAnime = true, isHdr = false))
        assertFalse(animeEnhancementFor(true, true, isAnime = false, isHdr = false).isActive)
        assertFalse(animeEnhancementFor(true, true, isAnime = true, isHdr = true).isActive)
        assertFalse(animeEnhancementFor(false, false, isAnime = true, isHdr = false).isActive)
    }

    @Test
    fun `anime is known by its id its genre or Japanese animation`() {
        assertTrue(isAnimeContent("kitsu:1:2", emptyList(), null))
        assertTrue(isAnimeContent("tt1", listOf("Anime"), null))
        assertTrue(isAnimeContent("tt1", listOf("Animation"), "US, JP"))
        assertFalse(isAnimeContent("tt1", listOf("Animation"), "US"))
        assertFalse(isAnimeContent(null, listOf("Drama"), "Japan"))
    }

    @Test
    fun `the label says what applies to this video`() {
        val both = AnimeEnhancement(upscale = true, sharpen = true)
        assertEquals("Anime4K · 1080p → 2160p · Sharpen", animeEnhancementLabel(both, 1080, "Sharpen"))
        assertEquals("Anime4K · Sharpen", animeEnhancementLabel(both, 2160, "Sharpen"))
        assertNull(animeEnhancementLabel(AnimeEnhancement(upscale = true), 2160, "Sharpen"))
        assertNull(animeEnhancementLabel(both, 0, "Sharpen"))
    }
}
