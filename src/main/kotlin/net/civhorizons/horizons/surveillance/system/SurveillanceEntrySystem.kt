package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.LogAction
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor

/**
 * Notices players walking into and out of the range of Sentries and Sentinels.
 *
 * Walking in alerts the group and is logged by Sentinels; walking out is logged. Members set off neither, but a member
 * in range keeps the block awake.
 */
class SurveillanceEntrySystem(private val service: SurveillanceService) : EntityTickingSystem<EntityStore>() {

    // Skip players with a pending teleport
    private val query: Query<EntityStore> = Query.and(
        Player.getComponentType(),
        PlayerRef.getComponentType(),
        TransformComponent.getComponentType(),
        Query.not(Teleport.getComponentType()),
    )

    /**
     * What a player was in range of at their last check, in [world].
     */
    private class Watch(val world: UUID, var lastCheck: Long, var inside: Map<UUID, SurveillanceService.Found>)

    private val watches = ConcurrentHashMap<UUID, Watch>()

    override fun getQuery(): Query<EntityStore> = query

    @Suppress("ReturnCount")
    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val transform = chunk.getComponent(index, TransformComponent.getComponentType()) ?: return
        val world = store.externalData.world
        val worldId = world.worldConfig.uuid
        val now = System.currentTimeMillis()

        val previous = watches[playerRef.uuid]?.takeIf { it.world == worldId }
        if (previous != null && now - previous.lastCheck < service.config.checkIntervalMs) return

        val x = floor(transform.position.x).toInt()
        val y = floor(transform.position.y).toInt()
        val z = floor(transform.position.z).toInt()
        val current = service.inRange(world, x, y, z).associateBy { it.block.id }
        val before = previous?.inside.orEmpty()

        current.forEach { (id, found) ->
            val group = service.group(found.block)
            if (group != null && !group.deleted && group.isMember(playerRef.uuid)) {
                service.noteMemberVisit(found, now)
            }
            if (id !in before) {
                service.alert(found, playerRef, now)
                service.record(found, LogAction.ENTER, playerRef, x, y, z)
            }
        }
        before.forEach { (id, found) ->
            // Entries of a block removed meanwhile are dropped when saved
            if (id !in current) service.record(found, LogAction.EXIT, playerRef, x, y, z)
        }

        // Moving to another world forgets the old one without logging exits there: it belongs to another thread
        watches[playerRef.uuid] = Watch(worldId, now, current)
    }

    /**
     * Forget a player who has left.
     */
    fun forget(player: UUID) {
        watches.remove(player)
    }
}
