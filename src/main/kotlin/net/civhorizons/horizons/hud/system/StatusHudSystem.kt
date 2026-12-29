package net.civhorizons.horizons.hud.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.chat.ChatService
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.hud.model.HudStatus.Reinforcing
import net.civhorizons.horizons.hud.ui.StatusHud
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.State
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules
import java.util.UUID

/**
 * Keeps each player's [StatusHud] up to date.
 *
 * It looks every tick rather than being told of changes, because they come from many places: commands, the menu, the
 * inventory, the held item, where they walk, and other players renaming, deleting or removing them from a group.
 */
class StatusHudSystem(
    private val reinforcements: ReinforcementService,
    private val chat: ChatService,
    private val aegis: AegisService,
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
        val hud = player.hudManager.getCustomHud(StatusHud.KEY) as? StatusHud ?: return
        // Between worlds, the old one may be gone from their screen, and updating it then could disconnect them
        if (hud.world != store.externalData.world.name) return
        hud.change(status(store, chunk.getReferenceTo(index), playerRef.uuid))
    }

    private fun status(store: Store<EntityStore>, ref: Ref<EntityStore>, player: UUID): HudStatus {
        val state = reinforcements.players[player]
        return HudStatus(
            reinforcing = reinforcing(store, ref, player, state),
            chatGroup = chat.focusedGroup(player)?.path,
            isBypassOff = !state.bypass,
            field = store.getComponent(ref, TransformComponent.getComponentType())
                ?.let { aegis.shownFields(store.externalData.world, it.position, player).firstOrNull() },
        )
    }

    @Suppress("ReturnCount")
    private fun reinforcing(
        store: Store<EntityStore>,
        ref: Ref<EntityStore>,
        player: UUID,
        state: State,
    ): Reinforcing? {
        val material = when (state.mode) {
            Mode.NONE -> return null
            Mode.INFO -> return Reinforcing(Mode.INFO)
            Mode.FORTIFY -> state.fortifyMaterial
            Mode.REINFORCE -> InventoryComponent.getItemInHand(store, ref)?.itemId
        }?.takeIf { reinforcements.config.material(it) != null }

        return Reinforcing(
            mode = state.mode,
            group = state.group?.let(reinforcements.groupsService::getGroup)
                ?.takeIf { ReinforcementRules.canReinforce(it, player) }?.path,
            material = material,
            count = material?.let { reinforcements.carried(store, ref, it) } ?: 0,
        )
    }
}
