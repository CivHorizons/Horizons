package net.civhorizons.horizons.tasks.model

import com.hypixel.hytale.server.core.Message

/**
 * What a player is told when they do a task.
 *
 * @param isMajor whether it finished the whole list
 */
class TaskTitle(val primary: Message, val secondary: Message, val isMajor: Boolean)
