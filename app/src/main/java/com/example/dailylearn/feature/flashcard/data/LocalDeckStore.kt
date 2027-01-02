package com.example.dailylearn.feature.flashcard.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.local.CompletionRow
import com.example.dailylearn.feature.flashcard.data.local.DeckDatabase
import com.example.dailylearn.feature.flashcard.data.local.DeckRow
import com.example.dailylearn.feature.flashcard.data.local.DraftRow
import com.example.dailylearn.feature.flashcard.domain.Deck
import com.example.dailylearn.feature.flashcard.domain.DeckContent
import com.example.dailylearn.feature.flashcard.domain.DeckImportRequest
import com.example.dailylearn.feature.flashcard.domain.DeckImportResult
import com.example.dailylearn.feature.flashcard.domain.DeckStore
import com.example.dailylearn.feature.flashcard.domain.Review
import com.example.dailylearn.feature.flashcard.domain.ReviewCompletion
import com.example.dailylearn.feature.flashcard.domain.SharedCard
import com.example.dailylearn.feature.flashcard.domain.StudyCard
import com.example.dailylearn.feature.flashcard.domain.reviewIds
import java.io.File
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Fixed IDs let two devices recognize the same sample when they sync (F-TK04). */
internal fun sampleDeck() = Deck("sample-times-7", "7 × 1 … 10", "×",
    (1..10).map { StudyCard("sample-times-7-$it", "7 × $it", (7 * it).toString()) })

private var sharedDatabase: DeckDatabase? = null
private var sharedStore: DeckStore? = null

@Synchronized
internal fun deckDatabase(context: Context): DeckDatabase = sharedDatabase ?: Room.databaseBuilder(
    context.applicationContext, DeckDatabase::class.java, File(context.noBackupFilesDir, "study-decks.db").absolutePath,
).build().also { sharedDatabase = it }

@Synchronized
internal fun deckStore(context: Context): DeckStore = sharedStore ?: LocalDeckStore(
    deckDatabase(context),
    FlashcardPdfExporter(context.applicationContext.contentResolver),
).also { sharedStore = it }

private fun newId() = UUID.randomUUID().toString()
private fun missing(): Nothing = throw StudyDataException(ErrorCode.NOT_FOUND)
private fun conflict(): Nothing = throw StudyDataException(ErrorCode.CONFLICT)
private fun String.validId() = isNotBlank() && length <= 128 && none { it == '/' || it < ' ' }

