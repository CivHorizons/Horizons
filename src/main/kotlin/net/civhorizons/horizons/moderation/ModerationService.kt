package net.civhorizons.horizons.moderation

import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.moderation.data.ModerationRepository
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanLift
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.model.PlayerRecord
import net.civhorizons.horizons.moderation.model.Warning
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Bans and warnings, and everything done with them. Safe to use from any thread.
 *
 * It doesn't check who is asking: callers decide who may ban, and pass them as the issuer, or null for the server
 * itself.
 *
 * @param onBan called after a ban is recorded, to put it into effect
 */
class ModerationService(
    private val repository: ModerationRepository,
    private val banWrites: DatabaseWriter.Channel<UUID, Ban>,
    private val warningWrites: DatabaseWriter.Channel<UUID, Warning>,
    private val onBan: (Ban) -> Unit,
) {

    private val records = ConcurrentHashMap<UUID, PlayerRecord>()

    /**
     * Load every ban and warning from the database, and throw if that fails. Called once while the module sets up.
     *
     * @return how many bans and warnings there are
     */
    fun load(): Pair<Int, Int> {
        val bans = repository.loadBans()
        val warnings = repository.loadWarnings()
        val warningsByPlayer = warnings.groupBy { it.player }
        val bansByPlayer = bans.groupBy { it.player }
        (bansByPlayer.keys + warningsByPlayer.keys).forEach {
            records[it] = PlayerRecord(bansByPlayer[it].orEmpty(), warningsByPlayer[it].orEmpty())
        }
        return bans.size to warnings.size
    }

    /**
     * Every ban and warning [player] has been given, including ones that are over.
     */
    fun getRecord(player: UUID): PlayerRecord = records[player] ?: PlayerRecord()

    /**
     * The bans [player] is under now. There can be two: one from the game and one from Discord.
     */
    fun getActiveBans(player: UUID, now: Long = System.currentTimeMillis()): List<Ban> =
        getRecord(player).activeBans(now)

    /**
     * The ban keeping [player] out of the game now, if there is one.
     */
    fun getGameBan(player: UUID, now: Long = System.currentTimeMillis()): Ban? =
        getActiveBans(player, now).firstOrNull { it.scope.coversGame }

    /**
     * Every ban keeping someone out of the game now.
     */
    fun getGameBans(now: Long = System.currentTimeMillis()): List<Ban> =
        records.keys.mapNotNull { getGameBan(it, now) }

    /**
     * Ban a player, and remove them from the game if the ban covers it. A player already banned from anything
     * [scope] covers can't be banned from it again: lift that ban first.
     *
     * @param username the player's name, if known
     * @param reason why, as told to the player
     * @param expiresAt when the ban ends by itself, or null for never
     * @param notes for staff only
     */
    @Suppress("LongParameterList")
    fun ban(
        player: UUID,
        username: String?,
        scope: BanScope,
        reason: String,
        issuer: UUID?,
        expiresAt: Long? = null,
        notes: String? = null,
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<Ban> {
        when {
            reason.isBlank() -> ModerationResult.Error.NO_REASON
            expiresAt != null && expiresAt !in now + 1..LATEST_EXPIRY -> ModerationResult.Error.INVALID_EXPIRY
            else -> null
        }?.let { return it }

        val ban = Ban(
            UUID.randomUUID(), player, username?.storable(), scope, reason.storable(), notes?.storable(), issuer, now,
            expiresAt,
        )
        val result = change(player) { record ->
            if (record.activeBans(now).any { it.scope.overlaps(scope) }) {
                return@change record to ModerationResult.Error.ALREADY_BANNED
            }
            banWrites.enqueue(ban.id, ban)
            record.copy(bans = record.bans + ban) to ModerationResult.Success(ban)
        }
        if (result is ModerationResult.Success) onBan(ban)
        return result
    }

    /**
     * Lift one of the bans a player is under. It stays on their record.
     *
     * @param by the player lifting it, or null for the server itself or if unknown
     * @return the lifted ban
     */
    fun unban(
        player: UUID,
        ban: UUID,
        by: UUID?,
        reason: String? = null,
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<Ban> = change(player) { record ->
        val active = record.activeBans(now).firstOrNull { it.id == ban }
            ?: return@change record to ModerationResult.Error.NOT_BANNED
        val lifted = active.copy(lift = BanLift(by, now, reason?.storable()))
        banWrites.enqueue(lifted.id, lifted)
        record.copy(bans = record.bans.map { if (it.id == lifted.id) lifted else it }) to
            ModerationResult.Success(lifted)
    }

    /**
     * Put a warning on a player's record. The player isn't told yet (#100).
     *
     * @param username the player's name, if known
     * @param reason why, as told to the player
     * @param notes for staff only
     */
    fun warn(
        player: UUID,
        username: String?,
        reason: String,
        issuer: UUID?,
        notes: String? = null,
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<Warning> {
        if (reason.isBlank()) return ModerationResult.Error.NO_REASON

        val warning = Warning(
            UUID.randomUUID(), player, username?.storable(), reason.storable(), notes?.storable(), issuer, now,
        )
        return change(player) { record ->
            warningWrites.enqueue(warning.id, warning)
            record.copy(warnings = record.warnings + warning) to ModerationResult.Success(warning)
        }
    }

    /**
     * Change a player's record, one change at a time, so two bans at once can't both succeed. Changes are enqueued
     * inside [action], so they are saved in the order they happened.
     */
    private fun <T> change(
        player: UUID,
        action: (PlayerRecord) -> Pair<PlayerRecord, ModerationResult<T>>,
    ): ModerationResult<T> {
        lateinit var result: ModerationResult<T>
        records.compute(player) { _, record ->
            val (changed, outcome) = action(record ?: PlayerRecord())
            result = outcome
            changed.takeUnless { it.bans.isEmpty() && it.warnings.isEmpty() }
        }
        return result
    }

    private companion object {
        /**
         * The end of the year 9999. Postgres rejects times too far beyond it, which would lose the ban at the next
         * restart.
         */
        const val LATEST_EXPIRY = 253_402_300_799_999L

        /**
         * This text without the one character Postgres can't store, which would lose the record at the next restart.
         */
        fun String.storable(): String = replace("\u0000", "")
    }
}
