package com.example.dailylearn.feature.practice.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AttemptTest {
    private val first = ExamQuestion(
        "1", "Question", listOf(Choice("b", "Two"), Choice("a", "One")), "a",
    )
    private val exam = Exam("exam", 1, "Sample", listOf(first, first.copy(id = "2"), first.copy(id = "3")))
    private val attempt = Attempt("session", exam, startedAtMillis = 10, remainingMillis = 1_000)

    @Test
    fun gradesByOptionIdAndKeepsBlankSeparate() {
        val played = attempt.answer("a").copy(index = 1).answer("b")
        assertEquals(1, played.correct)
        assertEquals(listOf("2"), played.wrong.map { it.id })
        assertEquals(1, played.blank)
        assertEquals(2, played.answer(null).blank)
        assertEquals(33, played.percent)
    }

    @Test
    fun notebookIgnoresDraftsAndDeckQuizzes() {
        val draft = attempt.answer("b")
        assertEquals(emptyList<ExamQuestion>(), draft.mistakes)
        val result = draft.submit(20, "UTC")
        assertEquals(listOf(first), result.mistakes)
        assertEquals(emptyList<ExamQuestion>(), result.copy(exam = exam.copy(deckId = "deck")).mistakes)
        val retry = result.retryExam(first)
        assertEquals(listOf(first), retry.questions)
        assertEquals(exam.version, retry.version)
    }

    @Test
    fun chargesOnlyActiveTimeAndSubmitsOnce() {
        val played = attempt.toggleFlag().elapse(750, 760, "UTC")
        assertEquals(setOf("1"), played.flags)
        assertEquals(250L, played.remainingMillis)
        assertNull(played.submittedAtMillis)
        val result = played.elapse(300, 40_000, "Asia/Ho_Chi_Minh")
        assertEquals(0L, result.remainingMillis)
        assertEquals(40_000L, result.submittedAtMillis)
        assertEquals("Asia/Ho_Chi_Minh", result.timeZoneId)
        assertSame(result, result.submit(50_000, "UTC"))
        assertSame(result, result.answer("a"))
        assertSame(result, result.toggleFlag())
        val untimed = attempt.copy(remainingMillis = null)
        assertSame(untimed, untimed.elapse(999999, 40_000, "UTC"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownOption() {
        attempt.answer("unknown")
    }
}
