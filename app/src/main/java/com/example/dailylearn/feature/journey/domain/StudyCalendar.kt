package com.example.dailylearn.feature.journey.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class CalendarMonth(val year: Int, val month: Int) {
    init { require(year in 1..9999 && month in 1..12) }

    fun move(offset: Int): CalendarMonth {
        val index = (year - 1) * 12 + month - 1 + offset
        require(index in 0 until 9999 * 12)
        return CalendarMonth(index / 12 + 1, index % 12 + 1)
    }

    fun date(day: Int): String = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)
}

data class CalendarGrid(val leadingEmptyDays: Int, val daysInMonth: Int, val firstDayOfWeek: Int)

object StudyCalendar {
    fun grid(month: CalendarMonth, locale: Locale): CalendarGrid {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), locale).apply {
            clear()
            set(month.year, month.month - 1, 1, 12, 0, 0)
        }
        return CalendarGrid(
            (calendar.get(Calendar.DAY_OF_WEEK) - calendar.firstDayOfWeek + 7) % 7,
            calendar.getActualMaximum(Calendar.DAY_OF_MONTH),
            calendar.firstDayOfWeek,
        )
    }
}
