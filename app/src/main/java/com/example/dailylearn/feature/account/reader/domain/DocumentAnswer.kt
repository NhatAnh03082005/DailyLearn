package com.example.dailylearn.feature.account.reader.domain

import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.Flow

internal enum class DocumentAnswerMode(val wireValue: String) { ANSWER("qa"), SUMMARY("summarize") }

internal sealed interface DocumentAnswerEvent {
    data class Delta(val text: String) : DocumentAnswerEvent
    data class Done(
        val citations: List<Citation>,
        val providedPages: List<Int>,
        val citedPages: List<Int>,
        val missingPages: Int,
    ) : DocumentAnswerEvent
}

internal data class DocumentFlashcardDraft(
    val id: String,
    val question: String,
    val answer: String,
    val citations: List<Citation>,
)

internal interface DocumentAnswerRepository {
    fun answer(question: String, mode: DocumentAnswerMode): Flow<DocumentAnswerEvent>
    suspend fun flashcardDrafts(focus: String): List<DocumentFlashcardDraft>
}
