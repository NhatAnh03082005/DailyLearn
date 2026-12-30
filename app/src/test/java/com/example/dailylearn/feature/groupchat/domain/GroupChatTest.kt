package com.example.dailylearn.feature.groupchat.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupChatTest {
    @Test fun validatesMembersAndMessagesWithoutAddingBusinessLimits() {
        assertEquals(listOf("a", "b"), ChatValidation.members("a", listOf(" b ", "a", "b")))
        assertNull(ChatValidation.members("a", listOf("a")))
        assertNull(ChatValidation.members("a", listOf("bad/path")))
        assertNull(ChatValidation.members("a", listOf("bad\nkey")))
        assertNull(ChatValidation.message("  \n "))
        assertEquals("hello\nteam", ChatValidation.message(" hello\nteam  "))
    }

    @Test fun unreadUsesServerPositionAndIgnoresOwnMessages() {
        val a = MessagePosition(1, "z")
        val b = MessagePosition(2, "a")
        val c = MessagePosition(3, "b")
        assertTrue(a < b && b < c)
        val messages = listOf(ChatMessage("z", "other", "one", a), ChatMessage("a", "me", "two", b),
            ChatMessage("b", "other", "three", c))
        assertEquals(2, ChatSnapshot(messages, null).unreadFor("me"))
        assertEquals(1, ChatSnapshot(messages, b).unreadFor("me"))
        assertEquals(0, ChatSnapshot(messages, c).unreadFor("me"))
    }
}
