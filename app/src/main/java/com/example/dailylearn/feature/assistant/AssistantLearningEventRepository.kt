package com.example.dailylearn.feature.assistant

import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

internal class AssistantLearningEventRepository(
    private val dao: AssistantLearningEventDao,
) {
    suspend fun record(userId: String, event: LearningEvent) {
        require(userId.isNotBlank() && event.eventId.isNotBlank() && event.workspaceId.isNotBlank())
        dao.insert(
            AssistantLearningEventEntity(
                eventId = event.eventId,
                userId = userId,
                workspaceId = event.workspaceId,
                featureId = event.featureId,
                occurredAt = event.occurredAt,
                topic = event.topic,
            )
        )
    }

    fun observeCombined(
        session: StudySession,
        externalSources: List<Flow<List<LearningEvent>>> = emptyList(),
    ): Flow<List<LearningEvent>> {
        val localFlow = dao.observeEvents(session.userId, session.workspaceId)
        val allFlows = listOf(localFlow) + externalSources
        return combine(allFlows) { batches ->
            batches.asSequence()
                .flatMap { it.asSequence() }
                .filter { it.workspaceId == session.workspaceId }
                .distinctBy(LearningEvent::eventId)
                .sortedWith(compareByDescending<LearningEvent> { it.occurredAt }.thenByDescending { it.eventId })
                .toList()
        }
    }

    fun observeWeeklyGoal(session: StudySession): Flow<Int?> =
        dao.observeWeeklyGoal(session.userId, session.workspaceId)

    suspend fun updateWeeklyGoal(session: StudySession, target: Int, nowMillis: Long = System.currentTimeMillis()) {
        val bounded = target.coerceIn(1, 500)
        dao.upsertGoal(
            StudyGoalEntity(
                scopeKey = assistantScopeKey(session),
                userId = session.userId,
                workspaceId = session.workspaceId,
                weeklyTargetEvents = bounded,
                updatedAtMillis = nowMillis,
            )
        )
    }
}
