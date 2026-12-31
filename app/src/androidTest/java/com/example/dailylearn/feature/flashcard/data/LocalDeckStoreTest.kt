package com.example.dailylearn.feature.flashcard.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.local.DeckDatabase
import com.example.dailylearn.feature.flashcard.domain.DeckImportRequest
import com.example.dailylearn.feature.flashcard.domain.DeckImportSource
import com.example.dailylearn.feature.flashcard.domain.SharedCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalDeckStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, DeckDatabase::class.java).build()
    private val exporter = FlashcardPdfExporter(context.contentResolver)
    private val store = LocalDeckStore(db, exporter) { 1_000L }
    private val owner = StudySession("user", "Reader", "first", "Study")
    private val other = owner.copy(workspaceId = "second")

    @After
    fun close() = db.close()

    @Test
    fun draftRequiresApprovalAndKeepsSourcesAcrossRetries() = runBlocking {
        // contracts/examples/flashcard-draft-batch.example.json with a second source.
        val citation = Citation("calculus-derivatives", 1, 2, "derivatives-v1-p2-rule",
            "Quy tắc lũy thừa: d/dx(x^n) = n*x^(n-1).")
        val draft = FlashcardDraft("draft-001", "Đạo hàm của x^2 là bao nhiêu?", "2x",
            listOf(citation, citation.copy(pageNumber = 3)))
        val batch = FlashcardDraftBatch("batch-001", FlashcardDraftOrigin.DOCUMENT, 1798329600000, listOf(draft))
        val id = store.saveDeck(owner, null, "Calculus", "Math")
        repeat(2) { assertEquals(batch.batchId, store.submit(owner, batch)) }
        assertEquals(batch, store.get(owner, batch.batchId))
        assertNull(store.get(other, batch.batchId))
        assertNull(store.get(owner.copy(userId = "other"), batch.batchId))
        assertTrue(store.decks(owner).single().cards.isEmpty())
        val reviewed = SharedCard("Edited question", draft.answer)
        repeat(2) { store.approve(owner, id, batch.batchId, draft.draftId, reviewed) }
        store.submit(owner, batch)
        assertTrue(store.pendingDrafts(owner).isEmpty())
        assertEquals(draft.citations, store.decks(owner).single().cards.single().citations)
        assertEquals(listOf(reviewed), store.read(owner, id).cards)
    }

    @Test
    fun currentSourceFollowsEditsAndDeletionWithoutSeedingNewDecks() = runBlocking {
        val deck = store.decks(owner).single()
        val card = deck.cards.first()
        store.saveCard(owner, deck.id, card.id, "Edited", "New answer")
        assertEquals("Edited", store.card(owner, deck.id, card.id)?.question)
        assertNull(store.card(other, deck.id, card.id))
        store.remove(owner, deck.id)
        assertNull(store.card(owner, deck.id, card.id))
        assertTrue(db.dao().decks(owner.userId, owner.workspaceId).isEmpty())
    }

    @Test
    fun chatImportDeduplicatesPerWorkspaceAndCanBeAddedAgainAfterDeletion() = runBlocking {
        val sender = owner.copy(userId = "sender")
        val sourceId = store.saveDeck(sender, null, "Shared deck", "Math")
        repeat(128) { store.saveCard(sender, sourceId, null, "Question $it", "Answer $it") }
        val content = store.read(sender, sourceId)
        val request = DeckImportRequest("chat-message", DeckImportSource.CHAT,
            content.title, content.topic, content.cards)
        val first = store.import(owner, request)
        assertFalse(first.alreadyImported)
        assertEquals(128, first.cardCount)
        assertEquals(first.copy(alreadyImported = true), store.import(owner, request))
        val distinctWorkspace = store.import(other, request)
        assertFalse(distinctWorkspace.alreadyImported)
        assertTrue(distinctWorkspace.deckId != first.deckId)
        val original = store.decks(sender).single()
        val copy = store.decks(owner).single()
        assertEquals(content, store.read(owner, copy.id))
        assertTrue(copy.id != sourceId)
        assertTrue(copy.cards.map { it.id }.intersect(original.cards.map { it.id }.toSet()).isEmpty())
        assertTrue(copy.cards.all { it.dueAtMillis == null && it.streak == 0 && it.citations.isEmpty() })

        store.remove(sender, sourceId)
        assertEquals(content, store.read(owner, first.deckId))
        store.remove(owner, first.deckId)
        val restored = store.import(owner, request)
        assertFalse(restored.alreadyImported)
        assertTrue(restored.deckId != first.deckId)
        assertEquals(content, store.read(owner, restored.deckId))
        assertEquals(content, store.read(other, distinctWorkspace.deckId))
    }

    @Test
    fun importedCopyResumesAndEmitsOnlyWhenFinished() = runBlocking {
        val request = DeckImportRequest("community:shared-001:1", DeckImportSource.COMMUNITY,
            "Đạo hàm cơ bản", "Toán", listOf(SharedCard("Đạo hàm của x^2 là bao nhiêu?", "2x")))
        val result = store.import(owner, request)
        assertFalse(result.alreadyImported)
        assertEquals(result.copy(alreadyImported = true), store.import(owner, request))
        val id = result.deckId
        store.startReview(owner, id)
        val first = requireNotNull(store.decks(owner).single().review)
        store.rate(owner, id, first, ReviewRating.AGAIN)
        assertTrue(store.pendingReviews(owner).first().isEmpty())
        val reopened = LocalDeckStore(db, exporter) { 2_000L }
        val resumed = requireNotNull(reopened.decks(owner).single().review)
        assertEquals(first.sessionId, resumed.sessionId)
        reopened.rate(owner, id, resumed, ReviewRating.GOOD)
        val reviewed = store.decks(owner).single()
        assertNull(reviewed.review)
        val card = reviewed.cards.single()
        store.saveCard(owner, id, card.id, "Edited", card.answer)
        assertEquals(card.copy(question = "Edited"), store.card(owner, id, card.id))
        assertTrue(store.pendingReviews(other).first().isEmpty())
        val event = store.pendingReviews(owner).first().single()
        assertEquals(1, event.ratedCardCount)
        assertEquals(2_000L, event.completedAtMillis)
        store.markDelivered(owner, event.sessionId)
        assertTrue(store.pendingReviews(owner).first().isEmpty())
    }
}
