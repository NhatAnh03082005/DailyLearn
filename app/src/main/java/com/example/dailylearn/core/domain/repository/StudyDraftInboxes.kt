package com.example.dailylearn.core.domain.repository

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession

enum class FlashcardDraftOrigin { DOCUMENT, SOLUTION, WRONG_ANSWER }

data class FlashcardDraft(
    val draftId: String,
    val question: String,
    val answer: String,
    val citations: List<Citation>,
)

data class FlashcardDraftBatch(
    val batchId: String,
    val origin: FlashcardDraftOrigin,
    val createdAtMillis: Long,
    val drafts: List<FlashcardDraft>,
)

/** C2b v1 receiver implemented by Luyện tập. Accept a reviewed batch under the supplied session. */
interface FlashcardDraftInbox {
    suspend fun submit(session: StudySession, batch: FlashcardDraftBatch): String
    suspend fun get(session: StudySession, batchId: String): FlashcardDraftBatch?
}
