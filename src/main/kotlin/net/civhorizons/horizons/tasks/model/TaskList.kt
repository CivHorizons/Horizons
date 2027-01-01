package net.civhorizons.horizons.tasks.model

import com.hypixel.hytale.server.core.Message

/**
 * A list of things for players to do, shown in the Tasks tab.
 *
 * @param id stable identifier, which progress is saved under
 * @param tasks in the order they are shown
 * @param isPinnedByDefault whether it is on the screen of players who never chose a list to pin
 */
class TaskList(
    val id: String,
    val name: Message,
    val description: Message,
    val tasks: List<Task>,
    val isPinnedByDefault: Boolean = false,
)

/**
 * One thing to do in a [TaskList].
 */
class Task(val id: TaskId, val name: Message, val description: Message)

/**
 * Which task of which list. Both are saved, so changing either makes players do the task again.
 */
data class TaskId(val list: String, val task: String)
