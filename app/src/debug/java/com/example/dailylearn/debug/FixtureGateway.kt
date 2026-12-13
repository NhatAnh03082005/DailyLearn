package com.example.dailylearn.debug

import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.KnowledgeRepository
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal class FixtureGateway(private val fixture: SeminarFixture) : KnowledgeRepository, AiGateway {
    override suspend fun search(request: SearchRequest) = with(request) {
        checkScope(workspaceId, documentIds)
        checkInput(query)
        delay(160)
        val keywords = fixture.searchAliases + fixture.searchQuery
        if (keywords.any { query.trim().contains(it, ignoreCase = true) }) {
            listOf(fixture.searchResult)
        } else {
            emptyList()
        }
    }

    override suspend fun solve(request: SolveRequest) = with(request) {
        checkScope(workspaceId, documentIds)
        checkInput(question)
        delay(250)
        if (question.trim() != fixture.solveQuestion) throw StudyDataException(ErrorCode.NOT_FOUND)
        fixture.solution
    }

    override fun chat(request: ChatRequest): Flow<ChatEvent> = flow {
        checkScope(request.workspaceId, request.documentIds)
        checkInput(request.message)
        if (request.message.trim() != fixture.chatMessage) {
            throw StudyDataException(ErrorCode.NOT_FOUND)
        }
        for (delta in fixture.chatDeltas) {
            delay(250)
            emit(ChatEvent.TextDelta(delta))
        }
        emit(ChatEvent.Completed(request.conversationId ?: fixture.conversationId, fixture.chatCitations))
    }

    private fun checkScope(workspaceId: String, documentIds: List<String>) {
        if (workspaceId != fixture.session.workspaceId ||
            documentIds.isEmpty() ||
            documentIds.any { it != fixture.document.documentId }
        ) {
            throw StudyDataException(ErrorCode.FORBIDDEN)
        }
    }

    private fun checkInput(text: String) {
        when {
            text.isBlank() -> throw StudyDataException(ErrorCode.INVALID_INPUT)
            text.trim().equals("offline", ignoreCase = true) ->
                throw StudyDataException(ErrorCode.OFFLINE)
            text.trim().equals("quota", ignoreCase = true) ->
                throw StudyDataException(ErrorCode.QUOTA_EXCEEDED)
        }
    }
}
