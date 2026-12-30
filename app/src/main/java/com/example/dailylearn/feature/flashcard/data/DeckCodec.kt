package com.example.dailylearn.feature.flashcard.data

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.flashcard.data.local.DeckRow
import com.example.dailylearn.feature.flashcard.domain.Deck
import com.example.dailylearn.feature.flashcard.domain.Review
import com.example.dailylearn.feature.flashcard.domain.StudyCard
import org.json.JSONArray
import org.json.JSONObject

internal fun List<Citation>.encodeSources(): JSONObject = JSONObject()
    .put("schemaVersion", 1)
    .put("citations", JSONArray(map {
        JSONObject().put("documentId", it.documentId).put("documentVersion", it.documentVersion)
            .put("pageNumber", it.pageNumber).put("chunkId", it.chunkId).put("excerpt", it.excerpt)
    }))

private fun JSONArray.strings() = List(length()) { getString(it) }

internal fun JSONObject.sources(): List<Citation> {
    check(getInt("schemaVersion") == 1)
    val sources = getJSONArray("citations")
    return List(sources.length()) {
        with(sources.getJSONObject(it)) {
            Citation(getString("documentId"), getInt("documentVersion"), getInt("pageNumber"),
                getString("chunkId"), getString("excerpt"))
        }
    }
}

internal fun Deck.encode(): String = JSONObject().apply {
    put("schemaVersion", 1)
    put("cards", JSONArray(cards.map {
        it.citations.encodeSources().put("id", it.id).put("question", it.question).put("answer", it.answer)
            .put("streak", it.streak).put("dueAtMillis", it.dueAtMillis)
    }))
    review?.let {
        put("sessionId", it.sessionId)
        put("rated", JSONArray(it.rated))
        put("remaining", JSONArray(it.remaining))
    }
}.toString()

internal fun DeckRow.decode(): Deck = with(JSONObject(content)) {
    check(getInt("schemaVersion") == 1)
    val array = getJSONArray("cards")
    val cards = List(array.length()) {
        with(array.getJSONObject(it)) {
            StudyCard(getString("id"), getString("question"), getString("answer"), sources(),
                getInt("streak"), if (has("dueAtMillis")) getLong("dueAtMillis") else null)
        }
    }
    val review = if (has("sessionId")) {
        Review(getString("sessionId"), getJSONArray("remaining").strings(), getJSONArray("rated").strings().toSet())
    } else null
    Deck(deckId, title, topic, cards, review)
}
