package com.example.dailylearn.feature.journey.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StarJourneyTest {
    @Test fun unlocksOnlyAtTheSpecifiedThresholds() {
        val dates = (1..15).map { "2026-12-%02d".format(it) }
        val cases = listOf(0 to 0, 1 to 1, 2 to 1, 3 to 2, 6 to 2, 7 to 3, 13 to 3, 14 to 4, 15 to 4)
        cases.forEach { (count, unlocked) ->
            assertEquals(unlocked, StarJourney.fromDates(dates.take(count)).unlockedMilestones.size)
        }
        assertNull(StarJourney.fromDates(dates).nextMilestone)
    }

    @Test fun countsDistinctDaysEvenWhenThereAreGapsOrDuplicates() {
        val progress = StarJourney.fromDates(listOf("2026-12-01", "2026-12-01", "2026-12-03", "2026-12-07"))
        assertEquals(3, progress.stars)
        assertEquals(listOf(1, 3), progress.unlockedMilestones)
        assertEquals(7, progress.nextMilestone)
        assertEquals(4, progress.starsToNext)
    }
}
