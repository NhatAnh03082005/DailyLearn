package com.example.dailylearn.core.data

import com.example.dailylearn.core.data.local.LearningEventDao
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow

internal class LearningEventRepository(private val dao: LearningEventDao) {
    fun observeEvents(session: StudySession): Flow<List<LearningEvent>> =
        dao.observeEvents(session.userId, session.workspaceId)
}
