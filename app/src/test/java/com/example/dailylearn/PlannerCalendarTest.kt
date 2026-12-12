package com.example.dailylearn

import com.example.dailylearn.feature.planner.PlannerCalendar
import com.example.dailylearn.feature.planner.PlannerDateRange
import com.example.dailylearn.feature.planner.PlannerPeriod
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class PlannerCalendarTest {
    private fun date(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    @Test
    fun weeksRespectLocaleAndCrossYearBoundaries() {
        val anchor = date(2027, 1, 1)
        assertEquals(
            PlannerDateRange(date(2026, 12, 27), date(2027, 1, 3)),
            PlannerCalendar.range(anchor, PlannerPeriod.WEEK, Locale.US),
        )
        assertEquals(
            PlannerDateRange(date(2026, 12, 28), date(2027, 1, 4)),
            PlannerCalendar.range(anchor, PlannerPeriod.WEEK, Locale.UK),
        )
        assertEquals(date(2027, 1, 8), PlannerCalendar.move(anchor, PlannerPeriod.WEEK, 1, Locale.UK))
    }

    @Test
    fun monthNavigationHandlesLeapDaysAndLongMonths() {
        val anchor = date(2024, 1, 31)
        val february = PlannerCalendar.move(anchor, PlannerPeriod.MONTH, 1, Locale.US)
        assertEquals(date(2024, 2, 29), february)
        assertEquals(
            PlannerDateRange(date(2024, 2, 1), date(2024, 3, 1)),
            PlannerCalendar.range(february, PlannerPeriod.MONTH, Locale.US),
        )
        assertEquals(date(2023, 12, 31), PlannerCalendar.move(anchor, PlannerPeriod.MONTH, -1, Locale.US))
    }
}
