package com.example.dailylearn.di

import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.domain.ReviewCompletion
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.sampleExam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
