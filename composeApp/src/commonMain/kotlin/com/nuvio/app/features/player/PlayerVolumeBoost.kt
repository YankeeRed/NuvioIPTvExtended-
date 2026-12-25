package com.nuvio.app.features.player

import kotlin.math.log10
import kotlin.math.roundToInt

/** Loudest level the volume swipe reaches: 200% is the phone's full volume plus 6 dB. */
internal const val PlayerMaxVolumeFraction = 2f
internal const val PlayerMaxVolumeBoostDb = 6

/** Volume fraction (1 = the phone's full volume) an amplification of [db] adds up to. */
internal fun volumeFractionForBoost(db: Int): Float =
    audioAmplificationGain(db.coerceIn(0, PlayerMaxVolumeBoostDb)).toFloat().coerceIn(1f, PlayerMaxVolumeFraction)

/** Whole-decibel amplification closest to a volume [fraction] above 1. */
internal fun volumeBoostDb(fraction: Float): Int =
    if (fraction <= 1f) 0
    else (20f * log10(fraction.coerceAtMost(PlayerMaxVolumeFraction))).roundToInt().coerceIn(0, PlayerMaxVolumeBoostDb)

/**
 * Lets the player's volume go past the phone's maximum, like VLC: up to 100% it is the phone's own
 * volume, and from there to 200% the player amplifies the sound. Amplification chosen in the audio
 * panel at a lower volume is left alone.
 */
internal class BoostedVolumeController(
    private val base: PlayerGestureController,
    private val boostSupported: () -> Boolean,
    private val boostDb: () -> Int,
    private val setBoostDb: (Int) -> Unit,
) : PlayerGestureController by base {
    override fun currentVolume(): PlayerAudioLevel? {
        val level = base.currentVolume() ?: return null
        return if (level.fraction >= 1f && boostSupported()) level.copy(fraction = volumeFractionForBoost(boostDb())) else level
    }

    override fun setVolume(level: Float): PlayerAudioLevel? {
        if (!boostSupported()) return base.setVolume(level)
        if (level <= 1f) {
            val wasAtMaximum = (base.currentVolume()?.fraction ?: 0f) >= 1f
            if (wasAtMaximum && boostDb() != 0) setBoostDb(0)
            return base.setVolume(level)
        }
        val full = base.setVolume(1f) ?: return null
        // A volume limit set on the phone can refuse the maximum; boosting on top would bypass it.
        if (full.fraction < 1f) return full
        val db = volumeBoostDb(level)
        if (boostDb() != db) setBoostDb(db)
        return full.copy(fraction = volumeFractionForBoost(db))
    }

    /** One key press: a fifteenth of the phone's volume, or one decibel above 100%. */
    fun step(up: Boolean): PlayerAudioLevel? {
        val current = currentVolume()?.fraction ?: return null
        val boosted = boostSupported() && (current > 1f || (current >= 1f && up))
        if (!boosted) return setVolume((current + if (up) PlayerKeyVolumeStep else -PlayerKeyVolumeStep).coerceIn(0f, 1f))
        return setVolume(volumeFractionForBoost(volumeBoostDb(current) + if (up) 1 else -1))
    }
}
