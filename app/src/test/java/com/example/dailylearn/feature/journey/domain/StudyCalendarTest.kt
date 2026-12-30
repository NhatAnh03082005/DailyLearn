package com.example.dailylearn.feature.journey.domain

import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyCalendarTest {
    @Test fun movesAcrossYearBoundaries() {
        assertEquals(CalendarMonth(2027, 1), CalendarMonth(2026, 12).move(1))
        assertEquals(CalendarMonth(2026, 12), CalendarMonth(2027, 1).move(-1))
    }

    @Test fun buildsLeapFebruaryAndLocaleWeekStart() {
        val month = CalendarMonth(2028, 2)
        assertEquals(29, StudyCalendar.grid(month, Locale.US).daysInMonth)
        assertEquals(Calendar.SUNDAY, StudyCalendar.grid(month, Locale.US).firstDayOfWeek)
        assertEquals(Calendar.MONDAY, StudyCalendar.grid(month, Locale.UK).firstDayOfWeek)
        assertEquals("2028-02-09", month.date(9))
    }
}
