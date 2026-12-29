package net.civhorizons.horizons.moderation

import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.moderation.data.ModerationRepository
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanLift
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.moderation.model.PlayerRecord
import net.civhorizons.horizons.moderation.model.RecordEntry
import net.civhorizons.horizons.moderation.model.Warning
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Bans and warnings, and everything done with them. Safe to use from any thread.
 *
 * It doesn't check who is asking: callers decide who may ban, and pass them as the issuer, or null for the server
 * itself.
 *
 * @param offenses the standard offenses, by id
 * @param onBan called after a ban is recorded, to put it into effect
 */
class ModerationService(
    private val repository: ModerationRepository,
    private val banWrites: DatabaseWriter.Channel<UUID, Ban>,
    private val warningWrites: DatabaseWriter.Channel<UUID, Warning>,
    val offenses: Map<String, Offense>,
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
     * The bans [player] is under now. There can be more than one, such as one from the game and one from Discord.
     */
    fun getActiveBans(player: UUID, now: Long = System.currentTimeMillis()): List<Ban> =
        getRecord(player).activeBans(now)

    /**
     * The ban keeping [player] out of the game now, if there is one. The longest, if there are several.
     */
    fun getGameBan(player: UUID, now: Long = System.currentTimeMillis()): Ban? =
        getActiveBans(player, now).filter { it.scope.coversGame }.maxByOrNull { it.expiresAt ?: Long.MAX_VALUE }

    /**
     * Every ban keeping someone out of the game now.
     */
    fun getGameBans(now: Long = System.currentTimeMillis()): List<Ban> =
        records.keys.mapNotNull { getGameBan(it, now) }

    /**
     * Give a player one of the standard penalties for an offense: a warning, or a ban as from [ban]. Whoever gives it
     * picks which, weighing how serious it was and what the player did before.
     *
     * Unlike with [ban], the player may already be banned. The new ban replaces shorter ones it fully covers, and runs
     * beside any others. It's refused only if it would add nothing to them.
     *
     * @param username the player's name, if known
     * @param penalty one of the offense's [Offense.penalties]
     * @param reason what they did, as told to the player
     * @param notes for staff only
     * @param scope one of the offense's [Offense.scopes]. A ban needs it if there are several; a warning ignores it.
     * @return the ban or warning
     */
    @Suppress("LongParameterList")
    fun penalize(
        player: UUID,
        username: String?,
        offense: Offense,
        penalty: Penalty,
        reason: String,
        issuer: UUID?,
        notes: String? = null,
        scope: BanScope? = offense.scopes.singleOrNull(),
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<RecordEntry> {
        if (penalty !in offense.penalties) return ModerationResult.Error.NOT_STANDARD

        fun ban(expiresAt: Long?): ModerationResult<Ban> =
            if (scope == null || scope !in offense.scopes) {
                ModerationResult.Error.NOT_STANDARD
            } else {
                giveBan(player, username, scope, reason, issuer, expiresAt, notes, offense, now, ::replaceShorter)
            }

        return when (penalty) {
            Penalty.Warning -> warn(player, username, reason, issuer, notes, offense, now)
            is Penalty.TemporaryBan -> ban(expiresAt = now + penalty.length.inWholeMilliseconds)
            Penalty.PermanentBan -> ban(expiresAt = null)
        }
    }

    /**
     * Ban a player, and remove them from the game if the ban covers it. A player already banned from anything
     * [scope] covers can't be banned from it again: lift that ban first.
     *
     * @param username the player's name, if known
     * @param reason why, as told to the player
     * @param expiresAt when the ban ends by itself, or null for never
     * @param notes for staff only
     * @param offense the standard offense it's for, if any. [penalize] gives its standard penalties.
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
        offense: Offense? = null,
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<Ban> =
        giveBan(player, username, scope, reason, issuer, expiresAt, notes, offense, now) { active, ban ->
            if (active.any { it.scope.overlaps(ban.scope) }) null else emptyList()
        }

    /**
     * Record a ban and put it into effect.
     *
     * @param replaced picks which of the player's active bans the new one replaces, or null to refuse it
     */
    @Suppress("LongParameterList")
    private fun giveBan(
        player: UUID,
        username: String?,
        scope: BanScope,
        reason: String,
        issuer: UUID?,
        expiresAt: Long?,
        notes: String?,
        offense: Offense?,
        now: Long,
        replaced: (active: List<Ban>, ban: Ban) -> List<Ban>?,
    ): ModerationResult<Ban> {
        when {
            reason.isBlank() -> ModerationResult.Error.NO_REASON
            expiresAt != null && expiresAt !in now + 1..LATEST_EXPIRY -> ModerationResult.Error.INVALID_EXPIRY
            else -> null
        }?.let { return it }

        val ban = Ban(
            UUID.randomUUID(), player, username?.storable(), scope, offense?.id, reason.storable(), notes?.storable(),
            issuer, now, expiresAt,
        )
        val result = change(player) { record ->
            val ended = replaced(record.activeBans(now), ban)
                ?: return@change record to ModerationResult.Error.ALREADY_BANNED
            // Before the ones it replaces, so a crash in between can't leave the player with no ban
            banWrites.enqueue(ban.id, ban)
            val bans = record.bans.map {
                if (it !in ended) return@map it
                it.copy(lift = BanLift(issuer, now, REPLACED)).also { lifted -> banWrites.enqueue(lifted.id, lifted) }
            }
            record.copy(bans = bans + ban) to ModerationResult.Success(ban)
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
     * @param offense the standard offense it's for, if any
     */
    @Suppress("LongParameterList")
    fun warn(
        player: UUID,
        username: String?,
        reason: String,
        issuer: UUID?,
        notes: String? = null,
        offense: Offense? = null,
        now: Long = System.currentTimeMillis(),
    ): ModerationResult<Warning> {
        if (reason.isBlank()) return ModerationResult.Error.NO_REASON

        val warning = Warning(
            UUID.randomUUID(), player, username?.storable(), offense?.id, reason.storable(), notes?.storable(), issuer,
            now,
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
         * The lift reason of a ban that a harsher one took the place of.
         */
        const val REPLACED = "Replaced by a harsher ban"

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

/**
 * The [active] bans that [ban] covers and outlasts, or null if they already do everything it would.
 */
private fun replaceShorter(active: List<Ban>, ban: Ban): List<Ban>? {
    val asLong = active.filterNot { ban.outlasts(it) }
    val addsGame = ban.scope.coversGame && asLong.none { it.scope.coversGame }
    val addsDiscord = ban.scope.coversDiscord && asLong.none { it.scope.coversDiscord }
    if (!addsGame && !addsDiscord) return null
    return active.filter { ban.outlasts(it) && ban.scope.covers(it.scope) }
}
