package net.civhorizons.horizons.aegis.system

import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.DelayedSystem
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import com.hypixel.hytale.server.core.util.EventTitleUtil
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.data.FieldVisits
import net.civhorizons.horizons.aegis.model.ShownField
import net.civhorizons.horizons.aegis.ui.displayName
import net.civhorizons.horizons.aegis.ui.groupName
import java.util.UUID

/**
 * Shows players a title when they walk into a group's Aegis field, or from one into a more protective one.
 */
class AegisEntrySystem(private val service: AegisService) : DelayedSystem<EntityStore>(INTERVAL_SECONDS) {

    private val visits = FieldVisits(RETURN_MILLIS)

    override fun delayedTick(dt: Float, systemIndex: Int, store: Store<EntityStore>) {
        val world = store.externalData.world
        world.playerRefs.forEach { check(it, world, store) }
    }

    @Suppress("ReturnCount")
    private fun check(player: PlayerRef, world: World, store: Store<EntityStore>) {
        val ref = player.reference?.takeIf { it.isValid && it.store === store } ?: return
        // Skip players with a pending teleport
        if (store.getComponent(ref, Teleport.getComponentType()) != null) return
        val transform = store.getComponent(ref, TransformComponent.getComponentType()) ?: return

        val fields = service.shownFields(world, transform.position, player.uuid)
        val areas = fields.mapTo(HashSet()) { it.area }
        val entered = visits.update(player.uuid, world.worldConfig.uuid, areas, System.currentTimeMillis())
        fields.firstOrNull { it.area in entered }?.let { announce(player, it) }
    }

    private val ShownField.area get() = FieldVisits.Area(group, kind)

    private fun announce(player: PlayerRef, field: ShownField) = EventTitleUtil.showEventTitleToPlayer(
        player,
        field.kind.displayName(),
        field.groupName(),
        EventTitleStyle.Default,
        null,
        TITLE_DURATION,
        TITLE_FADE_IN,
        TITLE_FADE_OUT,
    )

    /**
     * Forget a player who has left.
     */
    fun forget(player: UUID) = visits.forget(player)

    private companion object {
        const val INTERVAL_SECONDS = 0.25f

        // How long a player has to be gone before coming back shows the title again
        const val RETURN_MILLIS = 30_000L

        const val TITLE_DURATION = 2.5f
        const val TITLE_FADE_IN = 0.5f
        const val TITLE_FADE_OUT = 1.0f
    }
}
