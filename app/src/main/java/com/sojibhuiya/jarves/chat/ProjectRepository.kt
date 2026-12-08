package com.sojibhuiya.jarves.chat

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Persistent storage for the serialized project list (DataStore in production). */
interface ProjectStorage {

    suspend fun read(): String?

    suspend fun write(value: String)

}

/**
 * Single source of truth for projects.
 *
 * A project only files conversation ids — it never owns messages. Creating a project, filing a
 * chat in it, or deleting it can never touch the conversations themselves. Writes are serialized
 * with a mutex and read back through [load], which returns the store's current state.
 *
 */
class ProjectRepository(
    private val storage: ProjectStorage,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) {

    private val mutex = Mutex()

    /**
     * All projects, newest activity first.
     *
     * 0.2.45: always ordered on read — a project created just now is the most
     * recent, so it is listed first instead of landing at the end of the list.
     */
    suspend fun load(): List<Project> = mutex.withLock { ordered(readAll()) }

    /**
     * Creates a project with the given name and returns it, or `null` when the name is blank —
     * a project with no name is never created or stored.
     *
     * 0.2.45: the new project is stored in newest-first order, so it appears at
     * the top of the Projects list, in its place below the New Project button.
     */
    suspend fun createProject(name: String): Project? = mutex.withLock {
        val cleanName = ProjectNames.clean(name) ?: return@withLock null

        val now = clock()

        val project = Project(
            id = idGenerator(),
            name = cleanName,
            createdAt = now,
            updatedAt = now
        )

        write(ordered(readAll() + project))

        project
    }

    /**
     * 0.2.45: renames a project. Only the name changes — its chats, timestamps
     * and place in the list are untouched. Returns the ordered list, or `null`
     * when the name is blank or the project does not exist.
     */
    suspend fun renameProject(projectId: String, name: String): List<Project>? =
        mutex.withLock {
            val cleanName = ProjectNames.clean(name) ?: return@withLock null
            val all = readAll()
            val index = all.indexOfFirst { it.id == projectId }
            if (index < 0) return@withLock null
            val updated = all[index].copy(name = cleanName)
            val next = all.toMutableList().also { it[index] = updated }
            write(next)
            ordered(next)
        }

    /**
     * Deletes a project and returns the remaining list, or `null` when it does not exist.
     * 0.2.45: this only removes the group itself — the caller deletes the
     * project's chats as well, because a project chat only exists inside its project.
     */
    suspend fun deleteProject(projectId: String): List<Project>? = mutex.withLock {
        val all = readAll()

        if (all.none { it.id == projectId }) return@withLock null

        val next = all.filterNot { it.id == projectId }

        write(next)

        ordered(next)
    }

    /**
     * Files a conversation in a project (once — filing the same chat twice does not duplicate
     * it) and returns the updated list, or `null` when the project does not exist.
     */
    suspend fun addConversation(projectId: String, conversationId: String): List<Project>? =
        mutex.withLock {
            val all = readAll()

            val index = all.indexOfFirst { it.id == projectId }

            if (index < 0) return@withLock null

            val project = all[index]

            if (conversationId in project.conversationIds) return@withLock ordered(all)

            val updated = project.copy(
                conversationIds = project.conversationIds + conversationId,
                updatedAt = clock()
            )

            val next = all.toMutableList().also { it[index] = updated }

            write(next)

            ordered(next)
        }

    /**
     * Removes a conversation from a project and returns the updated list, or `null` when the
     * project does not exist. The conversation itself is untouched.
     */
    suspend fun removeConversation(projectId: String, conversationId: String): List<Project>? =
        mutex.withLock {
            val all = readAll()

            val index = all.indexOfFirst { it.id == projectId }

            if (index < 0) return@withLock null

            val project = all[index]

            if (conversationId !in project.conversationIds) return@withLock ordered(all)

            val updated = project.copy(
                conversationIds = project.conversationIds - conversationId,
                updatedAt = clock()
            )

            val next = all.toMutableList().also { it[index] = updated }

            write(next)

            ordered(next)
        }

    suspend fun find(projectId: String): Project? = mutex.withLock {
        readAll().firstOrNull { it.id == projectId }
    }

    private suspend fun readAll(): List<Project> {
        val raw = runCatching { storage.read() }.getOrNull()
        return ProjectCodec.decode(raw)
    }

    private suspend fun write(projects: List<Project>) {
        runCatching { storage.write(ProjectCodec.encode(projects)) }
    }

    /** Most recent activity first; ties resolved by creation time then id for stable ordering. */
    private fun ordered(projects: List<Project>): List<Project> =
        projects.sortedWith(
            compareByDescending<Project> { it.updatedAt }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )

}
