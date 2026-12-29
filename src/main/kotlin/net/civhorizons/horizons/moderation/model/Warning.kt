package net.civhorizons.horizons.moderation.model

import java.util.UUID

/**
 * A warning given to a player.
 *
 * @param username the player's name when they were warned, if known
 * @param offense the id of the standard offense it's for, or null if it isn't for one. It may no longer exist.
 * @param reason why, as told to the player
 * @param notes for staff only, never shown to the player
 * @param issuer the player who gave the warning, or null for the server itself
 */
data class Warning(
    val id: UUID,
    val player: UUID,
    val username: String?,
    val offense: String?,
    val reason: String,
    val notes: String?,
    val issuer: UUID?,
    val createdAt: Long,
) : RecordEntry
