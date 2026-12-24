package net.civhorizons.horizons.menu

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-menu.lang. Pass the key without the file prefix.
 */
fun menuTranslation(key: String): Message = Message.translation("horizons-menu.$key")
