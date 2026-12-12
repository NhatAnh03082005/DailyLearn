package com.example.dailylearn.feature.planner

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal enum class PlannerPeriod { ALL, WEEK, MONTH }

internal data class PlannerDateRange(val start: Long, val endExclusive: Long)

internal object PlannerCalendar {
    private val utc = TimeZone.getTimeZone("UTC")

    fun today(): Long {
        val local = Calendar.getInstance()
        return Calendar.getInstance(utc).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun range(anchor: Long, period: PlannerPeriod, locale: Locale): PlannerDateRange {
        require(period != PlannerPeriod.ALL)
        val start = Calendar.getInstance(utc, locale).apply {
            timeInMillis = anchor
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (period == PlannerPeriod.WEEK) {
                val offset = (get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7
                add(Calendar.DAY_OF_MONTH, -offset)
            } else {
                set(Calendar.DAY_OF_MONTH, 1)
            }
        }
        val end = start.clone() as Calendar
        end.add(if (period == PlannerPeriod.WEEK) Calendar.WEEK_OF_YEAR else Calendar.MONTH, 1)
        return PlannerDateRange(start.timeInMillis, end.timeInMillis)
    }

    fun move(anchor: Long, period: PlannerPeriod, amount: Int, locale: Locale): Long {
        val start = range(anchor, period, locale).start
        return Calendar.getInstance(utc, locale).apply {
            timeInMillis = start
            add(if (period == PlannerPeriod.WEEK) Calendar.WEEK_OF_YEAR else Calendar.MONTH, amount)
        }.timeInMillis
    }
}
