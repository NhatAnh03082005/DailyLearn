package com.example.dailylearn.feature.flashcard.data

import androidx.room.withTransaction
import com.example.dailylearn.core.data.sync.MergeConflict
import com.example.dailylearn.core.data.sync.SyncMerge
import com.example.dailylearn.core.data.sync.SyncParticipant
import com.example.dailylearn.core.domain.repository.SyncVersion
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.data.local.DeckDatabase
import com.example.dailylearn.feature.flashcard.data.local.DeckRow
import com.example.dailylearn.feature.flashcard.domain.StudyCard
import com.example.dailylearn.feature.flashcard.domain.keepOnly
import com.example.dailylearn.feature.flashcard.domain.mergeDecks
import org.json.JSONObject

/** Syncs decks, cards and recall history. A review in progress and unapproved drafts stay on the device. */
internal class DeckSync(private val db: DeckDatabase) : SyncParticipant {
    private val dao = db.dao()
    override val entityType = "flashcard-deck"
    override val changes = dao.changes()

    override suspend fun snapshot(session: StudySession) =
        dao.decks(session.userId, session.workspaceId)
            .mapNotNull { row -> row.payload()?.let { row.deckId to it } }.toMap()

    override suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?) =
        db.withTransaction {
            val current = dao.deck(session.userId, session.workspaceId, entityId)
            if (current?.payload() != expected) return@withTransaction false
            if (payload == null) {
                dao.delete(session.userId, session.workspaceId, entityId)
            } else {
                val incoming = payload.row(session.userId, session.workspaceId, entityId)
                val deck = incoming.decode()
                val review = current?.decode()?.review?.keepOnly(deck.cards)
                dao.save(incoming.copy(content = deck.copy(review = review).encode()))
            }
            true
        }

    override fun merge(base: String?, local: String, remote: String): SyncMerge {
        val ours = local.row("", "", "")
        val result = mergeDecks(base?.row("", "", "")?.decode(), ours.decode(), remote.row("", "", "").decode())
        val merged = ours.copy(title = result.deck.title, topic = result.deck.topic, content = result.deck.encode())
        return SyncMerge(merged.encodePayload(), result.conflicts.map { MergeConflict(it.local.version(), it.remote.version()) })
    }

    override suspend fun removeItem(session: StudySession, entityId: String, itemId: String) = db.withTransaction {
        val row = dao.deck(session.userId, session.workspaceId, entityId) ?: return@withTransaction
        val deck = row.decode()
        val cards = deck.cards.filterNot { it.id == itemId }
        dao.save(row.copy(content = deck.copy(cards = cards, review = deck.review?.keepOnly(cards)).encode()))
    }

    private fun StudyCard.version() = SyncVersion(id, "$question\n$answer")

    /** Null for the untouched sample: every device creates its own, so syncing it would bring back a deleted one. */
    private fun DeckRow.payload(): String? =
        if (decode().copy(review = null) == sampleDeck()) null else encodePayload()

    private fun DeckRow.encodePayload(): String = JSONObject()
        .put("schemaVersion", 1).put("title", title).put("topic", topic)
        .put("importId", importId).put("importedCount", importedCount)
        .put("content", decode().copy(review = null).encode()).toString()

    private fun String.row(userId: String, workspaceId: String, deckId: String) = with(JSONObject(this)) {
        check(getInt("schemaVersion") == 1)
        DeckRow(userId, workspaceId, deckId, getString("title"), getString("topic"), getString("content"),
            opt("importId") as? String, getInt("importedCount"))
    }
}
