package net.civhorizons.horizons.world.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-world.lang. Pass the key without the file prefix.
 */
fun worldTranslation(key: String): Message = Message.translation("horizons-world.$key")
