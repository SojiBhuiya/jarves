package com.sojibhuiya.jarves.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectContextTest {

    private fun chat(
        id: String,
        title: String,
        projectId: String?,
        vararg turns: Pair<Boolean, String>
    ): Conversation {
        val messages = turns.mapIndexed { index, (fromUser, text) ->
            ChatMessage(
                id = "m-$id-$index",
                conversationId = id,
                text = text,
                fromUser = fromUser,
                timestamp = 1_000L + index
            )
        }
        return Conversation(
            id = id,
            title = title,
            createdAt = 1_000L,
            updatedAt = 2_000L,
            messages = messages,
            projectId = projectId
        )
    }

    @Test
    fun projectRuleIsPresentEvenWithNoEarlierTurns() {
        val text = ProjectContext.forProject("Saree Shop", emptyList(), null)
        assertTrue(text.contains("Saree Shop"))
        assertTrue(text.contains("Talk ONLY about this project"))
    }

    @Test
    fun projectTurnsAreIncludedWithChatTitles() {
        val chats = listOf(
            chat("c1", "Prices", "p1", true to "silk saree price?", false to "1200 taka")
        )
        val text = ProjectContext.forProject("Saree Shop", chats, "c1")
        assertTrue(text.contains("silk saree price?"))
        assertTrue(text.contains("1200 taka"))
        assertTrue(text.contains("Prices"))
        assertTrue(text.contains("(this chat)"))
    }

    @Test
    fun turnsAreCappedAtTwelve() {
        val turns = (1..20).map { true to "turn $it" }.toTypedArray()
        val chats = listOf(chat("c1", "Long", "p1", *turns))
        val text = ProjectContext.forProject("Shop", chats, "c1")
        assertTrue(text.contains("turn 20"))
        assertTrue(text.contains("turn 9"))
        assertTrue(!text.contains("turn 8"))
        // Exactly 12 turns listed.
        assertEquals(12, text.lines().count { it.startsWith("- ") })
    }

    @Test
    fun generalIncludesProjectChats() {
        val chats = listOf(
            chat("c1", "General", null, true to "hello"),
            chat("c2", "Shop Work", "p1", true to "saree stock check")
        )
        val text = ProjectContext.forGeneral(chats, "c1")
        assertTrue(text.contains("hello"))
        assertTrue(text.contains("saree stock check"))
    }

    @Test
    fun generalWithNoTurnsIsBlank() {
        assertEquals("", ProjectContext.forGeneral(emptyList(), null))
        val chats = listOf(chat("c1", "Empty", null))
        assertEquals("", ProjectContext.forGeneral(chats, "c1"))
    }

    @Test
    fun otherProjectNamesEnableTheAskFirstRule() {
        val text = ProjectContext.forProject("Shop A", emptyList(), null, listOf("Shop B"))
        assertTrue(text.contains("Shop B"))
        assertTrue(text.contains("ask the user first"))
        assertTrue(text.contains("ওই প্রোজেক্টে"))
    }
}
