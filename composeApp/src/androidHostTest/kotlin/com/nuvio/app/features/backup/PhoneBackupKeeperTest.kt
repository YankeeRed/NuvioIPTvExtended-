package com.nuvio.app.features.backup

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import androidx.test.core.app.ApplicationProvider
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Backups to a server that is only a map, and the page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1500dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneBackupKeeperTest {
    @get:Rule val compose = createComposeRule()

    private class Shelves : BackupStore {
        val places = mutableMapOf<Pair<Int, String>, JsonElement>()
        var isDown = false
        override suspend fun read(profileId: Int, place: String): JsonElement? {
            check(!isDown)
            return places[profileId to place]
        }
        override suspend fun write(profileId: Int, place: String, value: JsonElement) {
            check(!isDown)
            places[profileId to place] = value
        }
    }

    private class Part(var text: String?) : BackupPart {
        override suspend fun save(profileId: Int) = text
        override suspend fun restore(profileId: Int, text: String): Boolean {
            if (this.text != null) return false
            this.text = text
            return true
        }
    }

    private object Broken : BackupPart {
        override suspend fun save(profileId: Int): String? = error("no")
        override suspend fun restore(profileId: Int, text: String): Boolean = error("no")
    }

    @Before fun start() = LiveTvFiles.initialize(ApplicationProvider.getApplicationContext<Application>())

    private var time = 1_796_000_000_000L

    /** A phone that never made a backup: they'd share the one file of this test otherwise. */
    private fun phone(name: String, server: BackupStore, parts: Map<BackupKind, BackupPart>): PhoneBackupKeeper {
        LiveTvFiles.delete(LiveTvDirs.STATE, "phone_backup.json")
        return PhoneBackupKeeper(server, { parts }, now = { time }, deviceId = { name }, activeProfile = { 1 }, serverIsReady = { true })
    }

    @Test fun aNewPhoneGetsEverythingBack() = runBlocking<Unit> {
        val server = Shelves()
        val old = phone("old", server, mapOf(BackupKind.SAGAS to Part("two sagas"), BackupKind.MUSIC to Part("a heart \u0000 ♥"), BackupKind.KEYS to Part("secret")))
        val made = old.backUp(1)
        assertFalse(assertNotNull(made.copy).locked)
        assertFalse("secret" in server.places.values.joinToString())

        val sagas = Part(null)
        val music = Part(null)
        val new = phone("new", server, mapOf(BackupKind.SAGAS to sagas, BackupKind.MUSIC to music, BackupKind.CURIO to Part(null)))
        val offer = assertNotNull(new.toOffer(1))
        val backup = assertNotNull(new.load(1, offer))
        assertTrue(new.opensHere(backup))
        assertEquals(BackupRestored.Done(listOf(BackupKind.SAGAS, BackupKind.MUSIC), emptyList(), emptyList()), new.restore(1, backup, null))
        assertEquals("two sagas", sagas.text)
        assertEquals("a heart \u0000 ♥", music.text)
        assertEquals(BackupRestored.Done(emptyList(), listOf(BackupKind.SAGAS, BackupKind.MUSIC), emptyList()), new.restore(1, backup, null))
        // It has things of its own now.
        assertNull(new.toOffer(1))
    }

    @Test fun onlyThePasswordOpensTheLockedPart() {
        val salt = BackupLock.newSalt()
        val key = BackupLock.keyFrom("right one", salt)
        assertEquals(key, BackupLock.keyFrom("right one", salt))
        val locked = BackupLock.lock("""{"keys":"secret"}""", key)
        assertEquals("""{"keys":"secret"}""", BackupLock.unlock(locked, key))
        assertNull(BackupLock.unlock(locked, BackupLock.keyFrom("wrong one", salt)))
        assertNull(BackupLock.unlock(locked, BackupLock.keyFrom("right one", BackupLock.newSalt())))
        assertNull(BackupLock.unlock(locked.replaceRange(30, 31, if (locked[30] == 'A') "B" else "A"), key))
        assertNull(BackupLock.unpack("not packed"))

        val keys = Part(null)
        val phone = phone("new", Shelves(), mapOf(BackupKind.KEYS to keys))
        val backup = PhoneBackup(PhoneBackup.KIND, 1, open = BackupLock.pack("{}"), locked = LockedText(salt, locked))
        runBlocking {
            assertFalse(phone.opensHere(backup))
            assertEquals(BackupRestored.WrongPassword, phone.restore(1, backup, "wrong one"))
            assertEquals(BackupRestored.Done(emptyList(), emptyList(), emptyList()), phone.restore(1, backup, null, withLocked = false))
            assertNull(keys.text)
        }
    }

    /** The well-known test value for this way of making keys, so another app could open a backup too. */
    @Test fun theKeyIsPbkdf2() {
        val spec = javax.crypto.spec.PBEKeySpec("passwörd".toCharArray(), ByteArray(16) { it.toByte() }, 210_000, 256)
        val known = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val salt = java.util.Base64.getEncoder().encodeToString(ByteArray(16) { it.toByte() })
        assertEquals(java.util.Base64.getEncoder().encodeToString(known), BackupLock.keyFrom("passwörd", salt))
    }

    @Test fun backsUpByItselfOnlyWhenDueAndChanged() = runBlocking<Unit> {
        val server = Shelves()
        val part = Part("one")
        val phone = phone("p", server, mapOf(BackupKind.SAGAS to part))
        fun copies() = phone.state.value.copies.orEmpty().size
        phone.backUpIfDue(1)
        assertEquals(1, copies())
        part.text = "two"
        time += 3_600_000L
        phone.backUpIfDue(1)
        assertEquals(1, copies())
        time += 24 * 3_600_000L
        server.isDown = true
        phone.backUpIfDue(1)
        assertTrue(phone.state.value.failed)
        server.isDown = false
        time += 2 * 3_600_000L
        phone.backUpIfDue(1)
        assertFalse(phone.state.value.failed)
        assertEquals(2, copies())
        time += 48 * 3_600_000L
        phone.backUpIfDue(1)
        assertEquals(2, copies())
    }

    @Test fun aPartThatCantBeReadDoesntStopTheOthers() = runBlocking<Unit> {
        val phone = phone("p", Shelves(), mapOf(BackupKind.SAGAS to Part("x"), BackupKind.CURIO to Broken))
        val made = phone.backUp(1)
        assertNotNull(made.copy)
        assertEquals(listOf(BackupKind.CURIO), made.missing)
    }

    @Test fun thePageShowsTheCopies() {
        val day = 24 * 3_600_000L
        val picked = mutableListOf<BackupCopy>()
        val copies = listOf(
            BackupCopy(2, time, "me", "Pixel 9 Pro", locked = true), BackupCopy(3, time - day, "me", "Pixel 9 Pro", locked = true),
            BackupCopy(1, time - 6 * day, "me", "Pixel 9 Pro", weekly = true), BackupCopy(4, time - 30 * day, "other", "Galaxy S21"),
        )
        compose.setContent {
            NuvioTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    BackupPage(PhoneBackupState(hasPassword = true, copies = copies, lastAtMs = time), ready = true, busy = false, message = null, thisDevice = "me",
                        isTablet = false, onBackUp = {}, onAutomatic = {}, onPassword = {}, onCopy = { picked += it }, onSaveFile = {}, onOpenFile = {})
                }
            }
        }
        listOf("Backed up to your server", "Back up now", "Back up automatically", "Save to a file", "Restore from a file").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        picture("backup")
        compose.onNodeWithText("Galaxy S21").performClick()
        assertEquals(copies.takeLast(1), picked)
    }

    @Test fun withoutAServerThereAreOnlyFiles() {
        compose.setContent {
            NuvioTheme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                    BackupPage(PhoneBackupState(), ready = false, busy = false, message = null, thisDevice = "me", isTablet = false,
                        onBackUp = {}, onAutomatic = {}, onPassword = {}, onCopy = {}, onSaveFile = {}, onOpenFile = {})
                }
            }
        }
        compose.onNodeWithText("No server to save to").assertIsDisplayed()
        compose.onNodeWithText("Back up now").assertDoesNotExist()
        compose.onNodeWithText("Save to a file").assertIsDisplayed()
        picture("backup-no-server")
    }

    private fun picture(name: String) {
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    }
}
