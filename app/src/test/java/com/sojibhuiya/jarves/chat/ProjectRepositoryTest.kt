package com.sojibhuiya.jarves.chat

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory stand-in for the DataStore-backed storage. */
private class FakeProjectStorage(var value: String? = null) : ProjectStorage {

    override suspend fun read(): String? = value

    override suspend fun write(value: String) {
        this.value = value
    }

}

class ProjectRepositoryTest {

    private var now = 1_000L

    private var ids = 0

    private fun repository(storage: ProjectStorage) = ProjectRepository(
        storage = storage,
        clock = { now += 1_000; now },
        idGenerator = { "project-${++ids}" }
    )

    @Test
    fun createProjectStoresNameAndUniqueId() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val created = repository.createProject("Saree Shop")

        assertNotNull(created)

        assertEquals("Saree Shop", created!!.name)

        assertEquals(1, repository.load().size)

        val second = repository.createProject("Second Shop")!!

        assertEquals("Second Shop", second.name)

        assertNotEquals(created.id, second.id)

        assertEquals(2, repository.load().map { it.id }.distinct().size)

    }

    @Test
    fun blankProjectNameIsRejected() = runBlocking {
        val repository = repository(FakeProjectStorage())

        assertNull(repository.createProject("   "))

        assertNull(repository.createProject(""))

        assertTrue(repository.load().isEmpty())

    }

    @Test
    fun projectNameIsTrimmedAndCollapsed() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val created = repository.createProject("  My   Shop  ")

        assertEquals("My Shop", created!!.name)

    }

    @Test
    fun filingAChatDoesNotDuplicateIt() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val project = repository.createProject("Shop")!!

        repository.addConversation(project.id, "chat-1")

        repository.addConversation(project.id, "chat-1")

        assertEquals(listOf("chat-1"), repository.find(project.id)!!.conversationIds)

        assertEquals(1, repository.find(project.id)!!.chatCount)

    }

    @Test
    fun chatsAreFiledUnderOneProjectOnly() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val first = repository.createProject("First")!!

        val second = repository.createProject("Second")!!

        repository.addConversation(first.id, "chat-1")

        repository.addConversation(second.id, "chat-2")

        assertEquals(listOf("chat-1"), repository.find(first.id)!!.conversationIds)

        assertEquals(listOf("chat-2"), repository.find(second.id)!!.conversationIds)

    }

    @Test
    fun removingAChatKeepsTheProjectAndTheChat() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val project = repository.createProject("Shop")!!

        repository.addConversation(project.id, "chat-1")

        repository.addConversation(project.id, "chat-2")

        val after = repository.removeConversation(project.id, "chat-1")

        assertEquals(listOf("chat-2"), after!!.first { it.id == project.id }.conversationIds)

        assertNotNull(repository.find(project.id))

    }

    @Test
    fun deletingAProjectRemovesOnlyTheGroup() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val project = repository.createProject("Shop")!!

        repository.addConversation(project.id, "chat-1")

        val remaining = repository.deleteProject(project.id)

        assertNotNull(remaining)

        assertTrue(remaining!!.isEmpty())

        assertNull(repository.find(project.id))

    }

    @Test
    fun unknownProjectOperationsAreRejected() = runBlocking {
        val repository = repository(FakeProjectStorage())

        repository.createProject("Shop")

        assertNull(repository.addConversation("does-not-exist", "chat-1"))

        assertNull(repository.removeConversation("does-not-exist", "chat-1"))

        assertNull(repository.deleteProject("does-not-exist"))

        assertNull(repository.find("does-not-exist"))

    }

    @Test
    fun projectsSurviveRestart() = runBlocking {
        val storage = FakeProjectStorage()

        val firstRun = repository(storage)

        val project = firstRun.createProject("Persisted")!!

        firstRun.addConversation(project.id, "chat-1")

        // New process: fresh repository over the same persisted value.

        val secondRun = ProjectRepository(storage, clock = { 9_999L }, idGenerator = { "new-id" })

        val restored = secondRun.load()

        assertEquals(1, restored.size)

        assertEquals(project.id, restored.single().id)

        assertEquals(listOf("chat-1"), restored.single().conversationIds)

    }

    @Test
    fun damagedDocumentsDecodeToAnEmptyList() {
        assertTrue(ProjectCodec.decode(null).isEmpty())

        assertTrue(ProjectCodec.decode("").isEmpty())

        assertTrue(ProjectCodec.decode("not json at all").isEmpty())

        assertTrue(ProjectCodec.decode("{\"version\":1,\"projects\":[{\"name\":\"no id\"}]}").isEmpty())

    }

    @Test
    fun projectsAreOrderedByMostRecentActivity() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val first = repository.createProject("First")!!

        val second = repository.createProject("Second")!!

        repository.addConversation(first.id, "chat-1")

        assertEquals(first.id, repository.load().first().id)

        assertEquals(second.id, repository.load().last().id)

    }

    /**
     * 0.2.45: a project created just now is the most recent, so it is listed
     * first — it must never land at the end of the list, below the older
     * projects and beside the New Project action.
     */
    @Test
    fun newlyCreatedProjectIsListedFirst() = runBlocking {
        val repository = repository(FakeProjectStorage())

        repository.createProject("First")!!

        val second = repository.createProject("Second")!!

        val loaded = repository.load()

        assertEquals(second.id, loaded.first().id)

        assertEquals("First", loaded.last().name)

    }

    @Test
    fun renameProjectChangesNameAndKeepsChats() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val project = repository.createProject("Old Name")!!

        repository.addConversation(project.id, "chat-1")

        val renamed = repository.renameProject(project.id, "  New   Name  ")

        assertNotNull(renamed)

        val found = repository.find(project.id)!!

        assertEquals("New Name", found.name)

        assertEquals(listOf("chat-1"), found.conversationIds)

    }

    @Test
    fun blankProjectRenameIsRejected() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val project = repository.createProject("Keep Me")!!

        assertNull(repository.renameProject(project.id, "   "))

        assertEquals("Keep Me", repository.find(project.id)!!.name)

    }

    @Test
    fun renameUnknownProjectIsRejected() = runBlocking {
        val repository = repository(FakeProjectStorage())

        repository.createProject("Shop")

        assertNull(repository.renameProject("does-not-exist", "Name"))

    }

    @Test
    fun renameDoesNotChangeListOrder() = runBlocking {
        val repository = repository(FakeProjectStorage())

        val first = repository.createProject("First")!!

        val second = repository.createProject("Second")!!

        repository.renameProject(first.id, "Renamed First")

        val loaded = repository.load()

        assertEquals(second.id, loaded.first().id)

        assertEquals(first.id, loaded.last().id)

        assertEquals("Renamed First", loaded.last().name)

    }

}
