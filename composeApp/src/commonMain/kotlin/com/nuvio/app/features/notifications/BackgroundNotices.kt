package com.nuvio.app.features.notifications

/** How the last look for a new version while the app was closed went. */
internal enum class UpdateCheckOutcome { NothingNew, Announced, Failed, WaitingForVpn, NotAllowed }

internal data class UpdateCheck(val atMs: Long, val outcome: UpdateCheckOutcome)

/** What this phone lets the app do while it is closed. Set by Android; everything stays null elsewhere. */
internal object BackgroundNotices {
    /** False while the phone's battery saving may hold back what the app does in the background. */
    var runsFreely: (() -> Boolean)? = null
    var askToRunFreely: (() -> Unit)? = null
    var openPhoneSettings: (() -> Unit)? = null
    var lastUpdateCheck: (() -> UpdateCheck?)? = null

    /** Shows one notification now and one [TEST_MINUTES] later, the way a new episode does. False when it isn't allowed. */
    var test: (suspend () -> Boolean)? = null

    const val TEST_MINUTES = 2
}
