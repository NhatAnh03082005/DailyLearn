package com.example.dailylearn.core.data

import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.Flow

data class SearchRequest(val workspaceId: String, val documentIds: List<String>, val query: String)

interface KnowledgeRepository {
    suspend fun search(request: SearchRequest): List<Citation>
}

data class SolveRequest(
    val workspaceId: String,
    val documentIds: List<String>,
    val question: String,
)

data class Solution(val steps: List<String>, val answer: String, val citations: List<Citation>)

data class ChatRequest(
    val workspaceId: String,
    val documentIds: List<String>,
    val message: String,
    val conversationId: String? = null,
    val assistantInstructions: String? = null,
)

sealed interface ChatEvent {
    data class TextDelta(val text: String) : ChatEvent
    data class Completed(val conversationId: String, val citations: List<Citation>) : ChatEvent
}

interface AiGateway {
    suspend fun solve(request: SolveRequest): Solution
    fun chat(request: ChatRequest): Flow<ChatEvent>
}

enum class ErrorCode {
    INVALID_INPUT, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, OFFLINE, QUOTA_EXCEEDED, UNAVAILABLE, CONFLICT
}

class StudyDataException(val code: ErrorCode) : Exception(code.name)
