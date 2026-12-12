package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IntegrationBoundaryTest {
    private val owner = StudySession("student", "", "math", "")
    private val event = learningEvent("attempt", owner.workspaceId, "F18", 100L, "Calculus")

    @Test
    fun authenticationRechecksScopeAfterTokenFetch() {
        var active = owner
        val session = FirebaseAssessmentSession({ active }) {
            active = owner.copy(workspaceId = "other")
            "test-token"
        }
        val error = assertThrows(StudyDataException::class.java) { runBlocking { session.authenticate(owner) } }
        assertEquals(ErrorCode.FORBIDDEN, error.code)
    }

    @Test
    fun learningEventAdapterUsesExistingPayloadAndGuardsAccount() = runBlocking {
        var active = owner
        val session = FirebaseAssessmentSession({ active }) { uid ->
            assertEquals(owner.userId, uid)
            "test-token"
        }
        val sent = mutableListOf<Pair<String, LearningEvent>>()
        val sink = AuthenticatedLearningEventSink(owner, session) { token, value -> sent += token to value }
        sink.publish(owner.userId, event)
        active = owner.copy(userId = "other")
        val error = runCatching { sink.publish(owner.userId, event) }.exceptionOrNull() as StudyDataException
        assertEquals(ErrorCode.UNAUTHENTICATED, error.code)
        assertEquals(listOf("test-token" to event), sent)
    }

    @Test
    fun citationRequiresCurrentIndexedVersionAndPage() {
        val document = DocumentMetadata("pdf", "math", 2, "sample.pdf", "application/pdf", "path", 2,
            UploadStatus.UPLOADED, IndexStatus.READY)
        val source = Citation("pdf", 2, 2, "chunk", "Power rule")
        assertTrue(matchesSource(source, listOf(document)))
        assertFalse(matchesSource(source.copy(documentVersion = 1), listOf(document)))
        assertFalse(matchesSource(source.copy(pageNumber = 3), listOf(document)))
        assertFalse(matchesSource(source, listOf(document.copy(indexStatus = IndexStatus.PENDING))))
    }
}
