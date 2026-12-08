package com.sojibhuiya.jarves

import com.sojibhuiya.jarves.chat.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 0.2.46: Back from an open chat returns to that chat's project list — a
 * general chat has no project, so Back goes Home instead.
 */
class ChatBackTest {

    private fun chat(id: String, projectId: String? = null) = Conversation(
        id = id,
        title = "Chat $id",
        createdAt = 0L,
        updatedAt = 0L,
        projectId = projectId
    )

    @Test
    fun `a chat inside a project backs to that project`() {
        val conversations = listOf(chat("g1"), chat("p1", projectId = "proj-a"))
        assertEquals("proj-a", projectIdOfOpenChat(conversations, "p1"))
    }

    @Test
    fun `a general chat has no project to back to`() {
        val conversations = listOf(chat("g1"), chat("p1", projectId = "proj-a"))
        assertNull(projectIdOfOpenChat(conversations, "g1"))
    }

    @Test
    fun `no open chat has no project to back to`() {
        val conversations = listOf(chat("g1"))
        assertNull(projectIdOfOpenChat(conversations, null))
    }

    @Test
    fun `an unknown chat id has no project to back to`() {
        val conversations = listOf(chat("g1"), chat("p1", projectId = "proj-a"))
        assertNull(projectIdOfOpenChat(conversations, "missing"))
    }

    @Test
    fun `two projects back to their own project`() {
        val conversations = listOf(
            chat("a1", projectId = "proj-a"),
            chat("b1", projectId = "proj-b")
        )
        assertEquals("proj-a", projectIdOfOpenChat(conversations, "a1"))
        assertEquals("proj-b", projectIdOfOpenChat(conversations, "b1"))
    }
}
