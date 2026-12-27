package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.TitleKind
import com.nuvio.app.features.tracking.PrivateViewing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A title to rate. [promptKey] is set when the app asks by itself: once for a film, once for each season. */
internal data class CurioRatingTarget(
    val profileId: Int,
    val key: String,
    val title: String,
    val season: Int? = null,
    val promptKey: String? = null,
)

/** Whether someone stopping here has seen a whole film, or a season to its end. */
internal fun finishedSomething(
    kind: TitleKind?,
    positionMs: Long,
    durationMs: Long,
    season: Int?,
    nextSeason: Int?,
    episodesKnown: Boolean,
): Boolean {
    if (durationMs <= 0L || positionMs.toDouble() / durationMs < NEAR_END) return false
    return when (kind) {
        TitleKind.Movie -> true
        TitleKind.Series -> season != null && season > 0 && (if (nextSeason == null) episodesKnown else nextSeason != season)
        null -> false
    }
}

private const val NEAR_END = 0.88

/**
 * "How was it?". The player notes what was finished, and the question comes once the player is closed: it never holds
 * up the next episode or the way back.
 */
internal object CurioAsk {
    private val _pending = MutableStateFlow<CurioRatingTarget?>(null)
    val pending: StateFlow<CurioRatingTarget?> = _pending.asStateFlow()

    /** Called by the player when a film or season is over. Asks at most once for each. */
    fun finished(profileId: Int, type: String, id: String, title: String, season: Int?) {
        if (PrivateViewing.isOn(profileId)) return
        val key = curioKeyOf(type, id) ?: return
        val promptKey = if (season != null) "$key:season:$season" else key
        val state = CurioStateRepository.current(profileId)
        if (!state.asksAfterWatching || promptKey in state.prompted || state.ratingOf(key) != null) return
        _pending.value = CurioRatingTarget(profileId, key, title, season, promptKey)
    }

    /** Someone asked to rate a title. */
    fun rate(target: CurioRatingTarget) { _pending.value = target }

    /** Answered or waved away: either way it isn't asked again. */
    fun done(target: CurioRatingTarget) {
        target.promptKey?.let { key ->
            CurioStateRepository.update(target.profileId) { it.copy(prompted = (it.prompted + key).distinct()) }
        }
        drop(target)
    }

    fun drop(target: CurioRatingTarget) { _pending.compareAndSet(target, null) }
}
