package com.example.dailylearn.feature.planner

import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Exposes F09 events in the shared F23 format, scoped to the active session. */
internal class PlannerLearningEventRepository(private val dao: StudyTaskDao) {
    fun observeEvents(session: StudySession): Flow<List<LearningEvent>> =
        dao.observeEvents(session.userId, session.workspaceId).map { events ->
            events.map { event ->
                LearningEvent(
                    eventId = event.eventId,
                    workspaceId = event.workspaceId,
                    featureId = event.featureId,
                    occurredAt = event.occurredAt,
                    topic = event.topic,
                )
            }
        }
}
