package com.example.dailylearn.feature.assessment.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SolutionDraftTest {
    @Test
    fun communityDraftIncludesOnlyTheUserSelection() {
        val source = "Do not share this line. The derivative is 2x."
        val selected = source.indexOf("The derivative") until source.length
        assertEquals(SolutionDraft.Community("The derivative is 2x."), CreateSolutionDraft.community(source, selected))
        assertNull(CreateSolutionDraft.community(source, 0 until 0))
        assertNull(CreateSolutionDraft.community(source, 0..source.length))
    }

    @Test
    fun privateStorageReferencesAreRejectedForCommunity() {
        val privateReference = "See users/owner/workspaces/math/documents/private."
        assertNull(CreateSolutionDraft.community(privateReference, privateReference.indices))
        assertEquals(SolutionDraft.Flashcard("Differentiate x^2", "2x"),
            CreateSolutionDraft.flashcard("Differentiate x^2", "Answer: 2x", 8..9))
    }
}
