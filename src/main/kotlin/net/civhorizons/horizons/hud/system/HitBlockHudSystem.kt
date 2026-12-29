package net.civhorizons.horizons.hud.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.hud.model.HitBlock
import net.civhorizons.horizons.hud.ui.HitBlockHud
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.data.RecentHits.Hit
import java.util.UUID

/**
 * Shows each player the [HitBlockHud] while they hit a block, and takes it away shortly after they stop.
 *
 * It looks once a tick, so a swing that hits several blocks at once only sends the last of them.
 */
class HitBlockHudSystem(private val reinforcements: ReinforcementService) : EntityTickingSystem<EntityStore>() {

    private val query: Query<EntityStore> = Query.and(Player.getComponentType(), PlayerRef.getComponentType())

    override fun getQuery(): Query<EntityStore> = query

    @Suppress("ReturnCount")
    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val huds = chunk.getComponent(index, Player.getComponentType())?.hudManager ?: return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val world = store.externalData.world.name
        val shown = huds.getCustomHud(HitBlockHud.KEY) as? HitBlockHud
        val hit = reinforcements.hits.current(playerRef.uuid, world)
        when {
            hit == null -> if (shown != null) huds.removeCustomHud(playerRef, HitBlockHud.KEY)
            // One from another world may be gone from their screen, and updating it then could disconnect them
            shown == null || shown.world != world ->
                huds.addCustomHud(playerRef, HitBlockHud(playerRef, world, describe(hit, playerRef.uuid)))
            else -> shown.change(describe(hit, playerRef.uuid))
        }
    }

    private fun describe(hit: Hit, player: UUID) = HitBlock(
        hit.reinforcement?.let {
            HitBlock.Reinforcement(
                group = reinforcements.groupsService.getGroup(it.group)
                    ?.takeIf { group -> group.isMember(player) }?.path,
                material = it.material,
                strength = it.health,
                maxStrength = it.maxHealth,
            )
        },
    )
}
