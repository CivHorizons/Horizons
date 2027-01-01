package net.civhorizons.horizons.tasks.system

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
import net.civhorizons.horizons.tasks.model.TaskId

/**
 * Ticks off the tasks for crafting something, of every list.
 *
 * The game's PlayerCraftEvent leaves out recipes that take time, which all of these do.
 *
 * @param tasksByItem the tasks that crafting each item does, by item id
 */
class CraftTaskSystem(
    private val tasks: TasksService,
    private val tasksByItem: Map<String, List<TaskId>>,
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
            tasksByItem[output.itemId].orEmpty().forEach { tasks.complete(player, it) }
        }
    }
}
