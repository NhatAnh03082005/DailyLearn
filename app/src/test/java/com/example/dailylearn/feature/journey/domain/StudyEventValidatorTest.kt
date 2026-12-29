package com.example.dailylearn.feature.journey.domain

import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StudyEventValidatorTest {
    private val event = StudyCompletionEvent("e1", "user", "workspace", ActivityType.FLASHCARD_REVIEW,
        "session", "2026-12-31T17:30:00.000Z", "2027-01-01", "Asia/Ho_Chi_Minh", "Calculus", 1)

    @Test fun validatesLocalDateAtMidnight() {
        assertTrue(StudyEventValidator.isValid(event))
        assertFalse(StudyEventValidator.isValid(event.copy(localDate = "2026-12-31")))
        assertFalse(StudyEventValidator.isValid(event.copy(timeZoneId = "invalid")))
    }

    @Test fun rejectsEmptyActivitiesAndInvalidTimestamps() {
        assertFalse(StudyEventValidator.isValid(event.copy(ratedCardCount = 0)))
        assertFalse(StudyEventValidator.isValid(event.copy(activityType = ActivityType.QUIZ_SUBMISSION)))
        assertFalse(StudyEventValidator.isValid(event.copy(completedAt = "2026-02-30T00:00:00.000Z")))
        assertFalse(StudyEventValidator.isValid(event.copy(eventId = "bad\u007fid")))
        assertFalse(StudyEventValidator.isValid(event.copy(answeredQuestionCount = 0)))
    }

    @Test fun acceptsSharedC5Example() {
        val file = listOf(File("contracts/examples/study-completion-event.example.json"),
            File("../contracts/examples/study-completion-event.example.json")).first { it.isFile }
        val json = file.readText(Charsets.UTF_8)
        fun string(name: String) = Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"")
            .find(json)!!.groupValues[1]
        fun number(name: String) = Regex("\"$name\"\\s*:\\s*(\\d+)")
            .find(json)!!.groupValues[1].toInt()
        val example = StudyCompletionEvent(
            eventId = string("eventId"), userId = string("userId"), workspaceId = string("workspaceId"),
            activityType = ActivityType.valueOf(string("activityType")), sessionId = string("sessionId"),
            completedAt = string("completedAt"), localDate = string("localDate"),
            timeZoneId = string("timeZoneId"), topic = string("topic"),
            answeredQuestionCount = number("answeredQuestionCount"),
        )
        assertTrue(StudyEventValidator.isValid(example))
    }
}
