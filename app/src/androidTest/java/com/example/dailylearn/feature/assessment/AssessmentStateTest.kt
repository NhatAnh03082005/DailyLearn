package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentStateTest {
    private val owner = StudySession("student", "", "math", "")
    private val question = Question("power", 1, QuestionDraft("Derivative of x²?", "Calculus", listOf("x", "2x", "x²", "2"), 1))

    @Test
    fun solverCancelsObsoleteRequestGuardsDuplicateAndRetriesEvent() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val published = mutableListOf<LearningEvent>()
        var calls = 0
        val solver = withContext(Dispatchers.Main) {
            SolveViewModel(
                SolveRequest(owner.workspaceId, emptyList(), "Old question"),
                solve = {
                    calls++
                    when (it.question) {
                        "Old question" -> try {
                            started.complete(Unit)
                            awaitCancellation()
                        } finally {
                            cancelled.complete(Unit)
                        }
                        "offline" -> throw StudyDataException(ErrorCode.OFFLINE)
                        else -> Solution(listOf("Add"), "4", emptyList())
                    }
                },
                eventSink = { uid, event ->
                    assertEquals(owner.userId, uid)
                    published += event
                    if (published.size == 1) throw IllegalStateException("Test retry")
                },
                userId = owner.userId,
            ).also {
                it.submit()
                it.submit()
            }
        }
        withTimeout(5_000) { started.await() }
        withContext(Dispatchers.Main) { solver.edit("offline") }
        withTimeout(5_000) { cancelled.await() }
        assertNull(solver.state.value.solution)
        withContext(Dispatchers.Main) { solver.submit() }
        withTimeout(5_000) { solver.state.first { it.error == ErrorCode.OFFLINE } }
        withContext(Dispatchers.Main) {
            solver.edit("2 + 2?")
            solver.submit()
        }
        val solved = withTimeout(5_000) { solver.state.first { it.solution != null } }
        assertEquals("4", solved.solution?.answer)
        assertTrue(solved.eventPending)
        withContext(Dispatchers.Main) {
            solver.retryEvent()
            solver.submit()
            assertEquals(3, calls)
            assertEquals(2, published.size)
            assertEquals(published.first(), published.last())
        }
        withTimeout(5_000) { solver.state.first { !it.eventPending } }
        Unit
    }


    @Test
    fun questionBankRetriesLoadAndKeepsDraftAfterFailedSave() = runBlocking {
        var loads = 0
        var saves = 0
        val bank = object : QuestionBankRepository {
            override suspend fun questions(): List<Question> {
                if (++loads == 1) throw IllegalStateException("Test load failure")
                return emptyList()
            }

            override suspend fun save(draft: QuestionDraft, editing: Question?): Question {
                if (++saves == 1) throw IllegalStateException("Test save failure")
                return question.copy(draft = draft)
            }
        }
        val model = withContext(Dispatchers.Main) { QuestionBankViewModel(bank) }
        withTimeout(5_000) { model.state.first { it.error == QuestionBankError.LOAD } }
        withContext(Dispatchers.Main) { model.load() }
        val empty = withTimeout(5_000) { model.state.first { !it.busy && it.error == null } }
        assertTrue(empty.questions.isEmpty())
        withContext(Dispatchers.Main) {
            model.edit()
            model.change { question.draft }
            model.save()
        }
        val failed = withTimeout(5_000) { model.state.first { it.error == QuestionBankError.SAVE } }
        assertEquals(question.draft, failed.draft)
        withContext(Dispatchers.Main) { model.save() }
        val saved = withTimeout(5_000) { model.state.first { it.questions.isNotEmpty() } }
        assertEquals(listOf(question), saved.questions)
        assertNull(saved.draft)
    }

    @Test
    fun quizSaveFailureKeepsAnswersAndEventRetryUsesSameId() = runBlocking {
        var saves = 0
        val events = mutableListOf<LearningEvent>()
        val data = object : QuizRepository {
            override suspend fun attempts() = emptyList<QuizAttempt>()
            override suspend fun submit(draft: QuizDraft): QuizAttempt {
                saves++
                if (saves == 1) throw IllegalStateException("Test failure")
                return QuizAttempt(draft, 123L)
            }

            override suspend fun markEventDelivered(attemptId: String): QuizAttempt {
                val draft = QuizDraft(attemptId, listOf(question), listOf(1), sample = true)
                return QuizAttempt(draft, 123L, eventDelivered = true)
            }
        }
        val bank = object : QuestionBankRepository {
            override suspend fun questions() = emptyList<Question>()
            override suspend fun save(draft: QuestionDraft, editing: Question?): Question = error("Unexpected save")
        }
        val quiz = withContext(Dispatchers.Main) {
            QuizViewModel(bank, data, owner, listOf(question)) { _, event ->
                events += event
                if (events.size == 1) throw IllegalStateException("Test retry")
            }
        }
        withTimeout(5_000) { quiz.state.first { !it.loading && it.readyQuestions.isNotEmpty() } }
        withContext(Dispatchers.Main) {
            quiz.start()
            quiz.choose(1)
            quiz.submit()
        }
        val failed = withTimeout(5_000) { quiz.state.first { it.error == QuizError.SUBMIT } }
        assertEquals(listOf(1), failed.draft?.answers)
        withContext(Dispatchers.Main) {
            quiz.submit()
            quiz.submit()
        }
        val saved = withTimeout(5_000) { quiz.state.first { it.error == QuizError.EVENT } }.result
        assertEquals(QuizScore(1, 1), saved?.score)
        assertFalse(checkNotNull(saved).eventDelivered)
        withContext(Dispatchers.Main) {
            quiz.retryEvent()
            assertEquals(2, saves)
            assertEquals(2, events.size)
            assertEquals(events.first(), events.last())
        }
        withTimeout(5_000) { quiz.state.first { it.result?.eventDelivered == true } }
        Unit
    }

    @Test
    fun secondSavedQuizIsPublishedWhileFirstEventIsPending() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val attempts = mutableMapOf<String, QuizAttempt>()
        val published = mutableListOf<String>()
        val history = object : QuizRepository {
            override suspend fun attempts() = attempts.values.toList()
            override suspend fun submit(draft: QuizDraft) =
                QuizAttempt(draft, attempts.size.toLong()).also { attempts[draft.id] = it }

            override suspend fun markEventDelivered(attemptId: String): QuizAttempt =
                checkNotNull(attempts[attemptId]).copy(eventDelivered = true).also { attempts[attemptId] = it }
        }
        val bank = object : QuestionBankRepository {
            override suspend fun questions() = emptyList<Question>()
            override suspend fun save(draft: QuestionDraft, editing: Question?): Question = error("Unexpected save")
        }
        val quiz = withContext(Dispatchers.Main) {
            QuizViewModel(bank, history, owner, listOf(question)) { _, event ->
                published += event.eventId
                if (published.size == 1) {
                    started.complete(Unit)
                    release.await()
                }
            }.also {
                it.start()
                it.submit()
            }
        }
        withTimeout(5_000) { started.await() }
        withContext(Dispatchers.Main) {
            quiz.start()
            quiz.submit()
            quiz.retryEvent()
        }
        release.complete(Unit)
        val state = withTimeout(5_000) {
            quiz.state.first { it.history.size == 2 && it.history.all(QuizAttempt::eventDelivered) }
        }
        assertEquals(state.history.map(QuizAttempt::eventId).reversed(), published)
    }
}
