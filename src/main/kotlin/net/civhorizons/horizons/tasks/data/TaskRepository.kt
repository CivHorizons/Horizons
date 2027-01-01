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
 * Reads the tasks players have done from Postgres. Writes go through [TaskWriteDomain], on the database writer.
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
