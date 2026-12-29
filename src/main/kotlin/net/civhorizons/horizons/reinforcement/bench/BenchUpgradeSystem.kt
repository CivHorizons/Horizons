package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.builtin.crafting.system.PlayerCraftingSystems.CraftingTickingSystem
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.replacements.HorizonsSimpleCraftingWindow
import net.civhorizons.horizons.util.notifyRefusal

/**
 * Closes a bench whose upgrade has had its space taken since it began, which calls the upgrade off. Runs before the
 * game finishes upgrades.
 */
class BenchUpgradeSystem : EntityTickingSystem<EntityStore>() {

    private val query: Query<EntityStore> = Query.and(Player.getComponentType(), PlayerRef.getComponentType())

    override fun getQuery(): Query<EntityStore> = query

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.BEFORE, CraftingTickingSystem::class.java))

    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val player = chunk.getComponent(index, Player.getComponentType()) ?: return
        for (window in player.windowManager.windows) {
            val refusal = (window as? HorizonsSimpleCraftingWindow)?.upgradeRefusal() ?: continue
            chunk.getComponent(index, PlayerRef.getComponentType())?.notifyRefusal(refusal)
            window.close(chunk.getReferenceTo(index), commandBuffer)
        }
    }
}
