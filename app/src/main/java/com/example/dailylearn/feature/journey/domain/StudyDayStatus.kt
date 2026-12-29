package com.example.dailylearn.feature.journey.domain

import java.util.Calendar
import java.util.TimeZone

/** Status is derived from distinct local dates already recorded for one profile. */
data class StudyDayStatus(
    val learnedToday: Boolean,
    val currentStreak: Int,
    val totalStudyDays: Int,
)

object StudyDayCalculator {
    fun calculate(dates: Collection<String>, today: String): StudyDayStatus {
        val days = dates.toSet()
        val learnedToday = today in days
        var cursor = when {
            learnedToday -> today
            previousDay(today) in days -> previousDay(today)
            else -> null
        }
        var streak = 0
        while (cursor != null && cursor in days) {
            streak++
            cursor = previousDay(cursor)
        }
        return StudyDayStatus(learnedToday, streak, days.size)
    }

    private fun previousDay(date: String): String {
        require(date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(date.substring(0, 4).toInt(), date.substring(5, 7).toInt() - 1, date.substring(8, 10).toInt())
            timeInMillis
            add(Calendar.DAY_OF_MONTH, -1)
        }
        return "%04d-%02d-%02d".format(java.util.Locale.ROOT, calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH))
    }
}
