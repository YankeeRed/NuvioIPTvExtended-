package com.nuvio.app.core.format

/** The phone's own choice between 14:30 and 2:30 PM, where the platform tells it apart from the language. */
object PhoneClock {
    var uses24Hours: () -> Boolean = { false }
}

fun phoneUses24HourClock(): Boolean = PhoneClock.uses24Hours()
