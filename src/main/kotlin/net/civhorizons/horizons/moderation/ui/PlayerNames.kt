package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.auth.ServerAuthManager
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.player.PlayerService
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * A player on the moderation pages.
 *
 * @param name their name, or null if it isn't known
 */
data class Subject(val id: UUID, val name: String?)

/**
 * Finds players by name, and names by player, whether or not they are online.
 */
class PlayerNames(private val players: PlayerService, private val moderation: ModerationService) {

    /**
     * The name of [id] now, or else when they were last seen, or else on their record.
     */
    fun find(id: UUID): Subject = Subject(id, name(id))

    private fun name(id: UUID): String? {
        val record = moderation.getRecord(id)
        return Universe.get().getPlayer(id)?.username
            ?: players[id]?.username
            ?: record.bans.lastOrNull { it.username != null }?.username
            ?: record.warnings.lastOrNull { it.username != null }?.username
    }

    fun isOnline(id: UUID): Boolean = Universe.get().getPlayer(id) != null

    fun online(): List<Subject> = Universe.get().players.map { Subject(it.uuid, it.username) }

    /**
     * Everyone who has joined and whose name contains [text], by name.
     */
    fun search(text: String): List<Subject> = players.search(text).map { Subject(it.id, it.username) }

    /**
     * Ask Hytale for the player called exactly [name]. Null if there is none, or if asking failed: Hytale doesn't say
     * which. Doesn't complete on a world thread.
     */
    fun lookUp(name: String): CompletableFuture<Subject?> {
        val auth = ServerAuthManager.getInstance()
        val token = auth.sessionToken ?: return CompletableFuture.completedFuture(null)
        return auth.profileServiceClient.getProfileByUsernameAsync(name, token)
            .thenApply { profile -> profile?.let { Subject(it.uuid, it.username) } }
    }
}
