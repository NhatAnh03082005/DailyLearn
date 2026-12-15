package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.assistant.AssistantDatabase
import com.example.dailylearn.feature.assistant.AssistantJsonCodec
import com.example.dailylearn.feature.assistant.AssistantLearningEventRepository
import com.example.dailylearn.feature.assistant.AssistantRole
import com.example.dailylearn.feature.assistant.ChatConversationEntity
import com.example.dailylearn.feature.assistant.ChatMessageEntity
import com.example.dailylearn.feature.assistant.ChatSender
import com.example.dailylearn.feature.assistant.ResponseStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class AssistantDatabaseTest {
    @Test
    fun profilesHistoryAndLearningEventsPersistScopedAndDeduplicated() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "assistant-test-${UUID.randomUUID()}.db"
        fun openDb() = Room.databaseBuilder(context, AssistantDatabase::class.java, dbName).build()

        val mathSession = StudySession("student-a", "Student A", "math", "Math")
        val otherUser = StudySession("student-b", "Student B", "math", "Math")
        val otherWorkspace = StudySession("student-a", "Student A", "physics", "Physics")

        var db = openDb()
        try {
            val savedV1 = db.profiles().saveProfile(
                profileId = "prof-1",
                userId = mathSession.userId,
                workspaceId = mathSession.workspaceId,
                name = "Gia sư Toán",
                role = AssistantRole.TUTOR,
                responseStyle = ResponseStyle.STEP_BY_STEP,
                instructions = "Giải thích rõ từng bước.",
                allowedDocumentIds = listOf("doc-1"),
                activate = true,
                nowMillis = 1_000L,
            )
            assertEquals(1, savedV1.currentVersion)

            val savedV2 = db.profiles().saveProfile(
                profileId = "prof-1",
                userId = mathSession.userId,
                workspaceId = mathSession.workspaceId,
                name = "Gia sư Toán",
                role = AssistantRole.EXAM_COACH,
                responseStyle = ResponseStyle.CONCISE,
                instructions = "Tóm tắt công thức trọng tâm.",
                allowedDocumentIds = listOf("doc-1"),
                activate = true,
                nowMillis = 2_000L,
            )
            assertEquals(2, savedV2.currentVersion)

            val citation = Citation("doc-1", 1, 2, "chunk-2", "Power rule")
            db.chatHistory().recordTurn(
                conversation = ChatConversationEntity(
                    conversationId = "conv-1",
                    userId = mathSession.userId,
                    workspaceId = mathSession.workspaceId,
                    title = "Đạo hàm",
                    assistantProfileId = "prof-1",
                    assistantVersion = 2,
                    updatedAtMillis = 3_000L,
                ),
                userMessage = ChatMessageEntity(
                    messageId = "m1",
                    conversationId = "conv-1",
                    userId = mathSession.userId,
                    workspaceId = mathSession.workspaceId,
                    sender = ChatSender.USER.name,
                    content = "Đạo hàm là gì?",
                    citationsJson = "[]",
                    createdAtMillis = 3_000L,
                ),
                assistantMessage = ChatMessageEntity(
                    messageId = "m2",
                    conversationId = "conv-1",
                    userId = mathSession.userId,
                    workspaceId = mathSession.workspaceId,
                    sender = ChatSender.ASSISTANT.name,
                    content = "Đo tốc độ thay đổi.",
                    citationsJson = AssistantJsonCodec.encodeCitations(listOf(citation)),
                    createdAtMillis = 3_001L,
                ),
            )

            val eventsRepo = AssistantLearningEventRepository(db.learningEvents())
            val event = LearningEvent("evt-dup-1", mathSession.workspaceId, "F18", "2026-12-13T09:00:00Z", "Đạo hàm")
            eventsRepo.record(mathSession.userId, event)
            eventsRepo.record(mathSession.userId, event)
            db.close()

            db = openDb()
            val profiles = db.profiles().observeProfiles(mathSession.userId, mathSession.workspaceId).first()
            assertEquals(1, profiles.size)
            assertEquals(AssistantRole.EXAM_COACH, profiles.single().role)

            val versions = db.profiles().observeVersions("prof-1", mathSession.userId, mathSession.workspaceId).first()
            assertEquals(listOf(2, 1), versions.map { it.version })

            val messages = db.chatHistory().observeMessages("conv-1", mathSession.userId, mathSession.workspaceId).first()
            assertEquals(2, messages.size)
            assertEquals(listOf(citation), messages[1].citations)

            val reloadedRepo = AssistantLearningEventRepository(db.learningEvents())
            val events = reloadedRepo.observeCombined(mathSession).first()
            assertEquals(1, events.size)
            assertTrue(reloadedRepo.observeCombined(otherUser).first().isEmpty())
            assertTrue(reloadedRepo.observeCombined(otherWorkspace).first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
