package com.sojibhuiya.jarves.ui.components

import com.sojibhuiya.jarves.chat.Conversation

/**
 * 0.2.44: the drawer "Recent chats" list shows only the first
 * [RECENT_CHATS_LIMIT] chats, then a "See All" row. Tapping "See All"
 * expands the rest in place; tapping "Show less" collapses it back.
 * The full list is always one tap away on the Chats screen, so the
 * drawer never scrolls on forever.
 */
const val RECENT_CHATS_LIMIT = 5

/** The chats the drawer shows: the first few, or all of them once expanded. */
fun visibleRecentChats(
    conversations: List<Conversation>,
    showAll: Boolean
): List<Conversation> =
    if (showAll) conversations else conversations.take(RECENT_CHATS_LIMIT)
