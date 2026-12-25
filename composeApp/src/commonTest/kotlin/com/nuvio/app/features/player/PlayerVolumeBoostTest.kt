package com.nuvio.app.features.player

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerVolumeBoostTest {
    private class Phone(var volume: Float, val limit: Float = 1f) : PlayerGestureController {
        override fun currentBrightness(): Float? = null
        override fun setBrightness(level: Float): Float? = null
        override fun currentVolume() = PlayerAudioLevel(volume, volume == 0f)
        override fun setVolume(level: Float): PlayerAudioLevel {
            volume = level.coerceIn(0f, limit)
            return currentVolume()
        }
    }

    private var db = 0
    private fun boosted(phone: Phone, supported: Boolean = true) =
        BoostedVolumeController(phone, { supported }, { db }, { db = it })

    @Test
    fun `swiping past the phone maximum amplifies up to 200 percent`() {
        val phone = Phone(0.5f)
        val volume = boosted(phone)
        assertEquals(200, (volume.setVolume(5f)!!.fraction * 100).roundToInt())
        assertEquals(1f, phone.volume)
        assertEquals(PlayerMaxVolumeBoostDb, db)
        assertEquals(200, (volume.currentVolume()!!.fraction * 100).roundToInt())
    }

    @Test
    fun `the percentage follows the cube root of the gain`() {
        assertEquals(1f, volumeFractionForBoost(0))
        assertEquals(1.41f, volumeFractionForBoost(9), 0.01f)
        assertEquals(2f, volumeFractionForBoost(18))
        (0..18).forEach { assertEquals(it, volumeBoostDb(volumeFractionForBoost(it))) }
    }

    @Test
    fun `coming back under 100 percent removes the boost`() {
        val phone = Phone(1f)
        val volume = boosted(phone)
        volume.setVolume(1.6f)
        volume.setVolume(0.7f)
        assertEquals(0, db)
        assertEquals(0.7f, phone.volume)
    }

    @Test
    fun `amplification from the audio panel survives a lower volume change`() {
        db = 9
        boosted(Phone(0.4f)).setVolume(0.6f)
        assertEquals(9, db)
    }

    @Test
    fun `an engine without amplification stops at 100 percent`() {
        assertEquals(1f, boosted(Phone(1f), supported = false).setVolume(1.8f)!!.fraction)
        assertEquals(0, db)
    }

    @Test
    fun `a phone volume limit is not bypassed`() {
        assertEquals(0.6f, boosted(Phone(0.5f, limit = 0.6f)).setVolume(1.8f)!!.fraction)
        assertEquals(0, db)
    }

    @Test
    fun `keys reach 200 percent and come back to 100`() {
        val volume = boosted(Phone(1f))
        repeat(10) { volume.step(up = true) }
        assertEquals(PlayerMaxVolumeBoostDb, db)
        repeat(9) { volume.step(up = false) }
        assertEquals(0, db)
        assertEquals(1f, volume.currentVolume()!!.fraction)
    }
}
