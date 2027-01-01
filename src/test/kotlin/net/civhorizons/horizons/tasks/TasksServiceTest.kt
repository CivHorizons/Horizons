package net.civhorizons.horizons.tasks

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.tasks.data.TaskRepository
import net.civhorizons.horizons.tasks.data.TaskWriteDomain
import net.civhorizons.horizons.tasks.model.Task
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.model.TaskList
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Tag("integration")
class TasksServiceTest {

    private val id = UUID.randomUUID()
    private val repository = TaskRepository(TestDatabase.dataSource)

    private val first = list("first", "ONE", "TWO")
    private val second = list("second", "ONE")

    private lateinit var writer: DatabaseWriter
    private lateinit var service: TasksService

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        val channel = writer.register(TaskWriteDomain)
        service = TasksService(channel) { null }
        service.register(first)
        service.register(second)
    }

    private fun list(id: String, vararg tasks: String) = TaskList(
        id,
        Message.empty(),
        Message.empty(),
        tasks.map { Task(TaskId(id, it), Message.empty(), Message.empty()) },
    )

    private fun flush() = assertTrue(writer.flushOnce())

    @Test
    fun `lists are finished on their own, even with tasks of the same name`() {
        service.complete(id, TaskId("first", "ONE"))
        assertEquals(1, service.countDone(id, first))
        assertEquals(0, service.countDone(id, second))
        assertFalse(service.isFinished(id, first))

        service.complete(id, TaskId("first", "TWO"))
        assertTrue(service.isFinished(id, first))
        assertFalse(service.isFinished(id, second))
        assertFalse(service.isFinished(UUID.randomUUID(), first))
    }

    @Test
    fun `what was done is saved, along with tasks that are no longer on a list`() {
        val done = setOf(TaskId("first", "ONE"), TaskId("second", "ONE"), TaskId("first", "GONE"))
        done.forEach { service.complete(id, it) }
        flush()

        assertEquals(mapOf(id to done), repository.loadAll())
        val newWriter = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        val restarted = TasksService(newWriter.register(TaskWriteDomain)) { null }
        restarted.load(repository.loadAll())
        assertEquals(1, restarted.countDone(id, first))
        assertTrue(restarted.isFinished(id, second))
    }

    @Test
    fun `doing a task again keeps when it was first done`() {
        val task = TaskId("first", "ONE")
        service.complete(id, task)
        flush()
        TestDatabase.dataSource.connection.use { connection ->
            connection.createStatement().use { it.execute("UPDATE player_task SET completed_at = 'epoch'") }
        }

        // As if the server had not known about it
        service.load(mapOf(id to emptySet()))
        service.complete(id, task)
        flush()
        val saved = mutableListOf<Long>()
        TestDatabase.dataSource.connection.use { connection ->
            connection.query("SELECT completed_at FROM player_task") { saved += it.getTimestamp("completed_at").time }
        }
        assertEquals(listOf(0L), saved)
    }

    @Test
    fun `a list can't be registered twice, or hold another list's task`() {
        assertFailsWith<IllegalArgumentException> { service.register(list("first")) }
        assertFailsWith<IllegalArgumentException> {
            service.register(TaskList("third", Message.empty(), Message.empty(), first.tasks))
        }
    }
}
