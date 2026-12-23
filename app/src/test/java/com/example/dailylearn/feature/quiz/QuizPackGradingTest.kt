package com.example.dailylearn.feature.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizPackGradingTest {

    private val q1 = ApprovedQuestion(
        questionId = "q1",
        topic = "Quy tắc lũy thừa",
        prompt = "(x²)′ = ?",
        options = listOf(
            QuizOption("a", "x"),
            QuizOption("b", "2x"),
            QuizOption("c", "x²"),
            QuizOption("d", "2"),
        ),
        correctOptionId = "b",
        explanation = "Áp dụng quy tắc lũy thừa.",
    )

    private val q2 = ApprovedQuestion(
        questionId = "q2",
        topic = "Quy tắc lũy thừa",
        prompt = "(x³)′ = ?",
        options = listOf(
            QuizOption("a", "3x²"),
            QuizOption("b", "3x"),
            QuizOption("c", "x²"),
            QuizOption("d", "6x"),
        ),
        correctOptionId = "a",
        explanation = "Đưa số mũ 3 xuống.",
    )

    @Test
    fun gradesStrictlyByStableOptionIdWhenShuffled() {
        val shuffled1 = shuffleQuestionOptions(q1, seed = 42L)
        val shuffled2 = shuffleQuestionOptions(q2, seed = 42L)
        val displayedOrders = mapOf(
            "q1" to shuffled1.map(QuizOption::id),
            "q2" to shuffled2.map(QuizOption::id),
        )
        val result = gradeApprovedQuiz(
            questions = listOf(q1, q2),
            displayedOrders = displayedOrders,
            selectedOptionIds = mapOf("q1" to "b", "q2" to "b"),
        )
        assertEquals(1, result.correctCount)
        assertEquals(2, result.answeredCount)
        assertEquals(50, result.percent)
        assertEquals(listOf("q2"), result.wrongQuestionIds)
        assertTrue(result.qualifiesForStudyDay)
        assertEquals(displayedOrders["q1"], result.records[0].displayedOptionIds)
    }

    @Test
    fun zeroAnsweredSubmissionDoesNotIgniteStudyDay() {
        val result = gradeApprovedQuiz(
            questions = listOf(q1, q2),
            displayedOrders = emptyMap(),
            selectedOptionIds = emptyMap(),
        )
        assertEquals(0, result.correctCount)
        assertEquals(0, result.answeredCount)
        assertEquals(0, result.percent)
        assertEquals(listOf("q1", "q2"), result.wrongQuestionIds)
        assertFalse(result.qualifiesForStudyDay)
    }
}
