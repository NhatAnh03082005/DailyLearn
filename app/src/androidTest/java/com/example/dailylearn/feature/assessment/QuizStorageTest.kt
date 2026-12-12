package com.example.dailylearn.feature.assessment

import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class QuizStorageTest {
    @Test
    fun preservesGradedSnapshotOnDuplicateSubmitBankEditAndReload() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "quiz-storage-test").toFile()
        val owner = StudySession("student", "", "math", "")
        fun store(session: StudySession = owner) = AssessmentStorage(directory, session, seminarMode = true)
        fun quizzes(session: StudySession = owner) = LocalQuizRepository(store(session)) { 100L }

        try {
            val bank = LocalQuestionBankRepository(store())
            val question = bank.save(QuestionDraft("Derivative of x²?", "Calculus", listOf("x", "2x", "x²", "2"), 1))
            val draft = QuizDraft("attempt", listOf(question), listOf(1))
            val results = List(2) { async { quizzes().submit(draft) } }.awaitAll()
            val first = results.first()
            assertEquals(listOf(first, first), results)
            bank.save(question.draft.copy(correctOption = 0), question)
            val locked = quizzes().submit(draft.copy(answers = listOf(0)))
            assertEquals(first, locked)
            assertEquals(QuizScore(1, 1), locked.score)
            assertEquals(listOf(first), quizzes().attempts())
            assertEquals(first.eventId, quizzes().attempts().single().eventId)
            assertTrue(quizzes().markEventDelivered("attempt").eventDelivered)
            assertEquals(first.eventId, quizzes().attempts().single().eventId)
            assertTrue(quizzes(owner.copy(workspaceId = "another")).attempts().isEmpty())
            assertTrue(quizzes(owner.copy(userId = "another")).attempts().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }
}
