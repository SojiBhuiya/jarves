package com.sojibhuiya.jarves.chat

import com.sojibhuiya.jarves.apiproviders.MiniJson

/**
 * Persistence format for the project store (one DataStore string value).
 *
 * ```
 * {"version":1,"projects":[
 *   {"id":"…","name":"…","createdAt":0,"updatedAt":0,"conversationIds":["…"]}
 * ]}
 * ```
 *
 * Same rules as the conversation store: the key is new, so an existing install simply starts
 * with no projects — nothing else in DataStore is read, rewritten or removed. Decoding is
 * deliberately forgiving: a missing or unreadable document yields an empty list rather than
 * crashing the app, and one damaged project does not discard the others.
 */
object ProjectCodec {

    const val FORMAT_VERSION = 1

    private const val KEY_VERSION = "version"
    private const val KEY_PROJECTS = "projects"
    private const val KEY_ID = "id"
    private const val KEY_NAME = "name"
    private const val KEY_CREATED_AT = "createdAt"
    private const val KEY_UPDATED_AT = "updatedAt"
    private const val KEY_CONVERSATION_IDS = "conversationIds"

    fun encode(projects: List<Project>): String {
        val encoded = projects.map { project ->
            linkedMapOf<String, Any?>(
                KEY_ID to project.id,
                KEY_NAME to project.name,
                KEY_CREATED_AT to project.createdAt,
                KEY_UPDATED_AT to project.updatedAt,
                KEY_CONVERSATION_IDS to project.conversationIds
            )
        }
        return MiniJson.encode(linkedMapOf(KEY_VERSION to FORMAT_VERSION, KEY_PROJECTS to encoded))
    }

    fun decode(text: String?): List<Project> {
        if (text.isNullOrBlank()) return emptyList()
        val root = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val rawProjects = root[KEY_PROJECTS] as? List<*> ?: return emptyList()
        return rawProjects.mapNotNull { decodeProject(it as? Map<*, *> ?: return@mapNotNull null) }
    }

    private fun decodeProject(raw: Map<*, *>): Project? {
        val id = (raw[KEY_ID] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val name = (raw[KEY_NAME] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val createdAt = raw.number(KEY_CREATED_AT)
        val updatedAt = raw.number(KEY_UPDATED_AT)
        val conversationIds = (raw[KEY_CONVERSATION_IDS] as? List<*>)
            ?.mapNotNull { (it as? String)?.takeIf { id -> id.isNotBlank() } }
            .orEmpty()
        return Project(
            id = id,
            name = name,
            createdAt = createdAt,
            // Survive documents written before `updatedAt` existed.
            updatedAt = if (updatedAt > 0L) updatedAt else createdAt,
            conversationIds = conversationIds
        )
    }

    private fun Map<*, *>.number(key: String): Long = when (val value = this[key]) {
        is Long -> value
        is Int -> value.toLong()
        is Double -> value.toLong()
        is Number -> value.toLong()
        else -> 0L
    }
}
