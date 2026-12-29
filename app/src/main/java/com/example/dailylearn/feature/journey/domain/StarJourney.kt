package com.example.dailylearn.feature.journey.domain

/** Unlocks are based on distinct recorded study dates, not the current streak. */
internal data class StarJourneyProgress(
    val stars: Int,
    val unlockedMilestones: List<Int>,
    val nextMilestone: Int?,
) {
    val starsToNext: Int get() = nextMilestone?.let { (it - stars).coerceAtLeast(0) } ?: 0
}

internal object StarJourney {
    val milestones: List<Int> = listOf(1, 3, 7, 14)

    fun fromDates(dates: Collection<String>): StarJourneyProgress {
        val stars = dates.toSet().size
        return StarJourneyProgress(
            stars = stars,
            unlockedMilestones = milestones.filter { it <= stars },
            nextMilestone = milestones.firstOrNull { it > stars },
        )
    }
}
