package com.example.dailylearn.di

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityDeck
import com.example.dailylearn.feature.community.domain.CommunityDeckContent
import com.example.dailylearn.feature.community.domain.CommunityDeckImport
import com.example.dailylearn.feature.community.domain.PublicCard
import com.example.dailylearn.feature.flashcard.domain.DeckImportRequest
import com.example.dailylearn.feature.flashcard.domain.DeckImportSource
import com.example.dailylearn.feature.flashcard.domain.DeckStore
import com.example.dailylearn.feature.flashcard.domain.SharedCard

/** C4 copies only the fields allowed by the public snapshot contract. */
internal class CommunityDecks(private val store: DeckStore, private val session: StudySession) {
    suspend fun read(deckId: String): CommunityDeckContent {
        val local = try {
            store.read(session, deckId)
        } catch (_: IllegalArgumentException) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        return CommunityDeckContent(local.title, local.topic, local.cards.map { PublicCard(it.question, it.answer) })
    }

    suspend fun importDeck(deck: CommunityDeck): CommunityDeckImport {
        val content = deck.content
        val result = try {
            store.import(session, DeckImportRequest(
                importId = "community:${deck.id}:${deck.version}", source = DeckImportSource.COMMUNITY,
                title = content.title, topic = content.topic,
                cards = content.cards.map { SharedCard(it.question, it.answer) },
            ))
        } catch (_: IllegalArgumentException) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        return CommunityDeckImport(result.deckId, result.alreadyImported)
    }
}
