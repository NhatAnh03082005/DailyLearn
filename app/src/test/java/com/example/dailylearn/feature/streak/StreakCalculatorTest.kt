package com.example.dailylearn.feature.streak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class StreakCalculatorTest {

    @Test
    fun creditsLocalDateAcrossUtcMidnightBoundary() {
        val hcmZone = TimeZone.getTimeZone("GMT+07:00")
        // 2026-12-22T17:30:00Z == 2026-12-23 00:30:00 in UTC+7
        val localDate = StreakCalculator.parseUtcTimestampToLocalDate("2026-12-22T17:30:00.000Z", hcmZone)
        assertEquals("2026-12-23", localDate)
        assertEquals("2026-12-22", StreakCalculator.parseUtcTimestampToLocalDate("2026-12-22T17:30:00Z", TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun deduplicatesSameDayAndKeepsYesterdayGraceUnlit() {
        val dupToday = listOf("2026-12-23", "2026-12-23", "2026-12-22")
        val lit = StreakCalculator.calculateStreak(dupToday, todayLocalDate = "2026-12-23")
        assertTrue(lit.isLitToday)
        assertEquals(2, lit.currentStreakDays)
        assertEquals(2, lit.totalStudyDays)
        assertEquals(PetStage.HATCHLING, lit.petStage)
        assertEquals(5, lit.daysToNextStage)

        val unlitYesterday = StreakCalculator.calculateStreak(listOf("2026-12-22", "2026-12-21"), todayLocalDate = "2026-12-23")
        assertFalse(unlitYesterday.isLitToday)
        assertEquals(2, unlitYesterday.currentStreakDays)
        assertEquals(2, unlitYesterday.totalStudyDays)
    }

    @Test
    fun missedDayResetsStreakButNeverRegressesPetStage() {
        val sevenDays = listOf(
            "2026-12-10", "2026-12-11", "2026-12-12", "2026-12-13",
            "2026-12-14", "2026-12-15", "2026-12-16",
        )
        val afterGap = StreakCalculator.calculateStreak(sevenDays, todayLocalDate = "2026-12-23")
        assertFalse(afterGap.isLitToday)
        assertEquals(0, afterGap.currentStreakDays)
        assertEquals(7, afterGap.totalStudyDays)
        assertEquals(PetStage.ADULT, afterGap.petStage)
        assertEquals(0, afterGap.daysToNextStage)

        val restarted = StreakCalculator.calculateStreak(sevenDays + "2026-12-23", todayLocalDate = "2026-12-23")
        assertTrue(restarted.isLitToday)
        assertEquals(1, restarted.currentStreakDays)
        assertEquals(8, restarted.totalStudyDays)
        assertEquals(PetStage.ADULT, restarted.petStage)
    }

    @Test
    fun transitionsPetStagesAndHandlesYearBoundary() {
        assertEquals(PetStage.EGG, StreakCalculator.calculateStreak(emptyList(), "2026-01-01").petStage)
        assertEquals(1, StreakCalculator.daysToNextStage(0))
        assertEquals("2025-12-31", StreakCalculator.previousLocalDate("2026-01-01"))
        assertEquals("2024-02-29", StreakCalculator.previousLocalDate("2024-03-01"))
    }

    @Test
    fun onlyEligibleRealStudyActivitiesIgniteStreak() {
        assertTrue(StreakCalculator.isEligibleStudyIgnition("F13", 1))
        assertTrue(StreakCalculator.isEligibleStudyIgnition("F18", 1))
        assertFalse(StreakCalculator.isEligibleStudyIgnition("F18", 0))
        assertFalse(StreakCalculator.isEligibleStudyIgnition("F13", 0))
        assertFalse(StreakCalculator.isEligibleStudyIgnition("F09", 5))
        assertFalse(StreakCalculator.isEligibleStudyIgnition("F20", 3))
        assertFalse(StreakCalculator.isEligibleStudyIgnition("F21", 2))
    }
}
