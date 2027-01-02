package com.nuvio.app.features.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.nuvio.app.features.updater.AndroidAppUpdaterPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.notice_test_later
import nuvio.composeapp.generated.resources.notice_test_now
import nuvio.composeapp.generated.resources.notice_test_title
import org.jetbrains.compose.resources.getString

/**
 * Wakes the app for a new episode or a look for a new version. Android runs ordinary background work
 * when it suits the phone, which overnight can be many hours late; an alarm also goes off in a sleeping
 * phone. The background work stays as the second way, and whichever comes first shows the notification.
 */
internal object NoticeAlarms {
    const val EPISODES = "com.nuvio.app.notices.EPISODES"
    const val UPDATES = "com.nuvio.app.notices.UPDATES"
    const val TEST = "com.nuvio.app.notices.TEST"
    private const val PREFS = "nuvio_notice_alarms"
    private const val DAY_MS = 24 * 60 * 60_000L

    @Serializable
    internal data class Planned(val atMs: Long, val request: EpisodeReleaseNotificationRequest)

    private val json = Json { ignoreUnknownKeys = true }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** [key] is the profile's: each keeps its own list. */
    fun planEpisodes(context: Context, key: String, planned: List<Planned>) {
        val soonest = planned.sortedBy { it.atMs }.take(EPISODES_KEPT)
        prefs(context).edit().apply {
            if (soonest.isEmpty()) remove(key) else putString(key, json.encodeToString(soonest))
        }.apply()
        armEpisodes(context)
    }

    private fun planned(context: Context): List<Planned> = prefs(context).all.values.filterIsInstance<String>()
        .flatMap { saved -> runCatching { json.decodeFromString<List<Planned>>(saved) }.getOrDefault(emptyList()) }

    /** One alarm, for the first episode that is still to come. */
    fun armEpisodes(context: Context) {
        val now = System.currentTimeMillis()
        set(context, EPISODES, planned(context).map { it.atMs }.filter { it > now }.minOrNull())
    }

    suspend fun showDueEpisodes(context: Context) {
        val now = System.currentTimeMillis()
        planned(context).filter { it.atMs in (now - DAY_MS)..now }.forEach { EpisodeReleaseNotificationPlatform.showOnce(it.request) }
    }

    /** Null takes the alarm away. */
    @SuppressLint("MissingPermission")
    fun set(context: Context, action: String, atMs: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, NoticeAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            when {
                atMs == null -> alarms.cancel(intent)
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms() ->
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent)
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent)
            }
        }
    }

    suspend fun showTest(late: Boolean) = EpisodeReleaseNotificationPlatform.notifyNow(
        EpisodeReleaseNotificationRequest(
            requestId = "notice-test-$late",
            notificationTitle = getString(Res.string.notice_test_title),
            notificationBody = getString(if (late) Res.string.notice_test_later else Res.string.notice_test_now, BackgroundNotices.TEST_MINUTES),
            releaseDateIso = "",
            deepLinkUrl = "nuvio://",
        ),
    )

    /** Fills in what the settings page shows and offers. */
    fun connect(context: Context) {
        BackgroundNotices.runsFreely = {
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) != false
        }
        BackgroundNotices.askToRunFreely = {
            // The direct question needs a permission that only the full app has.
            val mayAsk = context.checkSelfPermission(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) == PackageManager.PERMISSION_GRANTED
            if (!(mayAsk && open(context, Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, ofApp = true)) &&
                !open(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, ofApp = false)
            ) {
                open(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ofApp = true)
            }
        }
        BackgroundNotices.openPhoneSettings = { open(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ofApp = true) }
        BackgroundNotices.test = {
            val allowed = EpisodeReleaseNotificationPlatform.notificationsAuthorized() || EpisodeReleaseNotificationPlatform.requestAuthorization()
            if (allowed) {
                showTest(late = false)
                set(context, TEST, System.currentTimeMillis() + BackgroundNotices.TEST_MINUTES * 60_000L)
            }
            allowed
        }
    }

    private fun open(context: Context, action: String, ofApp: Boolean): Boolean = runCatching {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (ofApp) intent.data = Uri.parse("package:${context.packageName}")
        context.startActivity(intent)
    }.isSuccess

    private const val EPISODES_KEPT = 200
}

class NoticeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Android stops a receiver after a minute.
                withTimeoutOrNull(45_000) { runCatching { handle(app, action) } }
            } finally {
                pending?.finish()
            }
        }
    }

    internal suspend fun handle(app: Context, action: String?) {
        EpisodeReleaseNotificationPlatform.initialize(app)
        AndroidAppUpdaterPlatform.initialize(app)
        when (action) {
            NoticeAlarms.TEST -> NoticeAlarms.showTest(late = true)
            NoticeAlarms.UPDATES -> {
                // The next one first: whatever happens to this look, there is another.
                AndroidAppUpdaterPlatform.planChecks()
                AndroidAppUpdaterPlatform.checkInBackground()
            }
            // The alarm itself, or after a restart or an update of the app, which can lose alarms.
            else -> {
                if (action != NoticeAlarms.EPISODES) AndroidAppUpdaterPlatform.planChecks()
                if (action == Intent.ACTION_MY_PACKAGE_REPLACED) AndroidAppUpdaterPlatform.onReplaced()
                NoticeAlarms.armEpisodes(app)
                NoticeAlarms.showDueEpisodes(app)
            }
        }
    }
}
