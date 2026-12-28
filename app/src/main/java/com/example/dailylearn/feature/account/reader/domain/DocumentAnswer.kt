package com.example.dailylearn.feature.account.reader.domain

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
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

internal interface DocumentAnswerRepository {
    fun answer(question: String, mode: DocumentAnswerMode): Flow<DocumentAnswerEvent>
    suspend fun flashcardDrafts(focus: String): FlashcardDraftBatch
}
