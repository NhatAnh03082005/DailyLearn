package com.example.dailylearn.feature.assessment

import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SolveOutboxTest {
    @Test
    fun reopensPendingSolveEventWithSameIdAndAcknowledgesIt() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "solve-outbox-test").toFile()
        val owner = StudySession("student", "", "math", "")
        fun outbox(session: StudySession = owner) =
            SolveEventOutbox(AssessmentStorage(directory, session, seminarMode = false))
        val failed = CompletableDeferred<LearningEvent>()
        val delivered = CompletableDeferred<LearningEvent>()
        try {
            val request = SolveRequest(owner.workspaceId, emptyList(), "2 + 2?")
            withContext(Dispatchers.Main) {
                val model = SolveViewModel(
                    request, { Solution(listOf("Add"), "4", emptyList()) },
                    { _, event ->
                        failed.complete(event)
                        error("Test delivery failure")
                    },
                    owner.userId, outbox(),
                )
                model.submit()
            }
            val event = withTimeout(5_000) { failed.await() }
            assertEquals(listOf(event), outbox().pending())
            assertTrue(outbox(owner.copy(workspaceId = "private")).pending().isEmpty())
            val reopened = withContext(Dispatchers.Main) {
                SolveViewModel(request, { error("No new solve expected") }, { _, value ->
                    delivered.complete(value)
                }, owner.userId, outbox())
            }
            assertEquals(event, withTimeout(5_000) { delivered.await() })
            // Wait until both publication and removal are complete.
            withTimeout(5_000) {
                while (outbox().pending().isNotEmpty()) kotlinx.coroutines.delay(10)
                reopened.state.first { !it.eventPending }
            }
            assertTrue(outbox().pending().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }
}
