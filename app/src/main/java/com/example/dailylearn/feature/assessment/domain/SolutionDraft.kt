package com.example.dailylearn.feature.assessment.domain

import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin

internal sealed interface SolutionDraft {
    data class Flashcard(val question: String, val answer: String) : SolutionDraft {
        fun toBatch(batchId: String, createdAtMillis: Long) = FlashcardDraftBatch(
            batchId, FlashcardDraftOrigin.SOLUTION, createdAtMillis,
            listOf(FlashcardDraft(batchId, question, answer, emptyList())),
        )
    }

    data class Community(val body: String) : SolutionDraft {
        fun toPayload(draftId: String, createdAtMillis: Long) = CommunityDraft(
            draftId, CommunityDraft.Origin.SOLUTION, CommunityDraft.PostType.SOLUTION, body, createdAtMillis,
        )
    }
}

internal object CreateSolutionDraft {
    private val privateLocation = Regex(
        """(?i)(?:gs://|file://|content://|https?://(?:firebasestorage\.googleapis\.com|storage\.googleapis\.com)/|users/[^/\s]+/workspaces/[^/\s]+/|[a-z]:\\|/(?:data/(?:user|data)|storage/emulated)/)""",
    )

    fun flashcard(question: String, solution: String, selection: IntRange): SolutionDraft.Flashcard? =
        selectedText(solution, selection)?.let { SolutionDraft.Flashcard(question.trim(), it) }

    fun community(solution: String, selection: IntRange): SolutionDraft.Community? =
        selectedText(solution, selection)?.takeUnless(privateLocation::containsMatchIn)?.let { SolutionDraft.Community(it) }

    private fun selectedText(solution: String, selection: IntRange): String? =
        if (selection.isEmpty() || selection.first < 0 || selection.last >= solution.length) null
        else solution.substring(selection).trim().takeIf { it.isNotBlank() }
}
