package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.quiz.ApprovedQuestion
import com.example.dailylearn.feature.quiz.QuizOption
import com.example.dailylearn.feature.quiz.QuizPackDatabase
import com.example.dailylearn.feature.quiz.QuizPackLoader
import com.example.dailylearn.feature.quiz.QuizPackRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class QuizPackDatabaseTest {
    @Test
    fun loadsBundledPackPreservesHistoryAcrossVersionUpgradeAndTracksMistakes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rawJson = context.assets.open("packs/derivatives-v1.json").bufferedReader().use { it.readText() }
        val bundled = QuizPackLoader.parse(rawJson)
        assertEquals(10, bundled.questions.size)
        assertEquals(1, bundled.version)

        val dbName = "quiz-pack-test-${UUID.randomUUID()}.db"
        fun openDb() = Room.databaseBuilder(context, QuizPackDatabase::class.java, dbName).build()

        val userA = StudySession("user-a", "User A", "ws-math", "Math")
        val userB = StudySession("user-b", "User B", "ws-math", "Math")

        var db = openDb()
        try {
            val repo = QuizPackRepository(db.quizPacks())
            repo.ensureBundledPackImported(userA, rawJson, nowMillis = 1_000L)

            val firstTwo = bundled.questions.take(2)
            // Answer q01 right (a), q02 wrong (a instead of b).
            val attempt1 = repo.submitAttempt(
                session = userA,
                packId = bundled.packId,
                packVersion = bundled.version,
                topicFilter = null,
                questions = firstTwo,
                displayedOrders = firstTwo.associate { it.questionId to it.options.map(QuizOption::id).reversed() },
                selectedOptionIds = mapOf(firstTwo[0].questionId to "a", firstTwo[1].questionId to "a"),
                attemptId = "att-1",
                nowMillis = 2_000L,
            )
            assertEquals(1, attempt1.correctCount)
            assertEquals(2, attempt1.answeredCount)

            // Upgrade pack to v2 with a modified question prompt.
            val v2Pack = bundled.copy(
                version = 2,
                questions = listOf(
                    ApprovedQuestion(
                        questionId = "deriv-q01",
                        topic = "Định nghĩa mới",
                        prompt = "Updated v2 prompt",
                        options = listOf(QuizOption("x", "Yes"), QuizOption("y", "No")),
                        correctOptionId = "x",
                        explanation = "Updated explanation",
                    )
                ),
            )
            repo.importPack(userA, v2Pack, nowMillis = 3_000L)

            // Retry the missed question q02 correctly to resolve it.
            repo.submitAttempt(
                session = userA,
                packId = bundled.packId,
                packVersion = 1,
                topicFilter = "retry",
                questions = listOf(firstTwo[1]),
                displayedOrders = emptyMap(),
                selectedOptionIds = mapOf(firstTwo[1].questionId to "b"),
                attemptId = "att-2",
                nowMillis = 4_000L,
            )
            db.close()

            db = openDb()
            val reloaded = QuizPackRepository(db.quizPacks())
            assertEquals(2, reloaded.observePacks(userA).first().single().version)

            val attempts = reloaded.observeAttempts(userA).first()
            val savedV1 = attempts.first { it.attemptId == "att-1" }
            assertEquals(1, savedV1.packVersion)
            assertEquals(firstTwo[0].prompt, savedV1.questions[0].prompt)

            val mistakes = reloaded.observeMistakes(userA).first()
            assertEquals(1, mistakes.size)
            assertTrue(mistakes.single().resolved)
            assertEquals(1, mistakes.single().wrongCount)
            assertEquals("a", mistakes.single().lastSelectedOptionId)

            // User B sees none of User A's packs/attempts/mistakes.
            assertTrue(reloaded.observePacks(userB).first().isEmpty())
            assertTrue(reloaded.observeAttempts(userB).first().isEmpty())
            assertTrue(reloaded.observeMistakes(userB).first().isEmpty())

            // Zero-answered submission does not qualify for study day.
            val emptyAttempt = reloaded.submitAttempt(
                session = userA,
                packId = bundled.packId,
                packVersion = 2,
                topicFilter = null,
                questions = v2Pack.questions,
                displayedOrders = emptyMap(),
                selectedOptionIds = emptyMap(),
                attemptId = "att-zero",
                nowMillis = 5_000L,
            )
            assertFalse(emptyAttempt.qualifiesForStudyDay)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
