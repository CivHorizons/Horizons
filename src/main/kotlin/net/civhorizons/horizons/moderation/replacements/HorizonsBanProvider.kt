package net.civhorizons.horizons.moderation.replacements

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.modules.accesscontrol.provider.BanProvider
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import java.time.Instant
import java.util.UUID
import com.hypixel.hytale.server.core.modules.accesscontrol.ban.Ban as HytaleBan

/**
 * Has Hytale use Horizons' bans instead of `bans.json`: at login, in the asset editor, and in `/ban` and `/unban`.
 * Bans that only cover Discord don't exist here.
 */
class HorizonsBanProvider(private val service: ModerationService) : BanProvider {

    override fun hasBan(uuid: UUID): Boolean = service.getGameBan(uuid) != null

    override fun getBan(uuid: UUID): HytaleBan? = service.getGameBan(uuid)?.toHytale()

    override fun getBans(): Collection<HytaleBan> = service.getGameBans().map { it.toHytale() }

    /**
     * Hytale doesn't pass on the player's name.
     */
    override fun addBan(ban: HytaleBan): Boolean = service.ban(
        player = ban.target,
        username = null,
        scope = BanScope.GAME,
        reason = ban.reason?.ifBlank { null } ?: DEFAULT_REASON,
        issuer = ban.by.takeUnless { it == CONSOLE },
        expiresAt = ban.expiresOn?.toEpochMilli(),
    ) is ModerationResult.Success

    /**
     * Lifts every ban from the game, or the player would still be kept out. Hytale doesn't say who is lifting them.
     * One that also covers Discord is lifted there too.
     */
    override fun removeBan(uuid: UUID): Boolean = service.getActiveBans(uuid)
        .filter { it.scope.coversGame }
        .map { service.unban(uuid, it.id, by = null) }
        .any { it is ModerationResult.Success }

    private companion object {
        const val DEFAULT_REASON = "No reason."
    }
}

/**
 * What a banned player is shown when they're removed or refused. Hytale's own text, as a player who is still
 * connecting doesn't have Horizons' translations.
 */
fun Ban.disconnectMessage(): Message = toHytale().disconnectReason

private fun Ban.toHytale() = HytaleBan(
    player,
    issuer ?: CONSOLE,
    Instant.ofEpochMilli(createdAt),
    expiresAt?.let(Instant::ofEpochMilli),
    reason,
)

/**
 * The id Hytale's console goes by.
 */
private val CONSOLE = UUID(0, 0)
