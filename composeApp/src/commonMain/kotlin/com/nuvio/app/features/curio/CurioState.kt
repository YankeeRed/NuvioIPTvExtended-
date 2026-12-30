/*
 * Adapted from Nuvio One by zoga2o3-ops and contributors (GPLv3).
 * https://github.com/zoga2o3-ops/Nuvio-One-M
 */
package com.nuvio.app.features.curio

import com.nuvio.app.features.curio.engine.CurioMoodId
import com.nuvio.app.features.curio.engine.CurioRating
import com.nuvio.app.features.curio.engine.CurioWeights
import com.nuvio.app.features.curio.engine.RawRating
import com.nuvio.app.features.curio.engine.TasteProfile
import com.nuvio.app.features.curio.engine.curioNowMs
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What one profile told Curio, and how it wants Curio to behave. Titles are filed under the engine's keys. */
@Serializable
internal data class CurioStoredState(
    /** Marked Not for me: never picked again. */
    val dismissed: List<String> = emptyList(),
    val loved: List<String> = emptyList(),
    val liked: List<String> = emptyList(),
    /** The mood the page opens on. */
    val mood: String? = null,
    /** Titles already asked about after watching. */
    val prompted: List<String> = emptyList(),
    /** The Curio rows switched on for Home (see [curioHomeRowKey]). */
    val homeRows: List<String> = emptyList(),
    /** When each rating was given, by title key. */
    val ratedAt: Map<String, Long>? = null,
    /** When this device first started keeping rating times: the age given to a rating that has none. */
    val ratingsEpoch: Long? = null,
    /** Whether the Curio page was ever opened: until then the app doesn't bring Curio up by itself. */
    val opened: Boolean = false,
    /** Whether to ask how a film or season was. Null follows [opened]. */
    val askAfterWatching: Boolean? = null,
    /** Whether ratings are read from Trakt, and sent to it. Null means off. */
    val traktImport: Boolean? = null,
    val traktExport: Boolean? = null,
    /** Ratings waiting to be sent to Trakt. */
    val traktQueue: List<CurioTraktQueueItem>? = null,
) {
    val asksAfterWatching: Boolean get() = askAfterWatching ?: opened

    fun mood(): CurioMoodId = CurioMoodId.entries.firstOrNull { it.name == mood } ?: CurioMoodId.ForYou

    fun ratingOf(key: String): CurioRating? = when (key) {
        in loved -> CurioRating.Loved
        in liked -> CurioRating.Liked
        in dismissed -> CurioRating.NotForMe
        else -> null
    }
}

/** One rating waiting to be sent to Trakt. A null [rating] removes it there. */
@Serializable
internal data class CurioTraktQueueItem(val key: String, val rating: String? = null, val attempts: Int = 0)

/** The ratings as the engine reads them. One with no saved time is as old as the day times were first kept. */
internal fun CurioStoredState.rawRatings(nowMs: Long): List<RawRating> {
    val times = ratedAt.orEmpty()
    val unknown = ratingsEpoch ?: (nowMs - CurioWeights.UNKNOWN_WATCH_AGE_DAYS * TasteProfile.DAY_MS)
    fun rows(keys: List<String>, rating: CurioRating) = keys.map { RawRating(it, rating, times[it] ?: unknown) }
    return rows(loved, CurioRating.Loved) + rows(liked, CurioRating.Liked) + rows(dismissed, CurioRating.NotForMe)
}

/** Files [key] under [rating] alone: a title can't be both loved and not for me. */
internal fun CurioStoredState.withRating(key: String, rating: CurioRating, at: Long = curioNowMs()): CurioStoredState {
    fun List<String>.file(wanted: CurioRating) = if (rating == wanted) (this + key).distinct() else this - key
    return copy(
        loved = loved.file(CurioRating.Loved),
        liked = liked.file(CurioRating.Liked),
        dismissed = dismissed.file(CurioRating.NotForMe),
        ratedAt = if (rating == CurioRating.Cleared) ratedAt.orEmpty() - key else ratedAt.orEmpty() + (key to at),
        ratingsEpoch = ratingsEpoch ?: at,
    )
}

/** Adds what a backup knows and this state doesn't. A title rated here keeps its rating. */
internal fun CurioStoredState.plus(saved: CurioStoredState): CurioStoredState {
    val rated = (loved + liked + dismissed).toSet()
    fun List<String>.with(other: List<String>) = (this + other.filterNot { it in rated }).distinct()
    val times = saved.ratedAt.orEmpty() + ratedAt.orEmpty()
    return copy(
        dismissed = dismissed.with(saved.dismissed),
        loved = loved.with(saved.loved),
        liked = liked.with(saved.liked),
        mood = mood ?: saved.mood,
        prompted = (prompted + saved.prompted).distinct(),
        homeRows = homeRows.ifEmpty { saved.homeRows },
        ratedAt = times.ifEmpty { ratedAt },
        ratingsEpoch = listOfNotNull(ratingsEpoch, saved.ratingsEpoch).minOrNull(),
        opened = opened || saved.opened,
        askAfterWatching = askAfterWatching ?: saved.askAfterWatching,
        traktImport = traktImport ?: saved.traktImport,
        traktExport = traktExport ?: saved.traktExport,
    )
}

internal object CurioStateCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decode(raw: String?): CurioStoredState {
        val payload = raw?.takeIf(String::isNotBlank) ?: return CurioStoredState()
        return runCatching { json.decodeFromString<CurioStoredState>(payload) }
            .getOrDefault(CurioStoredState())
    }

    fun encode(state: CurioStoredState): String = json.encodeToString(state)
}

/** Every screen reads and changes a profile's state through here. */
internal object CurioStateRepository {
    private val lock = SynchronizedObject()
    private val states = mutableMapOf<Int, CurioStoredState>()
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun current(profileId: Int): CurioStoredState = synchronized(lock) {
        states.getOrPut(profileId) { CurioStateCodec.decode(CurioStorage.load(profileId)) }
    }

    /**
     * Changes the saved state. The change is worked out from what is saved now, so a rating and a Trakt sync running
     * at the same time cannot undo one another.
     */
    fun update(profileId: Int, change: (CurioStoredState) -> CurioStoredState) {
        val changed = synchronized(lock) {
            val before = states.getOrPut(profileId) { CurioStateCodec.decode(CurioStorage.load(profileId)) }
            val after = change(before)
            if (after == before) {
                false
            } else {
                states[profileId] = after
                CurioStorage.save(profileId, CurioStateCodec.encode(after))
                true
            }
        }
        if (changed) _revision.update { it + 1 }
    }

    fun rate(profileId: Int, key: String, rating: CurioRating, at: Long = curioNowMs()) =
        update(profileId) { it.withRating(key, rating, at) }

    /** The profile is gone, and what it told Curio with it. */
    fun forget(profileId: Int) {
        synchronized(lock) {
            states.remove(profileId)
            CurioStorage.save(profileId, "")
        }
        _revision.update { it + 1 }
    }

    /** Forgets what was read, not what is saved. */
    fun clearLocalState() {
        synchronized(lock) { states.clear() }
        _revision.update { it + 1 }
    }
}
