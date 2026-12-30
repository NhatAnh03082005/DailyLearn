package com.example.dailylearn.feature.practice.domain

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamRequestTest {
    private val session = StudySession("user", "", "ws-1", "")
    private val document = DocumentMetadata(
        "calculus-derivatives", "ws-1", 1, "calculus.pdf", "application/pdf", "", 2,
        UploadStatus.UPLOADED, IndexStatus.READY,
    )
    private val request = ExamRequest("request", 1, "vi", document = document)
    private val source = Citation(document.documentId, 1, 2, "chunk", "Rule")
    private val options = listOf("x", "2x", "x^2", "2").mapIndexed { i, value -> Choice("c$i", value) }
    private val question = ExamQuestion("q", "Derivative?", options, "c1", "Power rule", listOf(source))
    private val exam = Exam("exam", 1, "Title", listOf(question), ai = true)

    @Test
    fun enforcesOwnershipSourceAndContractBounds() {
        assertTrue(request.isValid(session))
        assertTrue(ExamRequest("id", 10, "en", "History").isValid(session))
        assertFalse(request.isValid(session.copy(workspaceId = "ws-2")))
        assertFalse(request.copy(document = null).isValid(session))
        assertFalse(request.copy(topic = "ambiguous").isValid(session))
        assertFalse(request.copy(questionCount = 11).isValid(session))
        assertFalse(request.copy(language = "fr").isValid(session))
        assertFalse(request.copy(document = document.copy(indexStatus = IndexStatus.STALE)).isValid(session))
    }

    @Test
    fun rejectsIncompleteDuplicateOrMismatchedAnswersAndSources() {
        assertTrue(request.accepts(exam))
        val pair = request.copy(questionCount = 2)
        assertFalse(pair.accepts(exam))
        assertFalse(pair.accepts(exam.copy(questions = listOf(question, question))))
        listOf(
            question.copy(correctOptionId = "missing"),
            question.copy(options = options.take(3)),
            question.copy(options = options.take(3) + Choice("c3", " X ")),
            question.copy(options = options.take(3) + Choice("c1", "other")),
            question.copy(citations = emptyList()),
            question.copy(citations = listOf(source.copy(pageNumber = 3))),
            question.copy(citations = listOf(source.copy(documentVersion = 2))),
            question.copy(explanation = " "),
        ).forEach { assertFalse(request.accepts(exam.copy(questions = listOf(it)))) }
        val topic = request.copy(document = null, topic = "Math")
        assertFalse(topic.accepts(exam))
        assertTrue(topic.accepts(exam.copy(questions = listOf(question.copy(citations = emptyList())))))
    }
}
