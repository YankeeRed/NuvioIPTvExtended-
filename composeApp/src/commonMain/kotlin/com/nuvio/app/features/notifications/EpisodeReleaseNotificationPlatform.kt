package com.nuvio.app.features.notifications

internal expect object EpisodeReleaseNotificationPlatform {
    suspend fun notificationsAuthorized(): Boolean
    suspend fun requestAuthorization(): Boolean
    suspend fun scheduleEpisodeReleaseNotifications(requests: List<EpisodeReleaseNotificationRequest>)
    suspend fun clearScheduledEpisodeReleaseNotifications()
    suspend fun notifyNow(request: EpisodeReleaseNotificationRequest)

    /** Whether [DubAlerts.check] runs a few times a day without the app being open. */
    suspend fun setDubChecks(on: Boolean)
}