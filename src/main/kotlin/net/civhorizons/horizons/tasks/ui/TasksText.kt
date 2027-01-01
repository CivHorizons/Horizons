package net.civhorizons.horizons.tasks.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-tasks.lang. Pass the key without the file prefix.
 */
fun tasksTranslation(key: String): Message = Message.translation("horizons-tasks.$key")
