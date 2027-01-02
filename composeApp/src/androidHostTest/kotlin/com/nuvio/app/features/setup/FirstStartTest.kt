package com.nuvio.app.features.setup

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.auth.HomeServerAnswer
import com.nuvio.app.features.backup.BackupKind
import com.nuvio.app.features.backup.BackupLock
import com.nuvio.app.features.backup.BackupPart
import com.nuvio.app.features.backup.BackupRestored
import com.nuvio.app.features.backup.OwnServer
import com.nuvio.app.features.backup.PhoneBackupKeeper
import com.nuvio.app.features.backup.PhoneBackups
import com.nuvio.app.features.backup.SignInStore
import com.nuvio.app.features.backup.SignInsBack
import com.nuvio.app.features.backup.SignInsPart
import com.nuvio.app.features.livetv.data.LiveTvDirs
import com.nuvio.app.features.livetv.data.LiveTvFiles
import com.nuvio.app.tv.link.TvLinkCopies
import com.nuvio.app.tv.link.TvLinkMessage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FirstStartTest {
    @get:Rule val compose = createComposeRule()

    @Before fun start() {
        LiveTvFiles.initialize(ApplicationProvider.getApplicationContext<Application>())
        LiveTvFiles.delete(LiveTvDirs.STATE, "first_start")
        FirstStart.reopen()
    }

    @Test fun theFirstPageComesOnce() {
        assertEquals(FirstStep.WELCOME, FirstStart.load())
        FirstStart.go(FirstStep.RESTORE)
        FirstStart.reopen()
        // Closed in the middle of it: it goes on where it was.
        assertEquals(FirstStep.RESTORE, FirstStart.load())
        FirstStart.go(FirstStep.DONE)
        // Signing out forgets the account's things, not this.
        PhoneBackups.clearLocalState()
        FirstStart.reopen()
        assertEquals(FirstStep.DONE, FirstStart.load())
    }

    private class Accounts(vararg signedIn: Pair<String, String>, private val broken: String? = null) : SignInStore {
        val held = mutableMapOf(*signedIn)
        var told = 0
        override val ids = setOf("trakt", "youtube", "spotify", "spotify_app", "lastfm")
        override suspend fun read(profileId: Int, id: String): String? { check(id != broken); return held[id] }
        override suspend fun write(profileId: Int, id: String, text: String): Boolean { check(id != broken); return held.putIfAbsent(id, text) == null }
        override suspend fun written(profileId: Int) { told++ }
    }

    @Test fun signInsComeBackWithoutReplacingAny() = runBlocking<Unit> {
        val saved = assertNotNull(SignInsPart { listOf(Accounts("trakt" to "old phone", "youtube" to "a", "spotify" to "b", "spotify_app" to "c", "lastfm" to "d", broken = "lastfm")) }.save(1))
        assertFalse("lastfm" in saved)
        val new = Accounts("trakt" to "mine", broken = "youtube")
        val part = SignInsPart { listOf(new) }
        assertTrue(part.restore(1, saved))
        assertEquals(mapOf("trakt" to "mine", "spotify" to "b", "spotify_app" to "c"), new.held.toMap())
        assertEquals(SignInsBack(listOf("Spotify"), listOf("Trakt"), listOf("YouTube")), part.last.value)
        assertEquals(1, new.told)
        assertFalse(part.restore(1, saved))
        assertEquals(1, new.told)
        assertNull(SignInsPart { listOf(Accounts()) }.save(1))
    }

    private class Part(var text: String?) : BackupPart {
        override suspend fun save(profileId: Int) = text
        override suspend fun restore(profileId: Int, text: String): Boolean = (this.text == null).also { if (it) this.text = text }
    }

    private fun keeper(vararg parts: Pair<BackupKind, BackupPart>) = PhoneBackupKeeper(OwnServer, { mapOf(*parts) }, activeProfile = { 1 }, serverIsReady = { false })

    @Test fun thePhoneCopiesToTheTv() = runBlocking<Unit> {
        val packed = assertNotNull(keeper(BackupKind.SAGAS to Part("two"), BackupKind.SIGN_INS to Part("secret")).copyText(1))
        val pieces = TvLinkCopies.Pieces()
        assertEquals(listOf<Boolean?>(true), TvLinkCopies.pieces(packed).map(pieces::add))
        val got = assertNotNull(TvLinkCopies.waiting.value)
        val sagas = Part(null)
        val signIns = Part("here already")
        assertEquals(BackupRestored.Done(listOf(BackupKind.SAGAS), listOf(BackupKind.SIGN_INS), emptyList()), keeper(BackupKind.SAGAS to sagas, BackupKind.SIGN_INS to signIns).restoreCopy(1, got))
        assertEquals("two" to "here already", sagas.text to signIns.text)
        TvLinkCopies.take(got)
        assertNull(TvLinkCopies.waiting.value)

        // In several pieces, and with one missing.
        val long = BackupLock.pack(buildString { val random = kotlin.random.Random(1); repeat(700_000) { append(random.nextInt(32, 126).toChar()) } })
        val many = TvLinkCopies.pieces(long)
        assertTrue(many.size > 1)
        assertEquals(List<Boolean?>(many.size - 1) { null } + true, many.map(pieces::add))
        assertEquals(long, TvLinkCopies.waiting.value)
        TvLinkCopies.take(long)
        assertEquals(false, pieces.add(TvLinkMessage.Copy(1, 3, "x")))
        assertEquals(false, pieces.add(TvLinkMessage.Copy(0, 1, "not packed")))
    }

    /** Word for word what lockHomeServer in composeApp/build.gradle.kts does. */
    private fun lockedByTheBuild(address: String, code: String): String {
        val plain = code.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(plain.toCharArray(), salt, 210_000, 256)).encoded
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(address.toByteArray()) } }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD("nuvio-phone-backup".toByteArray())
        val base64 = Base64.getEncoder()
        return base64.encodeToString(salt) + "|" + base64.encodeToString(iv + cipher.doFinal(zipped))
    }

    @Test fun onlyTheCodeOpensTheServer() = runBlocking<Unit> {
        val locked = lockedByTheBuild("https://server.example", "Green River-Seven Lamp")
        assertFalse("server.example" in locked)
        assertEquals("https://server.example", HomeServer.address("green river seven lamp ", locked))
        assertNull(HomeServer.address("green river seven lamb", locked))
        assertNull(HomeServer.address("", locked))
        assertNull(HomeServer.address("green river seven lamp", ""))
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("NUVIO_TEST_SCREENSHOTS")?.takeIf { it.isNotBlank() } ?: return
        val target = File(folder, "$name.jpg").apply { parentFile!!.mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun thePhonesFirstPage() {
        val picked = mutableListOf<FirstStep>()
        compose.setContent { NuvioTheme(ticketLook = true) { FirstStartPage(fromPhone = false) { picked += it } } }
        save("first-phone")
        compose.onNodeWithText("Copy from my phone").assertDoesNotExist()
        compose.onNodeWithText("Restore my backup").performClick()
        compose.onNodeWithText("I'm new here").performClick()
        assertEquals(listOf(FirstStep.RESTORE, FirstStep.NEW), picked)
    }

    @Test
    @Config(qualifiers = "en-rUS-w960dp-h540dp-land-television-xhdpi")
    fun theTvsFirstPage() {
        val picked = mutableListOf<FirstStep>()
        compose.setContent { NuvioTheme(ticketLook = true) { FirstStartPage(fromPhone = true) { picked += it } } }
        save("first-tv")
        compose.onNodeWithText("Copy from my phone").assertIsDisplayed().performClick()
        assertEquals(listOf(FirstStep.COPY), picked)
    }

    @Test fun theListSaysWhatIsConnected() {
        val opened = mutableListOf<SetupStep>()
        compose.setContent {
            NuvioTheme(ticketLook = true) {
                Box(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                    SetupList(SetupStep.entries, mapOf(SetupStep.SERVER to "", SetupStep.TRACKING to "Trakt, AniList"), isTablet = false) { opened += it }
                }
            }
        }
        save("setup-list")
        compose.onNodeWithText("2 of 9 connected").assertExists()
        compose.onNodeWithText("Connected: Trakt, AniList").assertExists()
        compose.onNodeWithText("Gemini key").performClick()
        assertEquals(listOf(SetupStep.GEMINI), opened)
    }

    // Width qualifiers make Robolectric loop on text-field dialogs: robolectric/robolectric#8460.
    @Test
    @Config(qualifiers = "h891dp")
    fun aWrongCodeIsSaid() {
        var closed = false
        compose.setContent {
            NuvioTheme(ticketLook = true) { HomeCodeDialog({ closed = true }) { if (it == "right") HomeServerAnswer.OPENED else HomeServerAnswer.WRONG_CODE } }
        }
        compose.onNodeWithText("Code").performTextInput("wrong")
        compose.onNodeWithText("Open").performClick()
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithText("That isn't the code. Capitals, spaces and dashes don't matter.").assertExists() }.isSuccess }
        assertFalse(closed)
    }
}
