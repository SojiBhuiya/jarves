package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.chat.ChatMessage
import com.sojibhuiya.jarves.chat.ChatSource
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.noor.buildChatSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.0.141: the chat snapshot Noor reads — shape, roles and bounds. */
class ChatSyncSnapshotTest {

    private fun conversation(id: String, messages: List<ChatMessage>) = Conversation(
        id = id,
        title = "Chat $id",
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_060_000L,
        messages = messages
    )

    @Test fun snapshotCarriesTitlesRolesAndTimestamps() {
        val snapshot = buildChatSnapshot(
            listOf(
                conversation(
                    "c1",
                    listOf(
                        ChatMessage("m1", "c1", "হাই মায়া", fromUser = true, timestamp = 1_700_000_000_000L),
                        ChatMessage(
                            "m2", "c1", "হাই সজীব", fromUser = false, timestamp = 1_700_000_060_000L,
                            sources = listOf(ChatSource("Example", "https://example.com"))
                        )
                    )
                )
            ),
            "0.0.141"
        )
        assertEquals("0.0.141", snapshot.getString("app_version"))
        assertEquals(1, snapshot.getInt("chat_count"))
        val chat = snapshot.getJSONArray("chats").getJSONObject(0)
        assertEquals("Chat c1", chat.getString("title"))
        assertEquals(2, chat.getInt("message_count"))
        assertTrue(chat.getString("created_at").startsWith("2023-"))
        val messages = chat.getJSONArray("messages")
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
        assertEquals(
            "https://example.com",
            messages.getJSONObject(1).getJSONArray("sources").getJSONObject(0).getString("url")
        )
    }

    @Test fun snapshotIsBounded() {
        val manyChats = (1..60).map { i ->
            conversation(
                "c$i",
                (1..250).map { j ->
                    ChatMessage("m$j", "c$i", "x".repeat(5000), fromUser = j % 2 == 0, timestamp = j.toLong())
                }
            )
        }
        val snapshot = buildChatSnapshot(manyChats, "0.0.141")
        val chats = snapshot.getJSONArray("chats")
        assertEquals(50, chats.length())
        val messages = chats.getJSONObject(0).getJSONArray("messages")
        assertEquals(200, messages.length())
        assertEquals(4000, messages.getJSONObject(0).getString("text").length)
        // The most recent messages are kept, not the oldest.
        assertEquals("m250", messages.getJSONObject(199).getString("id"))
    }

    @Test fun snapshotHasNoSecretFields() {
        val snapshot = buildChatSnapshot(
            listOf(conversation("c1", listOf(ChatMessage("m1", "c1", "hi", true, 1L)))),
            "0.0.141"
        )
        val text = snapshot.toString().lowercase()
        assertFalse(text.contains("api_key"))
        assertFalse(text.contains("token"))
        assertFalse(text.contains("password"))
    }
}
