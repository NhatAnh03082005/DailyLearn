package com.example.dailylearn.feature.journey.domain

/** A reminder is eligible at most once per local day and only after the chosen local time. */
internal object FlameReminderPolicy {
    fun shouldNotify(
        enabled: Boolean,
        permissionGranted: Boolean,
        currentHour: Int,
        currentMinute: Int,
        reminderHour: Int,
        reminderMinute: Int,
        studiedToday: Boolean,
        alreadyNotifiedToday: Boolean,
    ): Boolean {
        require(currentHour in 0..23 && reminderHour in 0..23)
        require(currentMinute in 0..59 && reminderMinute in 0..59)
        val now = currentHour * 60 + currentMinute
        val target = reminderHour * 60 + reminderMinute
        return enabled && permissionGranted && now >= target && !studiedToday && !alreadyNotifiedToday
    }
}
