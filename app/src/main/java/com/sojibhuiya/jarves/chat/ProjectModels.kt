package com.sojibhuiya.jarves.chat

import java.util.UUID

/**
 * A user-created project: a named group of conversations, like Claude / ChatGPT projects.
 *
 * A project owns no messages itself — it only files conversation ids. 0.2.45: deleting a
 * project deletes its chats too, because a project chat only exists inside its project.
 */
data class Project(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Ids of the conversations filed in this project, in the order they were added. */
    val conversationIds: List<String> = emptyList()
) {
    val chatCount: Int get() = conversationIds.size
}

/** Project names: trimmed, one line, capped — a blank name is never a project. */
object ProjectNames {

    const val MAX_LENGTH = 48

    /** Returns the cleaned name, or null when there is nothing to name the project with. */
    fun clean(raw: String?): String? {
        val cleaned = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        if (cleaned.length <= MAX_LENGTH) return cleaned
        val cut = cleaned.substring(0, MAX_LENGTH).trimEnd()
        val boundary = cut.lastIndexOf(' ')
        val head = if (boundary >= MAX_LENGTH / 2) cut.substring(0, boundary) else cut
        return head.trimEnd()
    }

    fun newId(): String = UUID.randomUUID().toString()
}