internal class LocalDeckStore(
    private val db: DeckDatabase,
    private val pdf: FlashcardPdfExporter,
    private val now: () -> Long = System::currentTimeMillis,
) : DeckStore {
    private val dao = db.dao()

    private suspend fun <T> StudySession.transaction(block: suspend StudySession.() -> T): T =
        withContext(Dispatchers.IO) {
            try {
                require(userId.isNotBlank() && workspaceId.isNotBlank())
                db.withTransaction { block(this@transaction) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                throw failure
            } catch (_: IllegalArgumentException) {
                throw StudyDataException(ErrorCode.INVALID_INPUT)
            } catch (_: Exception) {
                throw StudyDataException(ErrorCode.UNAVAILABLE)
            }
        }

    private suspend fun StudySession.row(id: String) = dao.deck(userId, workspaceId, id) ?: missing()

    override suspend fun card(session: StudySession, deckId: String, cardId: String) = session.transaction {
        dao.deck(userId, workspaceId, deckId)?.decode()?.cards?.find { it.id == cardId }
    }

    private suspend fun StudySession.change(id: String, update: suspend (Deck) -> Deck) {
        val row = row(id)
        val deck = update(row.decode())
        dao.save(row.copy(title = deck.title, topic = deck.topic, content = deck.encode()))
    }

    override suspend fun decks(session: StudySession) = session.transaction {
        val decks = dao.decks(userId, workspaceId)
        if (decks.isNotEmpty()) return@transaction decks.map { it.decode() }
        val sample = sampleDeck()
        dao.save(DeckRow(userId, workspaceId, sample.id, sample.title, sample.topic, sample.encode()))
        listOf(sample)
    }

    override suspend fun saveDeck(session: StudySession, id: String?, title: String, topic: String) =
        session.transaction {
            require(title.isNotBlank() && topic.isNotBlank())
            val deck = Deck(id ?: newId(), title.trim(), topic.trim(), emptyList())
            if (id == null) {
                dao.save(DeckRow(userId, workspaceId, deck.id, deck.title, deck.topic, deck.encode()))
            } else {
                change(id) { it.copy(title = deck.title, topic = deck.topic) }
            }
            deck.id
        }

    override suspend fun saveCard(
        session: StudySession, deckId: String, id: String?, question: String, answer: String,
    ) = session.transaction {
        require(question.isNotBlank() && answer.isNotBlank())
        change(deckId) { deck ->
            if (id == null) deck.copy(cards = deck.cards + StudyCard(newId(), question.trim(), answer.trim()))
            else {
                if (deck.cards.none { it.id == id }) missing()
                deck.copy(cards = deck.cards.map { if (it.id == id) it.copy(question = question.trim(), answer = answer.trim()) else it })
            }
        }
    }

    override suspend fun remove(session: StudySession, deckId: String, cardId: String?) = session.transaction {
        if (cardId == null) dao.delete(userId, workspaceId, deckId)
        else change(deckId) { deck ->
            if (deck.review != null) conflict()
            deck.copy(cards = deck.cards.filterNot { it.id == cardId })
        }
    }

    override suspend fun exportPdf(session: StudySession, deckId: String, destination: String, answerLabel: String) {
        val deck = session.transaction { row(deckId).decode() }
        pdf.export(Uri.parse(destination), deck.title, deck.cards.map {
            Flashcard(it.id, it.question, it.answer)
        }, answerLabel)
    }

    override suspend fun read(session: StudySession, deckId: String) = session.transaction {
        val deck = row(deckId).decode()
        require(deck.cards.isNotEmpty())
        DeckContent(deck.title, deck.topic, deck.cards.map { SharedCard(it.question, it.answer) })
    }

    override suspend fun import(session: StudySession, request: DeckImportRequest) = session.transaction {
        require(request.importId.validId() && request.title.isNotBlank() && request.topic.isNotBlank())
        require(request.cards.isNotEmpty() && request.cards.all { it.question.isNotBlank() && it.answer.isNotBlank() })
        val key = "${request.source}:${request.importId}"
        val previous = dao.importedDeck(userId, workspaceId, key)
        if (previous != null) return@transaction DeckImportResult(previous.deckId, previous.importedCount, true)
        val deck = Deck(newId(), request.title, request.topic, request.cards.map {
            StudyCard(newId(), it.question, it.answer)
        })
        dao.save(DeckRow(userId, workspaceId, deck.id, deck.title, deck.topic, deck.encode(), key, deck.cards.size))
        DeckImportResult(deck.id, deck.cards.size, false)
    }

    override suspend fun submit(session: StudySession, batch: FlashcardDraftBatch) = session.transaction {
        require(batch.batchId.validId() && batch.createdAtMillis >= 0 && batch.drafts.isNotEmpty())
        require(batch.drafts.distinctBy { it.draftId }.size == batch.drafts.size)
        val old = dao.drafts(userId, workspaceId, batch.batchId)
        val rows = batch.drafts.mapIndexed { index, draft ->
            require(draft.draftId.validId() && draft.question.isNotBlank() && draft.answer.isNotBlank())
            require(draft.citations.all {
                it.documentId.validId() && it.chunkId.validId() && it.documentVersion > 0 &&
                    it.pageNumber > 0 && it.excerpt.isNotBlank()
            })
            DraftRow(userId, workspaceId, draft.draftId, batch.batchId, index, batch.origin.name,
                batch.createdAtMillis, draft.question, draft.answer, draft.citations.encodeSources().toString())
        }
        if (old.isEmpty()) rows.forEach { dao.insertDraft(it) }
        else if (old.map { it.copy(approved = false) } != rows) conflict()
        batch.batchId
    }

    override suspend fun pendingDrafts(session: StudySession) = session.transaction {
        dao.pendingDrafts(userId, workspaceId)
    }

    override suspend fun get(session: StudySession, batchId: String) = session.transaction {
        val drafts = dao.drafts(userId, workspaceId, batchId).filterNot { it.approved }
        val first = drafts.firstOrNull() ?: return@transaction null
        FlashcardDraftBatch(batchId, FlashcardDraftOrigin.valueOf(first.origin), first.createdAtMillis, drafts.map {
            FlashcardDraft(it.draftId, it.question, it.answer, JSONObject(it.citations).sources())
        })
    }

    override suspend fun approve(
        session: StudySession, deckId: String, batchId: String, draftId: String, card: SharedCard,
    ) = session.transaction {
        require(card.question.isNotBlank() && card.answer.isNotBlank())
        val draft = dao.drafts(userId, workspaceId, batchId).find { it.draftId == draftId } ?: missing()
        if (!draft.approved) {
            val saved = StudyCard(newId(), card.question.trim(), card.answer.trim(), JSONObject(draft.citations).sources())
            change(deckId) { it.copy(cards = it.cards + saved) }
            dao.saveDraft(draft.copy(approved = true))
        }
    }

    override suspend fun startReview(session: StudySession, deckId: String) = session.transaction {
        change(deckId) { deck ->
            val ids = reviewIds(deck.cards, now())
            require(deck.review != null || ids.isNotEmpty())
            deck.copy(review = deck.review ?: Review(newId(), ids))
        }
    }

    override suspend fun rate(session: StudySession, deckId: String, expected: Review, rating: ReviewRating) =
        session.transaction {
            change(deckId) { deck ->
                if (deck.review != expected) conflict()
                val time = now()
                val next = expected.advance(rating)
                val cards = deck.cards.map {
                    if (it.id == expected.remaining.first()) it.rate(rating, time) else it
                }
                if (next.remaining.isEmpty()) {
                    val result = ReviewCompletion(next.sessionId, time, TimeZone.getDefault().id, deck.topic, next.rated.size)
                    dao.finish(CompletionRow(userId, workspaceId, result))
                }
                deck.copy(cards = cards, review = next.takeIf { it.remaining.isNotEmpty() })
            }
        }

    override fun pendingReviews(session: StudySession) =
        dao.pending(session.userId, session.workspaceId).map { rows -> rows.map { it.result } }

    override suspend fun markDelivered(session: StudySession, sessionId: String) = session.transaction {
        dao.delivered(userId, workspaceId, sessionId)
    }
}
