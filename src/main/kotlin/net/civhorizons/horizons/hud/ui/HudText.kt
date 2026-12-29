package net.civhorizons.horizons.hud.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-hud.lang. Pass the key without the file prefix.
 */
fun hudTranslation(key: String): Message = Message.translation("horizons-hud.$key")
