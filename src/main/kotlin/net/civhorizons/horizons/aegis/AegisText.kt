package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-aegis.lang. Pass the key without the file prefix.
 */
fun aegisTranslation(key: String): Message = Message.translation("horizons-aegis.$key")
