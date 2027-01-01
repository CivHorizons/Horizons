package net.civhorizons.horizons.tasks.ui

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.tasks.model.TaskList

/**
 * A message from horizons-tasks.lang. Pass the key without the file prefix.
 */
fun tasksTranslation(key: String): Message = Message.translation("horizons-tasks.$key")

/**
 * How many tasks of [list] are [done].
 */
fun progressText(done: Int, list: TaskList): Message =
    tasksTranslation("progress").param("done", done).param("total", list.tasks.size)
