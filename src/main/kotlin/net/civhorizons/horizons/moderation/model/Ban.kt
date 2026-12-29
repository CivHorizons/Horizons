package net.civhorizons.horizons.moderation.model

import java.util.UUID

/**
 * What a ban keeps a player out of.
 */
enum class BanScope(val coversGame: Boolean, val coversDiscord: Boolean) {
    GAME(coversGame = true, coversDiscord = false),
    DISCORD(coversGame = false, coversDiscord = true),
    GAME_AND_DISCORD(coversGame = true, coversDiscord = true);

    fun covers(other: BanScope): Boolean =
        (coversGame || !other.coversGame) && (coversDiscord || !other.coversDiscord)

    fun overlaps(other: BanScope): Boolean =
        coversGame && other.coversGame || coversDiscord && other.coversDiscord
}

/**
 * A ban given to a player, past or present.
 *
 * @param username the player's name when they were banned, if known
 * @param offense the id of the standard offense it's for, or null if it isn't for one. It may no longer exist.
 * @param reason why, as told to the player
 * @param notes for staff only, never shown to the player
 * @param issuer the player who gave the ban, or null for the server itself
 * @param expiresAt when the ban ends by itself, or null if it never does
 * @param lift how staff ended the ban, or null if they haven't
 */
data class Ban(
    val id: UUID,
    val player: UUID,
    val username: String?,
    val scope: BanScope,
    val offense: String?,
    val reason: String,
    val notes: String?,
    val issuer: UUID?,
    val createdAt: Long,
    val expiresAt: Long?,
    val lift: BanLift? = null,
) : RecordEntry {
    fun isActive(now: Long): Boolean = lift == null && (expiresAt == null || now < expiresAt)

    /**
     * Whether this ban ends later than [other], if neither is lifted.
     */
    fun outlasts(other: Ban): Boolean =
        other.expiresAt != null && (expiresAt == null || expiresAt > other.expiresAt)
}

/**
 * The early end of a ban.
 *
 * @param by the player who lifted it, or null for the server itself or if unknown
 */
data class BanLift(val by: UUID?, val at: Long, val reason: String?)
