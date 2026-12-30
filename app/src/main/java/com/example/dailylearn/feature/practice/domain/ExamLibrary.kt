package com.example.dailylearn.feature.practice.domain

import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession

internal class ExamRetry(val status: Int, val waitMillis: Long) : Exception()

internal interface ExamLibrary {
    val canGenerate: Boolean
    suspend fun generate(session: StudySession, request: ExamRequest): Exam
    suspend fun saved(session: StudySession): List<Exam>
    suspend fun save(session: StudySession, exam: Exam)
    suspend fun remove(session: StudySession, exam: Exam)
}

internal val questionCounts = 1..10

internal data class ExamRequest(
    val requestId: String,
    val questionCount: Int,
    val language: String,
    val topic: String = "",
    val document: DocumentMetadata? = null,
) {
    val title: String get() = document?.fileName ?: topic.trim()

    fun isValid(session: StudySession): Boolean =
        requestId.isExamId() && session.workspaceId.isExamId() && session.userId.isNotBlank() &&
            questionCount in questionCounts && language in setOf("vi", "en") &&
            if (document == null) topic.isNotBlank() else topic.isBlank() && document.canGenerateExam(session)

    /** F-KT01 rejects the entire response if any question fails C2a validation. */
    fun accepts(exam: Exam): Boolean =
        exam.ai && exam.id.isExamId() && exam.version > 0 && exam.questions.size == questionCount &&
            exam.questions.distinctBy { it.id }.size == questionCount && exam.questions.all { question ->
                val options = question.options
                question.id.isExamId() && question.prompt.isNotBlank() && question.explanation.isNotBlank() &&
                    options.size == 4 && options.all { it.id.isExamId() && it.text.isNotBlank() } &&
                    options.distinctBy { it.id }.size == options.size &&
                    options.distinctBy { it.text.trim().lowercase() }.size == options.size &&
                    options.any { it.id == question.correctOptionId } &&
                    (question.citations.isEmpty() == (document == null)) &&
                    question.citations.all { source ->
                        document != null && source.documentId == document.documentId &&
                            source.documentVersion == document.documentVersion &&
                            source.pageNumber in 1..document.pageCount && source.chunkId.isExamId() &&
                            source.excerpt.isNotBlank()
                    }
            }
}

internal fun DocumentMetadata.canGenerateExam(session: StudySession): Boolean =
    workspaceId == session.workspaceId && documentId.isExamId() && documentVersion > 0 &&
        mimeType == "application/pdf" && indexStatus == IndexStatus.READY

private fun String.isExamId() = isNotBlank() && length <= 128 && none { it == '/' || it < ' ' }
