package com.example.dailylearn.feature.journey.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyDayCalculatorTest {
    @Test fun keepsYesterdayStreakBeforeTodayIsLearned() {
        assertEquals(StudyDayStatus(false, 2, 2), StudyDayCalculator.calculate(
            listOf("2026-12-30", "2026-12-31", "2026-12-31"), "2027-01-01",
        ))
    }

    @Test fun restartsAfterMissedDayWithoutLosingTotal() {
        assertEquals(StudyDayStatus(true, 1, 2), StudyDayCalculator.calculate(
            listOf("2026-12-30", "2027-01-01"), "2027-01-01",
        ))
    }
}
