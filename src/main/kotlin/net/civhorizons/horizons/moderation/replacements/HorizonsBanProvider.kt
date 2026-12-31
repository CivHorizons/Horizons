package net.civhorizons.horizons.moderation.replacements

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.modules.accesscontrol.provider.BanProvider
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import java.time.Instant
import java.util.Optional
import java.util.UUID
import java.util.concurrent.CompletableFuture
import com.hypixel.hytale.server.core.modules.accesscontrol.ban.Ban as HytaleBan

/**
 * Has Hytale use Horizons' bans instead of `bans.json`: at login, in the asset editor, and in `/ban` and `/unban`.
 * Bans that only cover Discord don't exist here.
 *
 * @param notice what a banned player is shown
 */
class HorizonsBanProvider(
    private val service: ModerationService,
    private val notice: (Ban) -> Message,
) : BanProvider {

    override fun hasBan(uuid: UUID): Boolean = service.getGameBan(uuid) != null

    override fun getBan(uuid: UUID): HytaleBan? = service.getGameBan(uuid)?.toHytale()

    override fun getDisconnectReason(uuid: UUID): CompletableFuture<Optional<Message>> =
        CompletableFuture.completedFuture(Optional.ofNullable(service.getGameBan(uuid)?.let(notice)))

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
