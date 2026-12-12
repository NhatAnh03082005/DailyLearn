package com.example.dailylearn.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Test

class QuizGradeTest {
    private val questions = listOf(
        Question("squared", 1, QuestionDraft("Derivative of x²?", "Calculus", listOf("x", "2x", "x²", "2"), 1)),
        Question("cubed", 1, QuestionDraft("Derivative of x³?", "Calculus", listOf("3x²", "3x", "x³", "x"), 0)),
    )

    @Test
    fun gradesCorrectPartialWrongAndUnanswered() {
        assertGrade(listOf(1, 0), 2, 100)
        assertGrade(listOf(1, 1), 1, 50)
        assertGrade(listOf(0, 1), 0, 0)
        assertGrade(listOf(null, 0), 1, 50)
        assertGrade(listOf(null, null), 0, 0)
    }

    private fun assertGrade(answers: List<Int?>, correct: Int, percent: Int) {
        val score = gradeQuiz(QuizDraft("attempt", questions, answers))
        assertEquals(QuizScore(correct, 2), score)
        assertEquals(percent, score.percent)
    }
}
