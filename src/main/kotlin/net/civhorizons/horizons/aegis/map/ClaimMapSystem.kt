package net.civhorizons.horizons.aegis.map

import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.DelayedSystem
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps the claims on each player's map up to date.
 *
 * It looks every so often rather than being told of changes, because they come from many places: fields going up, down
 * or away, players joining or leaving groups, and groups being moved.
 */
class ClaimMapSystem(
    private val service: AegisService,
    private val map: ClaimMap,
) : DelayedSystem<EntityStore>(INTERVAL_SECONDS) {

    // By world, each of which has its own thread
    private val latest = ConcurrentHashMap<UUID, Latest>()

    override fun delayedTick(dt: Float, systemIndex: Int, store: Store<EntityStore>) {
        val world = store.externalData.world
        val worldId = world.worldConfig.uuid
        val players = world.playerRefs
        if (players.isEmpty()) {
            latest -= worldId
            return
        }
        val claims = service.claims(worldId)
        val shapes = claims.keys.zip(shapes(worldId, claims.values.toList()))
        players.forEach { player ->
            // A group's members belong to its subgroups too, so they always see what is taken out of its land
            val own = shapes.filter { (group) -> group.isMember(player.uuid) }.flatMapTo(HashSet()) { it.second }
            map.show(player, worldId, own)
        }
    }

    /**
     * The shapes of [lands], worked out again only when they differ from last time.
     */
    private fun shapes(world: UUID, lands: List<GroupLand>): List<List<ClaimShape>> {
        latest[world]?.takeIf { it.lands == lands }?.let { return it.shapes }
        return GroupLand.shapes(lands).also { latest[world] = Latest(lands, it) }
    }

    private class Latest(val lands: List<GroupLand>, val shapes: List<List<ClaimShape>>)

    private companion object {
        const val INTERVAL_SECONDS = 1f
    }
}
