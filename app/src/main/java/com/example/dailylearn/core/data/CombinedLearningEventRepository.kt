package com.example.dailylearn.core.data

import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.planner.PlannerLearningEventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Combines the device-local event sources used by the seminar progress screen. */
internal class CombinedLearningEventRepository(
    private val reviews: LearningEventRepository,
    private val planner: PlannerLearningEventRepository,
) {
    fun observeEvents(session: StudySession): Flow<List<LearningEvent>> = combine(
        reviews.observeEvents(session),
        planner.observeEvents(session),
    ) { reviewEvents, plannerEvents ->
        (reviewEvents + plannerEvents)
            .distinctBy(LearningEvent::eventId)
            .sortedWith(compareBy(LearningEvent::occurredAt, LearningEvent::eventId))
    }
}
