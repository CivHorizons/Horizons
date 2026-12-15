package net.civhorizons.horizons.world.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import com.hypixel.hytale.server.core.util.EventTitleUtil
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldSound
import net.civhorizons.horizons.world.worldTranslation
import org.joml.Vector3d
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

/**
 * Keeps players inside a circular border centred on 0,0
 */
class WorldBorderSystem(private val config: () -> WorldConfig) : EntityTickingSystem<EntityStore>() {

    // Skip players with a pending teleport
    private val query: Query<EntityStore> = Query.and(
        Player.getComponentType(),
        PlayerRef.getComponentType(),
        TransformComponent.getComponentType(),
        HeadRotation.getComponentType(),
        Query.not(Teleport.getComponentType()),
    )

    private val pushSound = WorldSound(PUSH_SOUND_ID)

    // When each player was last told about the border
    private val lastWarned = ConcurrentHashMap<UUID, Long>()

    override fun getQuery(): Query<EntityStore> = query

    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val config = config()
        val transform = chunk.getComponent(index, TransformComponent.getComponentType())
        val headRotation = chunk.getComponent(index, HeadRotation.getComponentType())
        if (!config.borderEnabled || transform == null || headRotation == null) return

        val target = clampInside(transform.position, config.borderRadius.toDouble()) ?: return

        val teleport = Teleport.createExact(target, transform.rotation, headRotation.rotation)
        commandBuffer.addComponent(chunk.getReferenceTo(index), Teleport.getComponentType(), teleport)

        chunk.getComponent(index, PlayerRef.getComponentType())?.let(::warn)
    }

    /**
     * Forget a player who has left.
     */
    fun forget(uuid: UUID) {
        lastWarned.remove(uuid)
    }

    private fun warn(playerRef: PlayerRef) {
        val now = System.currentTimeMillis()
        val last = lastWarned[playerRef.uuid]
        if (last != null && now - last < WARN_COOLDOWN_MS) return
        lastWarned[playerRef.uuid] = now

        pushSound.index()?.let { SoundUtil.playSoundEvent2dToPlayer(playerRef, it, SoundCategory.SFX) }
        EventTitleUtil.showEventTitleToPlayer(
            playerRef,
            worldTranslation("border.title"),
            worldTranslation("border.subtitle"),
            false,
            EventTitleUtil.DEFAULT_ZONE,
            TITLE_DURATION,
            TITLE_FADE_IN,
            TITLE_FADE_OUT,
        )
    }

    /**
     * Where to put a player at [position] so they are back inside [radius], or null if they already are.
     */
    private fun clampInside(position: Vector3d, radius: Double): Vector3d? {
        val distanceSquared = position.x * position.x + position.z * position.z
        if (distanceSquared <= radius * radius) return null

        // Pull back slightly inside the edge
        val scale = (radius - EDGE_INSET).coerceAtLeast(0.0) / sqrt(distanceSquared)
        return Vector3d(position.x * scale, position.y, position.z * scale)
    }

    companion object {
        private const val EDGE_INSET = 0.5

        private const val PUSH_SOUND_ID = "SFX_Horizons_World_Border_Push"
        private const val WARN_COOLDOWN_MS = 5000L

        // Shorter than the defaults (4s with 1.5s fade)
        private const val TITLE_DURATION = 2.5f
        private const val TITLE_FADE_IN = 0.5f
        private const val TITLE_FADE_OUT = 1.0f
    }
}
