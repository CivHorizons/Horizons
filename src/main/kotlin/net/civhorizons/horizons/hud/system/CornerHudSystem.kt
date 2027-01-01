package net.civhorizons.horizons.hud.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.hud.model.Corner
import net.civhorizons.horizons.hud.ui.CornerHud
import net.civhorizons.horizons.menu.data.MenuPrompts
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.tasks.TasksService

/**
 * Keeps each player's [CornerHud] up to date. The welcome ends once they open the menu.
 */
class CornerHudSystem(
    private val prompts: MenuPrompts,
    private val tasks: TasksService,
) : EntityTickingSystem<EntityStore>() {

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
        val player = chunk.getComponent(index, Player.getComponentType()) ?: return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        // Their client can't show it yet
        if (player.isWaitingForClientReady) return
        if (player.pageManager.customPage is BaseMenuPage) prompts.dismiss(playerRef)

        val huds = player.hudManager
        val world = store.externalData.world.name
        val corner = Corner(prompts.isShown(playerRef), tasks.pinnedTask(playerRef.uuid))
        val shown = huds.getCustomHud(CornerHud.KEY) as? CornerHud
        when {
            corner == NOTHING -> if (shown != null) huds.removeCustomHud(playerRef, CornerHud.KEY)
            // One from another world may be gone from their screen, and updating it then could disconnect them
            shown == null || shown.world != world -> huds.addCustomHud(playerRef, CornerHud(playerRef, world, corner))
            else -> shown.change(corner)
        }
    }

    private companion object {
        val NOTHING = Corner()
    }
}
