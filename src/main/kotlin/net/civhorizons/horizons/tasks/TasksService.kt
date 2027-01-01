package net.civhorizons.horizons.tasks

import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.tasks.data.DoneTask
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.model.TaskList
import net.civhorizons.horizons.tasks.ui.TasksPage
import net.civhorizons.horizons.tasks.ui.tasksTranslation
import net.civhorizons.horizons.util.notify
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The task lists, and how far each player is through them.
 *
 * Lists are registered during setup. Everything else can be called from any thread.
 *
 * @param online finds a player who is on the server
 */
class TasksService(
    private val writes: DatabaseWriter.Channel<DoneTask, Long>,
    private val online: (UUID) -> PlayerRef?,
) {
    private val registered = LinkedHashMap<String, TaskList>()

    private val done = ConcurrentHashMap<UUID, Set<TaskId>>()

    /**
     * Every list, in the order they were registered.
     */
    val lists: Collection<TaskList> get() = registered.values

    fun register(list: TaskList) {
        require(list.id !in registered) { "Task list ${list.id} is already registered" }
        require(list.tasks.all { it.id.list == list.id }) { "Task list ${list.id} has a task of another list" }
        registered[list.id] = list
    }

    fun load(loaded: Map<UUID, Set<TaskId>>) {
        done.putAll(loaded)
    }

    fun isDone(player: UUID, task: TaskId): Boolean = task in done[player].orEmpty()

    fun countDone(player: UUID, list: TaskList): Int = list.tasks.count { isDone(player, it.id) }

    fun isFinished(player: UUID, list: TaskList): Boolean = countDone(player, list) == list.tasks.size

    /**
     * Record that [player] has done [task], and tell them if they are online. Does nothing if they already had.
     */
    fun complete(player: UUID, task: TaskId) {
        // Most of what players do is something they have done before
        if (isDone(player, task)) return
        var isNew = false
        val now = done.compute(player) { _, before ->
            isNew = task !in before.orEmpty()
            before.orEmpty() + task
        }.orEmpty()
        if (!isNew) return
        writes.enqueue(DoneTask(player, task), System.currentTimeMillis())
        announce(player, task, now)
    }

    private fun announce(player: UUID, id: TaskId, done: Set<TaskId>) {
        val list = registered[id.list]
        val task = list?.tasks?.find { it.id == id }
        val playerRef = online(player)
        if (task == null || playerRef == null) return
        playerRef.notify(
            tasksTranslation("notify.task").param("task", task.name),
            NotificationStyle.Success,
            tag = "$id",
        )
        if (list.tasks.all { it.id in done }) {
            playerRef.notify(tasksTranslation("notify.list").param("list", list.name), NotificationStyle.Success)
        }
        TasksPage.refreshFor(playerRef)
    }
}
