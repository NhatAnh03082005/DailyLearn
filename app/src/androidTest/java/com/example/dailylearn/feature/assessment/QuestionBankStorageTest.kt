package com.example.dailylearn.feature.assessment

import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class QuestionBankStorageTest {
    @Test
    fun savesReloadsAndIsolatesByAccountWorkspaceAndMode() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "question-bank-test").toFile()
        val owner = StudySession("student", "", "math", "")
        val first = QuestionDraft("Derivative of x²?", "Calculus", listOf("x", "2x", "x²", "2"), 1)
        fun bank(session: StudySession = owner, seminarMode: Boolean = true) =
            LocalQuestionBankRepository(AssessmentStorage(directory, session, seminarMode))
        try {
            val created = bank().save(first)
            val edited = bank().save(first.copy(topic = "Power rule"), created)
            val stale = runCatching { bank().save(first, created) }
            assertTrue(stale.isFailure)
            assertEquals(created.id, edited.id)
            assertEquals(2, edited.version)
            assertEquals(listOf(edited), bank().questions())
            assertTrue(bank(owner.copy(userId = "another")).questions().isEmpty())
            assertTrue(bank(owner.copy(workspaceId = "another")).questions().isEmpty())
            assertTrue(bank(seminarMode = false).questions().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }
}
