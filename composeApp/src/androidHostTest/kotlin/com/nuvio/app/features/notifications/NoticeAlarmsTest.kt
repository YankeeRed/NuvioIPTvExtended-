package com.nuvio.app.features.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NoticeAlarmsTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val shown = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val now = System.currentTimeMillis()

    @BeforeTest
    fun start() {
        listOf("nuvio_notice_alarms", "nuvio_episode_release_notifications_platform")
            .forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        EpisodeReleaseNotificationPlatform.initialize(context)
    }

    private fun episode(id: String, atMs: Long) = NoticeAlarms.Planned(
        atMs,
        EpisodeReleaseNotificationRequest(requestId = "$id-2099-01-01", notificationTitle = id, notificationBody = id, releaseDateIso = "2099-01-01", deepLinkUrl = "nuvio://downloads"),
    )

    private fun receive(action: String) = runBlocking { NoticeAlarmReceiver().handle(context, action) }

    private fun nextAlarm(): Long? = shadowOf(alarms).scheduledAlarms.minOfOrNull { it.triggerAtMs }

    @Test
    fun `the alarm is set for the first episode of all profiles`() {
        NoticeAlarms.planEpisodes(context, "one", listOf(episode("late", now + 900_000), episode("soon", now + 600_000)))
        NoticeAlarms.planEpisodes(context, "two", listOf(episode("sooner", now + 300_000)))
        assertEquals(now + 300_000, nextAlarm())
        NoticeAlarms.planEpisodes(context, "two", emptyList())
        assertEquals(now + 600_000, nextAlarm())
        NoticeAlarms.planEpisodes(context, "one", emptyList())
        assertNull(nextAlarm())
    }

    @Test
    fun `an episode that is out is shown once and the next one gets the alarm`() {
        NoticeAlarms.planEpisodes(context, "one", listOf(episode("out", now - 1_000), episode("next", now + 600_000), episode("old", now - 3 * 24 * 60 * 60_000L)))
        receive(NoticeAlarms.EPISODES)
        assertEquals(1, shown.size())
        assertEquals(now + 600_000, nextAlarm())
        context.getSystemService(NotificationManager::class.java).cancelAll()
        receive(NoticeAlarms.EPISODES)
        assertEquals(0, shown.size())
    }

    @Test
    fun `an episode isn't lost while notifications are off`() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NoticeAlarms.planEpisodes(context, "one", listOf(episode("out", now - 1_000)))
        receive(NoticeAlarms.EPISODES)
        assertEquals(0, shown.size())
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        receive(NoticeAlarms.EPISODES)
        assertEquals(1, shown.size())
    }

    @Test
    fun `the test comes now and again from the background`() {
        assertTrue(runBlocking { BackgroundNotices.test!!() })
        assertEquals(1, shown.size())
        assertTrue(nextAlarm()!! >= now + BackgroundNotices.TEST_MINUTES * 60_000L)
        receive(NoticeAlarms.TEST)
        assertEquals(2, shown.size())
    }
}
