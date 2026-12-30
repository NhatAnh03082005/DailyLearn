package com.example.dailylearn.feature.practice.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.Choice
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamQuestion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttemptDatabaseTest {
    @Test
    fun resumeScopedSnapshotAndDeliverOnlyOnce() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AttemptDatabase::class.java).build()
        try {
            val store = RoomAttemptStore(database.attempts())
            val owner = StudySession("user", "Test", "workspace", "Study")
            val other = owner.copy(workspaceId = "other")
            val options = listOf(Choice("a", "1"), Choice("b", "2"))
            val question = ExamQuestion("q", "1 + 1", options, "b", cardId = "card")
            val exam = Exam("quiz", 1, "Original", listOf(question), deckId = "deck")
            val empty = Attempt("id", exam, 100, 4_000)
            val draft = empty.answer("a").toggleFlag().elapse(1_000, 1_100, "UTC")
            store.save(owner, empty)
            store.save(owner, draft)
            assertEquals(draft, store.history(owner).single())
            assertTrue(store.history(other).isEmpty())
            assertTrue(store.history(owner.copy(userId = "another")).isEmpty())
            assertTrue(store.pending(owner).first().isEmpty())

            val result = draft.submit(1_200, "Asia/Ho_Chi_Minh")
            store.save(owner, result)
            store.save(owner, empty.copy(exam = exam.copy(title = "Changed")))
            assertEquals(result, store.history(owner).single())
            store.acknowledge(other, result.id)
            assertEquals(listOf(result), store.pending(owner).first())
            store.acknowledge(owner, result.id)
            store.save(owner, result)
            store.save(owner, empty.copy(id = "blank").submit(1_300, "UTC"))
            assertTrue(store.pending(owner).first().isEmpty())
        } finally {
            database.close()
        }
    }
}
