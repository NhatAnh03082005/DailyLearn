package com.example.dailylearn.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionDraftTest {
    private val draft = QuestionDraft(" Derivative of x²? ", " Calculus ", listOf("x", " 2x ", "x²", "2"), 1)

    @Test
    fun validQuestionIsNormalized() {
        assertTrue(draft.isValid())
        assertEquals("Calculus", draft.normalized().topic)
        assertEquals("2x", draft.normalized().options[1])
    }

    @Test
    fun rejectsBlankFieldsDuplicateOptionsAndInvalidAnswer() {
        listOf(
            draft.copy(text = " "),
            draft.copy(topic = ""),
            draft.copy(options = listOf("x", "X ", "x²", "2")),
            draft.copy(options = listOf("x", " ", "x²", "2")),
            draft.copy(correctOption = null),
            draft.copy(correctOption = 4),
        ).forEach { assertFalse(it.isValid()) }
    }
}
