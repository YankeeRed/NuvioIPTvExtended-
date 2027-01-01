package com.nuvio.app.features.datause

import com.nuvio.app.core.time.isoDateFromEpochDay
import kotlinx.serialization.Serializable

/** What the app loaded data for. */
@Serializable
internal enum class DataKind { DOWNLOADS, VIDEOS, MUSIC, YOUTUBE }

@Serializable
internal data class NetBytes(val wifi: Long = 0, val mobile: Long = 0) {
    val total: Long get() = wifi + mobile
    operator fun plus(other: NetBytes) = NetBytes(wifi + other.wifi, mobile + other.mobile)
}

/** One day of the phone's clock. */
internal class CountedDay(val key: Long, val startMs: Long, val endMs: Long)

internal fun Iterable<NetBytes>.sum(): NetBytes = fold(NetBytes(), NetBytes::plus)

/** One day. [phone] is what Android itself counted for the whole app; [closed] once that can't change any more. */
@Serializable
internal data class DayUse(val kinds: Map<DataKind, NetBytes> = emptyMap(), val phone: NetBytes? = null, val closed: Boolean = false) {
    /** Android's count without what the app knows the reason for. Android can be a few minutes behind, so never below zero. */
    val other: NetBytes
        get() {
            val known = kinds.values.sum()
            return NetBytes(((phone?.wifi ?: 0) - known.wifi).coerceAtLeast(0), ((phone?.mobile ?: 0) - known.mobile).coerceAtLeast(0))
        }
    val total: NetBytes get() = kinds.values.sum() + other
}

/**
 * The phone's data use since [since], by epoch day. Days that left the list are together in [older].
 * [filled] once the days from before the app's own count were taken from Android's.
 */
@Serializable
internal data class DataUse(val since: Long = 0, val days: Map<Long, DayUse> = emptyMap(), val older: DayUse = DayUse(), val filled: Boolean = false) {
    /** Takes the days up to [now] from what Android counted. [dayOf] gives the day a moment is in. */
    fun counted(now: Long, most: Int, settledMs: Long, dayOf: (Long) -> CountedDay, phone: (Long, Long) -> NetBytes?): DataUse {
        var use = this
        var day = dayOf(now)
        var answered = false
        repeat(most) {
            val old = day.endMs <= since
            if ((!filled || !old) && (!filled || days[day.key]?.closed != true)) {
                phone(if (filled) maxOf(day.startMs, since) else day.startMs, minOf(day.endMs, now))?.let { bytes ->
                    answered = true
                    if (!old || bytes.total > 0) {
                        use = use.withPhone(day.key, bytes, closed = now > day.endMs + settledMs)
                        if (!filled && bytes.total > 0) use = use.copy(since = minOf(use.since, day.startMs))
                    }
                }
            }
            day = dayOf(day.startMs - 1)
        }
        return if (answered) use.copy(filled = true) else use
    }

    fun add(day: Long, bytes: Map<DataKind, NetBytes>): DataUse {
        val known = days[day] ?: DayUse()
        return copy(days = days + (day to known.copy(kinds = addKinds(known.kinds, bytes)))).trimmed()
    }

    fun withPhone(day: Long, phone: NetBytes, closed: Boolean): DataUse =
        copy(days = days + (day to (days[day] ?: DayUse()).copy(phone = phone, closed = closed))).trimmed()

    private fun trimmed(): DataUse {
        if (days.size <= MOST_DAYS) return this
        val gone = days.keys.sorted().take(days.size - MOST_DAYS)
        return copy(
            days = days - gone.toSet(),
            older = gone.fold(older) { sum, key ->
                val day = days.getValue(key)
                DayUse(addKinds(sum.kinds, day.kinds), sum.total + day.total)
            },
        )
    }
}

// Not in a private companion: that is also where the saved form comes from, and nothing could be saved or read then.
private const val MOST_DAYS = 400

private fun addKinds(a: Map<DataKind, NetBytes>, b: Map<DataKind, NetBytes>) =
    (a.keys + b.keys).associateWith { (a[it] ?: NetBytes()) + (b[it] ?: NetBytes()) }

internal enum class DataRange { TODAY, WEEK, MONTH, LAST_MONTH, ALL }

internal data class DataBar(val day: Long, val bytes: NetBytes)

internal data class DataSummary(val kinds: Map<DataKind, NetBytes>, val other: NetBytes, val bars: List<DataBar>) {
    val total: NetBytes get() = kinds.values.sum() + other
}

/** [today] is an epoch day. The bars are one per day; a single day and "all time" have none. */
internal fun DataUse.summary(range: DataRange, today: Long): DataSummary {
    val month = isoDateFromEpochDay(today).take(7)
    val firstOfMonth = generateSequence(today) { it - 1 }.first { isoDateFromEpochDay(it).endsWith("-01") }
    val span = when (range) {
        DataRange.TODAY -> today..today
        DataRange.WEEK -> today - 6..today
        DataRange.MONTH -> firstOfMonth..generateSequence(today) { it + 1 }.takeWhile { isoDateFromEpochDay(it).startsWith(month) }.last()
        DataRange.LAST_MONTH -> generateSequence(firstOfMonth - 1) { it - 1 }.first { isoDateFromEpochDay(it).endsWith("-01") }..firstOfMonth - 1
        DataRange.ALL -> Long.MIN_VALUE..Long.MAX_VALUE
    }
    val shown = days.filterKeys { it in span }.values + listOfNotNull(older.takeIf { range == DataRange.ALL })
    return DataSummary(
        kinds = DataKind.entries.associateWith { kind -> shown.mapNotNull { it.kinds[kind] }.sum() },
        other = shown.map { it.other }.sum(),
        bars = if (range == DataRange.TODAY || range == DataRange.ALL) emptyList() else span.map { DataBar(it, days[it]?.total ?: NetBytes()) },
    )
}
