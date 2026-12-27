package com.nuvio.app.features.updater

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.nuvio.app.features.notifications.UpdateCheckOutcome
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppUpdateNoticesTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @BeforeTest
    fun allowNotifications() {
        context.getSharedPreferences("nuvio_updater", Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AndroidAppUpdaterPlatform.initialize(context)
    }

    private fun check(tag: String) = runBlocking {
        AppUpdateNotices.check(context) { _, _ ->
            Result.success(AppUpdate(tag, tag, "", null, "app.apk", "https://example.com/app.apk", null))
        }
    }

    private fun shown() = shadowOf(manager).size()

    @Test
    fun `a new version is announced once`() {
        check("999.0.0")
        assertEquals(1, shown())
        AppUpdateNotices.dismiss(context)
        check("999.0.0")
        assertEquals(0, shown())
        check("999.0.1")
        assertEquals(1, shown())
    }

    @Test
    fun `nothing is announced for an old or skipped version or when it is turned off`() {
        check("0.0.1")
        AppUpdaterPlatform.setIgnoredTag("999.0.0")
        check("999.0.0")
        context.getSharedPreferences("nuvio_updater", Context.MODE_PRIVATE).edit().putBoolean("update_notices", false).commit()
        check("999.0.1")
        assertEquals(0, shown())
    }

    @Test
    fun `how a check went is told and kept`() {
        assertEquals(UpdateCheckOutcome.NothingNew, check("0.0.1"))
        assertEquals(UpdateCheckOutcome.Announced, check("999.0.0"))
        assertEquals(UpdateCheckOutcome.Failed, runBlocking { AppUpdateNotices.check(context) { _, _ -> Result.failure(java.io.IOException()) } })
        assertEquals(null, AndroidAppUpdaterPlatform.lastCheck())
        AndroidAppUpdaterPlatform.saveCheck(UpdateCheckOutcome.Failed)
        assertEquals(UpdateCheckOutcome.Failed, AndroidAppUpdaterPlatform.lastCheck()?.outcome)
    }

    @Test
    fun `nothing is asked without permission to notify`() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        check("999.0.0")
        assertEquals(null, AndroidAppUpdaterPlatform.announcedTag())
    }
}
