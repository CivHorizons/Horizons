package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.modules.entity.component.DisplayNameComponent
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.entity.damage.Damage
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogDetail
import kotlin.math.floor

/**
 * Sentinels log deaths near them: a player dying, with their killer, and a player killing anything, with what they
 * killed. Both are logged where the victim fell.
 */
class SurveillanceDeathSystem(private val service: SurveillanceService) : DeathSystems.OnDeathSystem() {

    override fun getQuery(): Query<EntityStore> = TransformComponent.getComponentType()

    @Suppress("ReturnCount")
    override fun onComponentAdded(
        ref: Ref<EntityStore>,
        component: DeathComponent,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val transform = store.getComponent(ref, TransformComponent.getComponentType()) ?: return
        val victim = store.getComponent(ref, PlayerRef.getComponentType())
        val killerRef = (component.deathInfo?.source as? Damage.EntitySource)?.ref?.takeIf { it.isValid }
        val killer = killerRef?.let { it.store.getComponent(it, PlayerRef.getComponentType()) }
        if (victim == null && killer == null) return

        val world = store.externalData.world
        val x = floor(transform.position.x).toInt()
        val y = floor(transform.position.y).toInt()
        val z = floor(transform.position.z).toInt()
        if (victim != null) {
            val killerName = killer?.username ?: killerRef?.let { nameOf(it) }
            service.recordAround(world, LogAction.DEATH, victim, x, y, z, killerName)
        }
        if (killer != null && killer.uuid != victim?.uuid) {
            service.recordAround(world, LogAction.KILL, killer, x, y, z, victim?.username ?: nameOf(ref))
        }
    }

    private fun nameOf(ref: Ref<EntityStore>): String? =
        LogDetail.of(ref.store.getComponent(ref, DisplayNameComponent.getComponentType())?.displayName)
}
