package com.nuvio.app.features.backup

import com.nuvio.app.features.curio.CurioStoredState
import com.nuvio.app.features.curio.plus
import com.nuvio.app.features.home.sagas.MySaga
import com.nuvio.app.features.home.sagas.SagaBackup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneBackupTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val start = 1_796_000_000_000L

    private fun BackupShelf.saved(device: String, at: Long): BackupShelf {
        val place = placeFor(copies, device, at)
        return with(BackupCopy(place.number, at, device, device, place.weekly))
    }

    @Test fun anOlderGoodCopySurvivesADayOfBadOnes() {
        var shelf = BackupShelf()
        repeat(60) { shelf = shelf.saved("phone", start + it * day) }
        val ages = shelf.copies.map { (start + 59 * day - it.savedAtMs) / day }
        assertEquals(5, shelf.copies.size)
        assertEquals(0L, ages.min())
        assertTrue(ages.max() >= 7, "$ages")
    }

    @Test fun manyInOneDayShareAPlace() {
        var shelf = BackupShelf()
        repeat(4) { shelf = shelf.saved("phone", start + it * day) }
        val before = shelf.copies.drop(1)
        repeat(6) { shelf = shelf.saved("phone", start + 3 * day + it * hour / 4) }
        assertEquals(before, shelf.copies.drop(1))
    }

    @Test fun phonesDontTakeEachOthersPlaces() {
        var shelf = BackupShelf().saved("old", start)
        repeat(30) { shelf = shelf.saved("new", start + it * day) }
        assertEquals(1, shelf.copies.count { it.deviceId == "old" })
        repeat(20) { shelf = shelf.saved("phone $it", start + 40 * day + it) }
        assertEquals(20, shelf.copies.size)
        assertEquals(20, shelf.copies.map { it.place }.distinct().size)
        assertTrue(shelf.copies.none { it.deviceId == "old" })
    }

    @Test fun onceADay() {
        assertTrue(backupIsDue(0L, start))
        assertFalse(backupIsDue(start, start + 10 * hour))
        assertTrue(backupIsDue(start, start + 21 * hour))
        assertTrue(backupIsDue(start + 5 * day, start))
    }

    @Test fun onlyBackupsAreRead() {
        assertNull(parsePhoneBackup("""{"kind":"nuvio-history-backup","version":1}"""))
        assertNull(parsePhoneBackup("no"))
        val backup = PhoneBackup(PhoneBackup.KIND, 1, start, "Phone", parts = listOf("sagas"), open = "x")
        assertEquals(backup, parsePhoneBackup(backup.asText()))
        assertNull(BackupKind.of("something newer"))
    }

    @Test fun theVpnComesBackSwitchedOff() {
        val text = vpnSwitchedOff("""{"profiles":[{"id":"a"}],"selected":"a","scope":"APP","profileOverrides":{"2":{"selected":"a","scope":"STREAMS"}}}""")
        assertFalse("APP" in text || "STREAMS" in text)
        assertEquals(2, text.split("\"OFF\"").size - 1)
        assertEquals(3, text.split("\"a\"").size - 1)
    }

    @Test fun ownSagasAndRatingsStay() {
        val own = SagaBackup(listOf(MySaga(id = "1", name = "Mine")), hidden = setOf("x"))
        val saved = SagaBackup(listOf(MySaga(id = "1", name = "Old"), MySaga(id = "2", name = "Other")), deleted = setOf("y"))
        assertEquals(listOf("Mine", "Other"), own.plus(saved).sagas.map { it.name })
        assertEquals(own.plus(saved), own.plus(saved).plus(saved))

        val state = CurioStoredState(loved = listOf("a"), ratedAt = mapOf("a" to 5L))
        val old = CurioStoredState(liked = listOf("b"), dismissed = listOf("a", "c"), ratedAt = mapOf("a" to 1L, "b" to 2L), opened = true)
        val both = state.plus(old)
        assertEquals(listOf("a"), both.loved)
        assertEquals(listOf("b"), both.liked)
        assertEquals(listOf("c"), both.dismissed)
        assertEquals(5L, both.ratedAt?.get("a"))
        assertNotEquals(state, both)
        assertEquals(both, both.plus(old))
    }
}
