package com.sojibhuiya.jarves.chat

/**
 * 0.2.45: the memory Jarves carries into a live voice session.
 *
 * Memory is ONE shared store — every chat, in every project, lives in the
 * same conversation store. What changes is what the session is TOLD:
 *  * inside a project, only that project's history, plus the hard rule to talk
 *    only about this project (with the ask-first exception for other projects);
 *  * in a general chat, recent history from everywhere, projects included.
 *
 * First version: plain recent turns, bounded so the instruction stays short.
 * The context is a snapshot taken when the session starts — things said in
 * another chat while this session is running appear only in the next session.
 * And the ask-first exception is an instruction only: after the user says yes,
 * Jarves still cannot pull another project's content into the running session
 * — the user has to tell it what to take, or start a session where it applies.
 */
object ProjectContext {

    /** Most recent turns carried into a session. */
    const val MAX_TURNS = 12

    /** Rough cap on the context text, so the instruction stays short. */
    const val MAX_CHARS = 3000

    /**
     * Context for a session inside [projectName]: the project's earlier turns,
     * most recent first, plus the hard rule — talk ONLY about this project.
     * Other projects are named only so Jarves can ask first when the user
     * needs something from one of them; it must never volunteer them.
     * Never returns blank: the rule applies even when the project has no
     * earlier turns yet.
     */
    fun forProject(
        projectName: String,
        projectChats: List<Conversation>,
        activeConversationId: String?,
        otherProjectNames: List<String> = emptyList()
    ): String {
        val turns = recentTurns(projectChats, activeConversationId)
        return buildString {
            appendLine("PROJECT CONTEXT — this conversation is inside the project \"$projectName\".")
            if (turns.isNotEmpty()) {
                appendLine("Earlier in this project:")
                append(turnsText(turns))
                appendLine()
            }
            appendLine(
                "Talk ONLY about this project: never mention, quote, or bring up any other " +
                    "project or its chats — behave as if only this project exists."
            )
            if (otherProjectNames.isNotEmpty()) {
                appendLine(
                    "Other projects of the user: ${otherProjectNames.joinToString(", ")}. " +
                        "You do not have their details here, and the names above are only so you " +
                        "can ask about them — never say these names unprompted. EXCEPTION — only " +
                        "when something from another project would genuinely help the current task, " +
                        "do NOT volunteer it: ask the user first, e.g. \"ওই প্রোজেক্টে অমুক কাজটা " +
                        "আছে, ওখান থেকে নেওয়া যাইতে পারে, তুমি কি চাও?\" — and use it only if the " +
                        "user says yes. Never volunteer other-project information unprompted or " +
                        "when it is not needed."
                )
            } else {
                appendLine(
                    "EXCEPTION — only when something from another project would genuinely help the " +
                        "current task, do NOT volunteer it: ask the user first whether to take it " +
                        "from that project, and use it only if the user says yes."
                )
            }
        }
    }

    /**
     * Context for a general (non-project) session: recent turns from everywhere,
     * project chats included — memory is one shared store. Returns "" when there
     * is nothing earlier to recall, so the session is unchanged.
     */
    fun forGeneral(allChats: List<Conversation>, activeConversationId: String?): String {
        val turns = recentTurns(allChats, activeConversationId)
        if (turns.isEmpty()) return ""
        return buildString {
            appendLine("MEMORY — earlier conversations (general chats and projects):")
            append(turnsText(turns))
            appendLine()
            appendLine(
                "Use this only when it is relevant to what the user is asking — for example when " +
                    "they refer to earlier work, including work from a project. Never volunteer " +
                    "old discussion unprompted."
            )
        }
    }

    /** One turn with its chat title, so the model can tell chats apart. */
    private data class Turn(
        val chatTitle: String,
        val isActiveChat: Boolean,
        val fromUser: Boolean,
        val text: String,
        val timestamp: Long
    )

    private fun recentTurns(chats: List<Conversation>, activeConversationId: String?): List<Turn> {
        val all = chats.flatMap { chat ->
            chat.messages.map { message ->
                Turn(
                    chatTitle = chat.title.ifBlank { ConversationTitles.FALLBACK_TITLE },
                    isActiveChat = chat.id == activeConversationId,
                    fromUser = message.fromUser,
                    text = message.text,
                    timestamp = message.timestamp
                )
            }
        }.sortedByDescending { it.timestamp }
        // Most recent turns first, then back to chronological order for reading.
        val taken = all.take(MAX_TURNS).reversed()
        // Drop the oldest turns while the text is over budget.
        var chars = taken.sumOf { it.text.length }
        var start = 0
        while (chars > MAX_CHARS && start < taken.size - 1) {
            chars -= taken[start].text.length
            start++
        }
        return taken.drop(start)
    }

    private fun turnsText(turns: List<Turn>): String = buildString {
        for (turn in turns) {
            val who = if (turn.fromUser) "User" else "Jarves"
            val label = if (turn.isActiveChat) "\"${turn.chatTitle}\" (this chat)" else "\"${turn.chatTitle}\""
            appendLine("- $label — $who: ${turn.text}")
        }
    }
}
