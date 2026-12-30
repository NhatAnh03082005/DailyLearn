package com.example.dailylearn.di

import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.domain.ReviewCompletion
import com.example.dailylearn.feature.journey.domain.StudyEventValidator
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.sampleExam
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeCompletionTest {
    private val owner = StudySession("uid", "", "workspace", "")

    @Test fun completionKeepsLocalDayAndEventIdAcrossReplay() {
        val review = ReviewCompletion("a", 0L, "America/Los_Angeles", "Math", 1)
        val event = review.event(owner)
        assertEquals("1969-12-31", event.localDate)
        assertEquals("1970-01-01T00:00:00.000Z", event.completedAt)
        assertEquals(event.eventId, review.event(owner).eventId)
        assertEquals(1, event.ratedCardCount)
    }

    @Test fun incompleteAndBlankAttemptsNeverLightADay() {
        val attempt = Attempt("id", sampleExam, 0L)
        val answered = attempt.answer(attempt.current.correctOptionId)
        assertNull(answered.event(owner))
        assertNull(attempt.submit(1L, "UTC").event(owner))
        val exam = answered.submit(1L, "UTC")
        assertEquals("EXAM_SUBMISSION", exam.event(owner)?.activityType?.name)
        assertEquals("QUIZ_SUBMISSION", exam.copy(exam = sampleExam.copy(deckId = "deck")).event(owner)?.activityType?.name)
    }

    @Test fun vietnamMidnightCrossesDateAndStaysFrozenAcrossTimezoneChange() {
        val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val vietnamMidnight = requireNotNull(utc.parse("2026-12-27T17:30:00.000Z")).time
        val vietnamNewYear = requireNotNull(utc.parse("2026-12-31T17:30:00.000Z")).time
        val quizAttempt = Attempt("attempt-001", sampleExam.copy(deckId = "deck", title = "Đạo hàm"), 0L)
            .let { it.answer(it.current.correctOptionId) }
            .submit(vietnamMidnight, "Asia/Ho_Chi_Minh")
        val examAttempt = Attempt("exam-001", sampleExam, 0L)
            .let { it.answer(it.current.correctOptionId) }
            .submit(vietnamMidnight, "Asia/Ho_Chi_Minh")
        val review = ReviewCompletion("review-001", vietnamNewYear, "Asia/Ho_Chi_Minh", "Tích phân", 3)

        val quizEvent = requireNotNull(quizAttempt.event(owner))
        val examEvent = requireNotNull(examAttempt.event(owner))
        val reviewEvent = review.event(owner)

        assertEquals("study:QUIZ_SUBMISSION:attempt-001", quizEvent.eventId)
        assertEquals("2026-12-27T17:30:00.000Z", quizEvent.completedAt)
        assertEquals("2026-12-28", quizEvent.localDate)
        assertEquals("Asia/Ho_Chi_Minh", quizEvent.timeZoneId)
        assertEquals("2027-01-01", reviewEvent.localDate)
        assertTrue(StudyEventValidator.isValid(quizEvent))
        assertTrue(StudyEventValidator.isValid(examEvent))
        assertTrue(StudyEventValidator.isValid(reviewEvent))

        val originalZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals(quizEvent, quizAttempt.event(owner))
            assertEquals(reviewEvent, review.event(owner))
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }
}
