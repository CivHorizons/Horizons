package net.civhorizons.horizons.moderation.model

import java.util.UUID

/**
 * A ban or warning on a player's record.
 */
sealed interface RecordEntry {
    val offense: String?
    val reason: String
    val notes: String?
    val issuer: UUID?
    val createdAt: Long

    /**
     * What the player was given.
     */
    val penalty: Penalty
}

/**
 * Every ban and warning a player has been given, oldest first.
 */
data class PlayerRecord(val bans: List<Ban> = emptyList(), val warnings: List<Warning> = emptyList()) {

    fun activeBans(now: Long): List<Ban> = bans.filter { it.isActive(now) }

    /**
     * The warnings the player hasn't confirmed reading yet, oldest first.
     */
    fun unconfirmedWarnings(): List<Warning> = warnings.filter { it.confirmedAt == null }

    /**
     * Every ban and warning, newest first.
     */
    fun entries(): List<RecordEntry> = (bans + warnings).sortedByDescending { it.createdAt }

    /**
     * The active bans that a new one would take the place of: those it covers and outlasts. Any others keep running
     * beside it.
     *
     * @param expiresAt when the new ban would end, or null for never
     * @return null if the new ban would add nothing to the active ones
     */
    fun replacedBy(scope: BanScope, expiresAt: Long?, now: Long): List<Ban>? {
        val (shorter, asLong) = activeBans(now).partition { it.endsBefore(expiresAt) }
        val addsGame = scope.coversGame && asLong.none { it.scope.coversGame }
        val addsDiscord = scope.coversDiscord && asLong.none { it.scope.coversDiscord }
        return if (addsGame || addsDiscord) shorter.filter { scope.covers(it.scope) } else null
    }

    /**
     * The bans that [ban] took the place of when it was given.
     */
    fun replacedWhenGiven(ban: Ban): List<Ban> = bans.filter {
        it.lift == BanLift(ban.issuer, ban.createdAt, BanLift.REPLACED)
    }
}
