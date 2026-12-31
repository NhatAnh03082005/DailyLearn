package com.example.dailylearn.feature.groupchat.data

import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatDeckSnapshotTest {
    @Test fun `only shared fields survive snapshot parsing`() {
        val deck = ChatDeck("Algebra", "Math", listOf(ChatCard("2+2?", "4")))
        assertEquals(deck, parseDeck(deck.toMap()))
        assertNull(parseDeck(deck.toMap() + ("privateNotes" to "secret")))
        assertNull(parseDeck(mapOf("title" to "Algebra", "topic" to "Math", "cards" to listOf(
            mapOf("question" to "2+2?", "answer" to "4", "citation" to "private")))))
        assertNull(parseDeck(mapOf("title" to "", "topic" to "Math", "cards" to emptyList<Any>())))
    }
}
