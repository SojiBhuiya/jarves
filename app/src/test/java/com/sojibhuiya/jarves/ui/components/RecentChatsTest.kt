package com.sojibhuiya.jarves.ui.components

import com.sojibhuiya.jarves.chat.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.2.44: the drawer shows only the first 5 recent chats, then "See All".
 * These tests pin the limit and the expand/collapse behaviour.
 */
class RecentChatsTest {

    private fun chat(id: String) = Conversation(
        id = id,
        title = "Chat $id",
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun chats(n: Int) = (1..n).map { chat("c$it") }

    @Test
    fun `fewer than five chats shows all of them`() {
        val shown = visibleRecentChats(chats(3), showAll = false)
        assertEquals(3, shown.size)
    }

    @Test
    fun `exactly five chats shows all five with nothing hidden`() {
        val shown = visibleRecentChats(chats(5), showAll = false)
        assertEquals(5, shown.size)
    }

    @Test
    fun `more than five chats shows only the first five`() {
        val shown = visibleRecentChats(chats(8), showAll = false)
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), shown.map { it.id })
    }

    @Test
    fun `show all reveals every chat in order`() {
        val all = chats(8)
        assertEquals(all.map { it.id }, visibleRecentChats(all, showAll = true).map { it.id })
    }

    @Test
    fun `the limit is five`() {
        assertEquals(5, RECENT_CHATS_LIMIT)
        assertTrue(RECENT_CHATS_LIMIT <= 6)
    }
}
