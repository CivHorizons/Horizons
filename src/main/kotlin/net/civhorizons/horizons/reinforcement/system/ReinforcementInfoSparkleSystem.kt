package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.protocol.Color
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.reinforcement.ReinforcementEffects
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import org.joml.Vector3d
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * While a player is in info mode, the reinforced blocks around them twinkle with stars: in the material's color if
 * they can access the block's group, otherwise in the foreign color.
 */
class ReinforcementInfoSparkleSystem(
    private val service: ReinforcementService,
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
) : EntityTickingSystem<EntityStore>() {

    private val query: Query<EntityStore> = Query.and(
        PlayerRef.getComponentType(),
        TransformComponent.getComponentType(),
    )

    // When each player's sparkles were last sent
    private val lastSent = ConcurrentHashMap<UUID, Long>()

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
        if (!service.config.effectsEnabled || service.players[playerRef.uuid].mode != Mode.INFO) return

        val now = System.currentTimeMillis()
        val last = lastSent[playerRef.uuid]
        if (last != null && now - last < REFRESH_MS) return
        lastSent[playerRef.uuid] = now

        val grid = store.externalData.world.chunkStore
        val nearby = collect(grid, transform.position, service.config.infoRadius)
            .sortedBy { it.distanceSquared }
            .take(service.config.infoMaxBlocks)
        draw(playerRef, nearby)
    }

    fun forget(uuid: UUID) {
        lastSent.remove(uuid)
    }

    private class Found(
        val x: Int,
        val y: Int,
        val z: Int,
        val distanceSquared: Double,
        val reinforcement: BlockReinforcement,
    )

    private fun collect(grid: ChunkGrid, position: Vector3d, radius: Int): List<Found> {
        val found = ArrayList<Found>()
        val r = radius.toDouble()
        val xs = ChunkUtil.chunkCoordinate(position.x - r)..ChunkUtil.chunkCoordinate(position.x + r)
        val ys = ChunkUtil.chunkCoordinate(position.y - r)..ChunkUtil.chunkCoordinate(position.y + r)
        val zs = ChunkUtil.chunkCoordinate(position.z - r)..ChunkUtil.chunkCoordinate(position.z + r)
        for (cx in xs) for (cy in ys) for (cz in zs) collectSection(grid, cx, cy, cz, position, r * r, found)
        return found
    }

    /**
     * Add the reinforced blocks of one loaded section that lie within the radius.
     */
    @Suppress("LongParameterList", "ReturnCount")
    private fun collectSection(
        grid: ChunkGrid,
        cx: Int,
        cy: Int,
        cz: Int,
        position: Vector3d,
        radiusSquared: Double,
        found: MutableList<Found>,
    ) {
        val sectionRef = grid.getChunkSectionReference(cx, cy, cz)?.takeIf { it.isValid } ?: return
        val section = grid.store.getComponent(sectionRef, sectionType)?.takeUnless { it.isEmpty() } ?: return
        val blocks = grid.store.getComponent(sectionRef, BlockSection.getComponentType()) ?: return

        section.forEach { blockIndex, reinforcement ->
            // Left behind by a block removed out of our sight; the store drops it when it's next read
            if (blocks.get(blockIndex) == BlockType.EMPTY_ID) return@forEach
            val x = (cx shl ChunkUtil.BITS) + ChunkUtil.xFromIndex(blockIndex)
            val y = (cy shl ChunkUtil.BITS) + ChunkUtil.yFromIndex(blockIndex)
            val z = (cz shl ChunkUtil.BITS) + ChunkUtil.zFromIndex(blockIndex)
            val distanceSquared = position.distanceSquared(x + HALF, y + HALF, z + HALF)
            if (distanceSquared <= radiusSquared) found += Found(x, y, z, distanceSquared, reinforcement)
        }
    }

    private fun draw(playerRef: PlayerRef, blocks: List<Found>) {
        val config = service.config
        val foreign = ReinforcementEffects.colorOf(config.foreignParticleColor)
        val materialColors = HashMap<String, Color>()
        val groups = HashMap<UUID, GroupComponent?>()

        blocks.forEach { block ->
            val r = block.reinforcement
            val group = groups.getOrPut(r.group) { service.groupsApi.getGroup(r.group) }
            val color = if (ReinforcementRules.canAccess(group, playerRef.uuid)) {
                materialColors.getOrPut(r.material) { ReinforcementEffects.colorOf(config.particleColor(r.material)) }
            } else {
                foreign
            }
            ReinforcementEffects.sparkle(playerRef, block.x, block.y, block.z, color)
        }
    }

    private companion object {
        const val REFRESH_MS = 1000L
        const val HALF = 0.5
    }
}
