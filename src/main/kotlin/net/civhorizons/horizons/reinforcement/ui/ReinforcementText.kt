package net.civhorizons.horizons.reinforcement.ui

import com.hypixel.hytale.server.core.Message

/**
 * A message from horizons-reinforcement.lang. Pass the key without the file prefix.
 */
fun reinforcementTranslation(key: String): Message = Message.translation("horizons-reinforcement.$key")
