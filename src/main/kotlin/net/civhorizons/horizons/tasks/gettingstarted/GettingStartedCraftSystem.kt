package net.civhorizons.horizons.tasks.gettingstarted

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.CraftRecipeEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.tasks.TasksService

/**
 * Ticks off the tasks for crafting something.
 *
 * The game's PlayerCraftEvent leaves out recipes that take time, which both of these do.
 *
 * @param reinforcements the items that reinforce blocks
 */
class GettingStartedCraftSystem(
    private val tasks: TasksService,
    private val reinforcements: Set<String>,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<CraftRecipeEvent.Post>(CraftRecipeEvent.Post::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: CraftRecipeEvent.Post,
    ) {
        if (event.isCancelled) return
        val player = chunk.getComponent(index, PlayerRef.getComponentType())?.uuid ?: return
        for (output in event.craftedRecipe.outputs.orEmpty()) {
            when (output.itemId) {
                BENCH -> tasks.complete(player, GettingStarted.CRAFT_BENCH)
                in reinforcements -> {
                    // They had a bench to use, such as their group's, so they don't need one of their own
                    tasks.complete(player, GettingStarted.CRAFT_BENCH)
                    tasks.complete(player, GettingStarted.CRAFT_REINFORCEMENT)
                }
            }
        }
    }

    private companion object {
        const val BENCH = "Horizons_Bench_Reinforcement"
    }
}
