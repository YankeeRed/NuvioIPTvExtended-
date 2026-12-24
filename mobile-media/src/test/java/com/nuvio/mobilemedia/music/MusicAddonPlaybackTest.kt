/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.mobilemedia.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicAddonPlaybackTest {
    @Test
    fun enabledLosslessAddonRemainsUsableOnMobile() {
        val losslessAddon = MusicAddonConfig(
            id = "hires",
            name = "Hi-Res Addon",
            baseUrl = "https://addon.example",
            enabled = true,
            requiresLossless = true
        )
        assertTrue(isAddonUsable(losslessAddon))
    }

    @Test
    fun disabledAddonIsNotUsable() {
        val disabledAddon = MusicAddonConfig(
            id = "hires",
            name = "Hi-Res Addon",
            baseUrl = "https://addon.example",
            enabled = false,
            requiresLossless = false
        )
        assertFalse(isAddonUsable(disabledAddon))
    }

    @Test
    fun substitutionBudgetAllowsMobileNetworkRoundTrips() {
        assertTrue(ADDON_SUBSTITUTION_BUDGET_MS >= 6_000L)
    }
}
