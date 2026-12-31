package net.civhorizons.horizons.moderation.model

import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * What a ban keeps a player out of.
 */
enum class BanScope(val coversGame: Boolean, val coversDiscord: Boolean) {
    GAME(coversGame = true, coversDiscord = false),
    DISCORD(coversGame = false, coversDiscord = true),
    GAME_AND_DISCORD(coversGame = true, coversDiscord = true);

    fun covers(other: BanScope): Boolean =
        (coversGame || !other.coversGame) && (coversDiscord || !other.coversDiscord)

    companion object {
        /**
         * The scope that covers exactly these, or null if neither.
         */
        fun of(coversGame: Boolean, coversDiscord: Boolean): BanScope? =
            entries.find { it.coversGame == coversGame && it.coversDiscord == coversDiscord }
    }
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
    override val offense: String?,
    override val reason: String,
    override val notes: String?,
    override val issuer: UUID?,
    override val createdAt: Long,
    val expiresAt: Long?,
    val lift: BanLift? = null,
) : RecordEntry {
    override val penalty: Penalty
        get() = expiresAt?.let { Penalty.TemporaryBan((it - createdAt).milliseconds) } ?: Penalty.PermanentBan

    fun isActive(now: Long): Boolean = lift == null && (expiresAt == null || now < expiresAt)

    /**
     * Whether this ban ends before one that runs until [expiry], or never if null.
     */
    fun endsBefore(expiry: Long?): Boolean = expiresAt != null && (expiry == null || expiresAt < expiry)
}

/**
 * The early end of a ban.
 *
 * @param by the player who lifted it, or null for the server itself or if unknown
 * @param reason why, as shown in the public ban log
 */
data class BanLift(val by: UUID?, val at: Long, val reason: String?) {
    companion object {
        /**
         * The reason given for a ban that a longer one took the place of.
         */
        const val REPLACED = "Replaced by a harsher ban"
    }
}
