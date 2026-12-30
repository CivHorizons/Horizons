package net.civhorizons.horizons.discord.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-discord.lang. Pass the key without the file prefix.
 */
fun discordTranslation(key: String): Message = Message.translation("horizons-discord.$key")
