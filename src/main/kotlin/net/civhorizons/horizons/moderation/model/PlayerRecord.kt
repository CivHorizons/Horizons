package net.civhorizons.horizons.moderation.model

/**
 * A ban or warning on a player's record.
 */
sealed interface RecordEntry

/**
 * Every ban and warning a player has been given, oldest first.
 */
data class PlayerRecord(val bans: List<Ban> = emptyList(), val warnings: List<Warning> = emptyList()) {

    fun activeBans(now: Long): List<Ban> = bans.filter { it.isActive(now) }
}
