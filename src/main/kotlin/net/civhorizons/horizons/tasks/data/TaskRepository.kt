package net.civhorizons.horizons.tasks.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.tasks.model.TaskId
import java.sql.Connection
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * A task that a player has done.
 */
data class DoneTask(val player: UUID, val task: TaskId)

/**
 * The id of the task list a player chose to pin, or null if they chose to have none.
 */
data class Pin(val list: String?)

/**
 * Reads the tasks players have done, and the lists they pinned, from Postgres. Writes go through [TaskWriteDomain] and
 * [PinWriteDomain], on the database writer.
 */
class TaskRepository(private val dataSource: DataSource) {

    /**
     * The tasks each player has done, including any that are no longer on a list.
     */
    fun loadAll(): Map<UUID, Set<TaskId>> {
        val result = HashMap<UUID, MutableSet<TaskId>>()
        dataSource.connection.use { connection ->
            connection.query("SELECT player_id, task_list, task FROM player_task") { row ->
                result.getOrPut(row.uuid("player_id"), ::mutableSetOf) +=
                    TaskId(row.getString("task_list"), row.getString("task"))
            }
        }
        return result
    }

    /**
     * What each player chose to pin, which may be a list that no longer exists.
     */
    fun loadPins(): Map<UUID, Pin> {
        val result = HashMap<UUID, Pin>()
        dataSource.connection.use { connection ->
            connection.query("SELECT player_id, task_list FROM player_pinned_task_list") { row ->
                result[row.uuid("player_id")] = Pin(row.getString("task_list"))
            }
        }
        return result
    }
}

/**
 * Saves when players did each task, in epoch milliseconds.
 */
object TaskWriteDomain : WriteDomain<DoneTask, Long> {
    override val name = "tasks"

    override fun flush(connection: Connection, batch: Map<DoneTask, Long>) {
        connection.batch(
            """
            INSERT INTO player_task (player_id, task_list, task, completed_at) VALUES (?, ?, ?, ?)
            ON CONFLICT (player_id, task_list, task) DO NOTHING
            """.trimIndent(),
            batch.entries,
        ) { (done, at) -> arrayOf<Any?>(done.player, done.task.list, done.task.task, Timestamp(at)) }
    }
}

/**
 * Saves which task list each player chose to pin.
 */
object PinWriteDomain : WriteDomain<UUID, Pin> {
    override val name = "pinned task lists"

    override fun flush(connection: Connection, batch: Map<UUID, Pin>) {
        connection.batch(
            """
            INSERT INTO player_pinned_task_list (player_id, task_list) VALUES (?, ?)
            ON CONFLICT (player_id) DO UPDATE SET task_list = excluded.task_list
            """.trimIndent(),
            batch.entries,
        ) { (player, pin) -> arrayOf<Any?>(player, pin.list) }
    }
}
