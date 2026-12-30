package com.example.dailylearn.feature.practice.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.practice.domain.ExamRequest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExamLibraryTest {
    private val owner = StudySession("owner", "", "ws-1", "")
    private val request = ExamRequest(
        "b3a1c0de-0000-4000-8000-000000000001", 1, "vi",
        document = DocumentMetadata(
            "calculus-derivatives", "ws-1", 1, "calculus.pdf", "application/pdf", "", 2,
            UploadStatus.UPLOADED, IndexStatus.READY,
        ),
    )

    private fun example() = InstrumentationRegistry.getInstrumentation().context.assets
        .open("quiz.example.json").bufferedReader().use { JSONObject(it.readText()) }

    @Test
    fun parsesContractExampleAndKeepsSourcesAndChoiceIds() {
        val json = request.toJson(owner)
        assertEquals("DOCUMENT", json.getString("sourceType"))
        assertEquals(owner.workspaceId, json.getString("workspaceId"))
        assertFalse(json.has("topic"))
        assertFalse(json.has("userId"))
        val topic = request.copy(document = null, topic = "Math").toJson(owner)
        assertEquals("TOPIC", topic.getString("sourceType"))
        assertFalse(topic.has("documentId"))
        val exam = request.parse(example())
        assertEquals("quiz-001", exam.id)
        assertEquals("opt-2", exam.questions.single().correctOptionId)
        assertEquals(2, exam.questions.single().citations.single().pageNumber)
        assertEquals(exam, ExamJson.decode(ExamJson.encode(exam)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsResponseFromAnotherRequest() {
        request.copy(requestId = "other").parse(example())
    }

    @Test
    fun localOnlyModeDoesNotRequestAnIdToken() = runBlocking {
        val generation = ExamGeneration(null) { error("unexpected token request") }
        try {
            generation.generate(owner, request)
            fail("offline")
        } catch (error: StudyDataException) {
            assertEquals(ErrorCode.UNAVAILABLE, error.code)
        }
    }

    @Test
    fun scopesSavedVersionsAndDeletesToTheActiveWorkspace() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, ExamLibraryDatabase::class.java).build()
        try {
            val library = LocalExamLibrary(database.exams(), ExamGeneration(null) { error("offline") })
            val exam = request.parse(example())
            val other = owner.copy(workspaceId = "other")
            library.save(owner, exam)
            library.save(owner, exam)
            assertEquals(listOf(exam), library.saved(owner))
            assertTrue(library.saved(other).isEmpty())
            assertTrue(library.saved(owner.copy(userId = "other")).isEmpty())
            library.save(other, exam)
            library.save(owner, exam.copy(version = 2))
            library.remove(owner, exam)
            assertEquals(listOf(exam.copy(version = 2)), library.saved(owner))
            assertEquals(listOf(exam), library.saved(other))
        } finally {
            database.close()
        }
    }
}
