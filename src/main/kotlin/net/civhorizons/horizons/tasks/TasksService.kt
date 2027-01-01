package net.civhorizons.horizons.tasks

import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.tasks.data.DoneTask
import net.civhorizons.horizons.tasks.data.Pin
import net.civhorizons.horizons.tasks.data.TaskTitles
import net.civhorizons.horizons.tasks.model.PinnedTask
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.model.TaskList
import net.civhorizons.horizons.tasks.model.TaskTitle
import net.civhorizons.horizons.tasks.ui.TasksPage
import net.civhorizons.horizons.tasks.ui.tasksTranslation
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The task lists, how far each player is through them, and which one each keeps on their screen.
 *
 * Lists are registered during setup. Everything else can be called from any thread.
 *
 * @param online finds a player who is on the server
 */
class TasksService(
    private val writes: DatabaseWriter.Channel<DoneTask, Long>,
    private val pinWrites: DatabaseWriter.Channel<UUID, Pin>,
    private val online: (UUID) -> PlayerRef?,
) {
    private val registered = LinkedHashMap<String, TaskList>()

    private val done = ConcurrentHashMap<UUID, Set<TaskId>>()

    // Only of players who chose one, or chose to have none
    private val pins = ConcurrentHashMap<UUID, Pin>()

    val titles = TaskTitles()

    /**
     * Every list, in the order they were registered.
     */
    val lists: Collection<TaskList> get() = registered.values

    fun register(list: TaskList) {
        require(list.id !in registered) { "Task list ${list.id} is already registered" }
        require(list.tasks.all { it.id.list == list.id }) { "Task list ${list.id} has a task of another list" }
        registered[list.id] = list
    }

    fun load(loaded: Map<UUID, Set<TaskId>>, loadedPins: Map<UUID, Pin> = emptyMap()) {
        done.putAll(loaded)
        pins.putAll(loadedPins)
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
        val isFinished = list.tasks.all { it.id in done }
        titles.add(
            playerRef,
            if (isFinished) TaskTitle(list.name, tasksTranslation("title.list"), isMajor = true)
            else TaskTitle(task.name, tasksTranslation("title.task"), isMajor = false),
        )
        // They may be leaving, which nothing would tell us again
        if (!playerRef.packetHandler.stillActive()) titles.forget(playerRef)
        TasksPage.refreshFor(playerRef)
    }

    fun isPinned(player: UUID, list: TaskList): Boolean = pinned(player) == list

    private fun pinned(player: UUID): TaskList? {
        val pin = pins[player] ?: return lists.find { it.isPinnedByDefault }
        return pin.list?.let(registered::get)
    }

    /**
     * Keep [list] on [player]'s screen, in place of any other, or none if it's null.
     */
    fun pin(player: UUID, list: TaskList?) {
        pins.compute(player) { _, _ ->
            // Saved while the map holds the player, so two changes can't be saved in the wrong order
            Pin(list?.id).also { pinWrites.enqueue(player, it) }
        }
    }

    /**
     * What [player] has to do next on the list on their screen, or null if there is nothing.
     */
    fun pinnedTask(player: UUID): PinnedTask? {
        val list = pinned(player) ?: return null
        return list.tasks.find { !isDone(player, it.id) }?.let { PinnedTask(list, it, countDone(player, list)) }
    }
}
