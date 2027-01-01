package net.civhorizons.horizons.groups.listener

import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.groups.GroupsService
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Hides players outside a player's groups on their map and compass, from before they join a world.
 */
class MapVisibilityListener(private val groupsService: GroupsService) {

    private class Seen(val revision: Long, val players: Set<UUID>)

    fun onPlayerConnect(event: PlayerConnectEvent) {
        val viewer = event.playerRef
        val isHidden = hiddenFrom(viewer.uuid)
        viewer.worldMapTracker.setPlayerMapFilter { isHidden(it.uuid) }
    }

    /**
     * A check for whether a player must not be shown to [viewer]. It never throws, since that would stop the map for
     * the whole world: if it can't tell, the player is hidden.
     *
     * Hytale asks about every other player in the world ten times a second, so the answer is kept until a group
     * changes.
     */
    @Suppress("TooGenericExceptionCaught")
    internal fun hiddenFrom(viewer: UUID): (UUID) -> Boolean {
        // Each world has its own map thread, and the viewer can change worlds
        val lastSeen = AtomicReference<Seen>()
        return { player ->
            try {
                player !in seenBy(viewer, lastSeen)
            } catch (e: Exception) {
                GroupsModule.LOGGER.atSevere().atMostEvery(1, TimeUnit.MINUTES).withCause(e)
                    .log("Couldn't tell who %s sees on the map, so players are hidden", viewer)
                true
            }
        }
    }

    private fun seenBy(viewer: UUID, lastSeen: AtomicReference<Seen>): Set<UUID> {
        // Read first, so a change made meanwhile is picked up next time
        val revision = groupsService.revision
        lastSeen.get()?.takeIf { it.revision == revision }?.let { return it.players }
        return groupsService.getMembersSeenBy(viewer).also { lastSeen.set(Seen(revision, it)) }
    }
}
