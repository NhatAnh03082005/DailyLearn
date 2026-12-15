package com.example.dailylearn.feature.assistant

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import org.json.JSONArray
import org.json.JSONObject

internal enum class AssistantRole { TUTOR, SOCRATIC, EXAM_COACH }

internal enum class ResponseStyle { CONCISE, DETAILED, STEP_BY_STEP, SOCRATIC }

internal data class AssistantProfile(
    val id: String,
    val name: String,
    val role: AssistantRole,
    val responseStyle: ResponseStyle,
    val instructions: String,
    val allowedDocumentIds: List<String>,
    val currentVersion: Int,
    val isActive: Boolean,
    val updatedAtMillis: Long,
) {
    /** Builds the system instruction string sent with F21/F22 chat requests. */
    fun buildInstructions(): String {
        val parts = listOfNotNull(
            "Assistant: $name",
            "Role: ${role.name}",
            "Style: ${responseStyle.name}",
            instructions.trim().takeIf(String::isNotEmpty),
        )
        return parts.joinToString("\n")
    }
}

internal data class AssistantVersion(
    val id: String,
    val profileId: String,
    val version: Int,
    val name: String,
    val role: AssistantRole,
    val responseStyle: ResponseStyle,
    val instructions: String,
    val allowedDocumentIds: List<String>,
    val createdAtMillis: Long,
)

internal enum class ChatSender { USER, ASSISTANT }

internal data class ChatConversation(
    val conversationId: String,
    val title: String,
    val assistantProfileId: String?,
    val assistantVersion: Int?,
    val updatedAtMillis: Long,
)

internal data class ChatMessage(
    val messageId: String,
    val conversationId: String,
    val sender: ChatSender,
    val content: String,
    val citations: List<Citation>,
    val createdAtMillis: Long,
)

internal enum class ProgressPeriod(val days: Int?) {
    WEEK(7),
    MONTH(30),
    ALL(null),
}

internal enum class ProgressRecommendation {
    START_LEARNING,
    REVIEW_FLASHCARDS,
    PRACTICE_QUIZ,
    COMPLETE_PLANNED_TASKS,
    USE_AI_TUTOR,
    KEEP_STREAK,
}

internal data class TopicProgress(
    val topic: String,
    val count: Int,
)

internal data class ProgressSummary(
    val flashcardsReviewed: Int,
    val quizzesSubmitted: Int,
    val tasksCompleted: Int,
    val problemsSolved: Int,
    val tutorChats: Int,
    val totalEvents: Int,
    val streakDays: Int,
    val goalTarget: Int,
    val goalCompleted: Int,
    val goalPercent: Int,
    val topics: List<TopicProgress>,
    val recommendation: ProgressRecommendation,
)

internal fun assistantScopeKey(session: StudySession): String =
    "${session.userId.length}:${session.userId}${session.workspaceId}"

internal object AssistantJsonCodec {
    fun encodeStrings(items: List<String>): String = JSONArray(items).toString()

    fun decodeStrings(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { array.getString(it) }
    }

    fun encodeCitations(citations: List<Citation>): String = JSONArray().apply {
        citations.forEach { citation ->
            put(
                JSONObject()
                    .put("documentId", citation.documentId)
                    .put("documentVersion", citation.documentVersion)
                    .put("pageNumber", citation.pageNumber)
                    .put("chunkId", citation.chunkId)
                    .put("excerpt", citation.excerpt)
            )
        }
    }.toString()

    fun decodeCitations(raw: String): List<Citation> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            Citation(
                documentId = obj.getString("documentId"),
                documentVersion = obj.getInt("documentVersion"),
                pageNumber = obj.getInt("pageNumber"),
                chunkId = obj.getString("chunkId"),
                excerpt = obj.getString("excerpt"),
            )
        }
    }
}
