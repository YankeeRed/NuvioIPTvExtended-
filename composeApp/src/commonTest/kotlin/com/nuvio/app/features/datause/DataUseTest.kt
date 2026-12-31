package com.nuvio.app.features.datause

import com.nuvio.app.features.settings.dataAmount
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class DataUseTest {
    /** 2026-12-30, 2027-01-01 and so on as epoch days. */
    private val dec30 = 20817L

    @Test fun amountsOfOneDayAddUpByKindAndNetwork() {
        val use = DataUse(since = 1)
            .add(dec30, mapOf(DataKind.MUSIC to NetBytes(wifi = 10)))
            .add(dec30, mapOf(DataKind.MUSIC to NetBytes(mobile = 5), DataKind.VIDEOS to NetBytes(wifi = 100)))
        val shown = use.summary(DataRange.TODAY, dec30)
        assertEquals(NetBytes(10, 5), shown.kinds[DataKind.MUSIC])
        assertEquals(NetBytes(110, 5), shown.total)
        assertEquals(NetBytes(), shown.other)
    }

    @Test fun whatThePhoneCountedOnTopIsEverythingElse() {
        val use = DataUse(since = 1)
            .add(dec30, mapOf(DataKind.VIDEOS to NetBytes(wifi = 100, mobile = 50)))
            // Mobile is behind here: Android hasn't caught up yet.
            .withPhone(dec30, NetBytes(wifi = 130, mobile = 20), closed = false)
        val shown = use.summary(DataRange.TODAY, dec30)
        assertEquals(NetBytes(30, 0), shown.other)
        assertEquals(NetBytes(130, 50), shown.total)
    }

    @Test fun rangesTakeTheirOwnDays() {
        fun DataUse.on(day: Long) = add(day, mapOf(DataKind.DOWNLOADS to NetBytes(wifi = 1)))
        // 24 and 30 December, 30 November.
        val use = DataUse(since = 1).on(dec30).on(dec30 - 6).on(dec30 - 7).on(dec30 - 30)
        fun total(range: DataRange, today: Long = dec30) = use.summary(range, today).total.total
        assertEquals(1, total(DataRange.TODAY))
        assertEquals(2, total(DataRange.WEEK))
        assertEquals(3, total(DataRange.MONTH))
        assertEquals(1, total(DataRange.LAST_MONTH))
        assertEquals(4, total(DataRange.ALL))
        // In January, December is last month.
        assertEquals(0, total(DataRange.MONTH, dec30 + 3))
        assertEquals(3, total(DataRange.LAST_MONTH, dec30 + 3))
        assertEquals(31, use.summary(DataRange.MONTH, dec30).bars.size)
        assertEquals(30, use.summary(DataRange.LAST_MONTH, dec30).bars.size)
        assertEquals(7, use.summary(DataRange.WEEK, dec30).bars.size)
    }

    @Test fun lostDaysComeBackFromThePhonesCount() {
        // Days of a hundred, to keep it readable. The app's own count began in the middle of day 10.
        val dayOf = { ms: Long -> (ms / 100).let { CountedDay(it, it * 100, it * 100 + 100) } }
        val bytes = mapOf(10L to 50L, 9L to 7L, 7L to 3L)
        val phone = { start: Long, end: Long -> if (end > start) NetBytes(wifi = bytes[start / 100] ?: 0) else null }
        val began = DataUse(since = 1_040).add(10, mapOf(DataKind.VIDEOS to NetBytes(wifi = 20)))
        val use = began.counted(1_060, 8, 30, dayOf, phone)
        assertEquals(setOf(7L, 9L, 10L), use.days.keys)
        assertEquals(700L, use.since)
        assertEquals(30, use.days.getValue(10).other.wifi)
        assertEquals(true, use.days.getValue(9).closed)
        // Only once, and not when the phone says nothing.
        val again = use.counted(1_060, 8, 30, dayOf, phone)
        assertEquals(use.since, again.since)
        assertEquals(use.days, again.days.filterKeys { it in use.days })
        // The quiet day between them is only noted as looked up.
        assertEquals(0, again.days.getValue(8).total.total)
        assertEquals(again, again.counted(1_060, 8, 30, dayOf, phone))
        assertEquals(began, began.counted(1_060, 8, 30, dayOf) { _, _ -> null })
        // After a reset the days before it stay away.
        assertEquals(setOf(10L), DataUse(since = 1_040, filled = true).counted(1_060, 8, 30, dayOf, phone).days.keys)
    }

    @Test fun oldDaysStayInAllTime() {
        var use = DataUse(since = 1)
        repeat(450) { i ->
            use = use.add(dec30 + i, mapOf(DataKind.YOUTUBE to NetBytes(wifi = 2))).withPhone(dec30 + i, NetBytes(wifi = 3), closed = true)
        }
        assertEquals(400, use.days.size)
        val all = use.summary(DataRange.ALL, dec30 + 449)
        assertEquals(NetBytes(wifi = 900), all.kinds[DataKind.YOUTUBE])
        assertEquals(NetBytes(wifi = 450), all.other)
    }

    @Test fun itIsReadBackAsSaved() {
        val use = DataUse(since = 7).add(dec30, mapOf(DataKind.MUSIC to NetBytes(1, 2))).withPhone(dec30, NetBytes(3, 4), closed = true)
        assertEquals(use, Json.decodeFromString<DataUse>(Json.encodeToString(use)))
    }

    @Test fun amountsAreCountedInThousands() {
        assertEquals("0 B", dataAmount(0))
        assertEquals("999 B", dataAmount(999))
        assertEquals("1 KB", dataAmount(1_999))
        assertEquals("1.5 MB", dataAmount(1_540_000))
        assertEquals("410 MB", dataAmount(410_900_000))
        assertEquals("12.3 GB", dataAmount(12_345_000_000))
        assertEquals("1500 GB", dataAmount(1_500_000_000_000))
    }
}
