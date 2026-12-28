package net.civhorizons.horizons.reinforcement.farming

import com.hypixel.hytale.builtin.adventure.farming.states.FarmingBlock
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.Protection
import org.joml.Vector3i
import java.time.Duration

/**
 * A plant that is due to grow, and where it stands.
 */
internal class GrowingPlant private constructor(
    private val accessor: ComponentAccessor<ChunkStore>,
    private val blocks: BlockSection,
    val farming: FarmingBlock,
    val grid: ChunkGrid,
    val position: Vector3i,
) {

    /**
     * Whether the plant can grow over whatever is at [changed]. If there's no telling yet, it tries again soon.
     */
    fun canGrowOver(reinforcements: ReinforcementStore, changed: () -> Iterable<Vector3i>): Boolean {
        val own = reinforcements.protectionAt(grid, position.x, position.y, position.z)
        val protection = if (own == Protection.LOADING) own else reinforcements.protectionAt(grid, changed())
        if (protection == Protection.LOADING) tryAgainSoon()
        return protection == Protection.NONE
    }

    /**
     * Try this stage again before long, with the time the plant has already had. The game starts a stage over when the
     * next one can't begin, which would cost a plant all the time it was away whenever its chunk loads.
     */
    private fun tryAgainSoon() {
        val progress = farming.growthProgress
        val lastGrown = farming.lastTickGameTime
        // Once the game is done with it
        (accessor as? CommandBuffer<ChunkStore>)?.run { store ->
            farming.growthProgress = progress
            farming.lastTickGameTime = lastGrown
            val time = store.externalData.world.entityStore.store.getResource(WorldTimeResource.getResourceType())
            blocks.scheduleTick(ChunkUtil.indexBlock(position.x, position.y, position.z), time.gameTime.plus(RETRY))
        }
    }

    companion object {
        // In game time, which is about ten seconds
        private val RETRY = Duration.ofMinutes(5)

        /**
         * The plant at [x], [y], [z] within a section, or null if it isn't one in a world.
         */
        @Suppress("ReturnCount")
        fun of(
            accessor: ComponentAccessor<ChunkStore>,
            sectionRef: Ref<ChunkStore>,
            blockRef: Ref<ChunkStore>,
            x: Int,
            y: Int,
            z: Int,
        ): GrowingPlant? {
            val grid = ChunkGrid.getParentChunkGrid(accessor, sectionRef) ?: return null
            val section = accessor.getComponent(sectionRef, ChunkSection.getComponentType()) ?: return null
            val blocks = accessor.getComponent(sectionRef, BlockSection.getComponentType()) ?: return null
            val farming = accessor.getComponent(blockRef, FarmingBlock.getComponentType()) ?: return null
            val position = Vector3i(
                ChunkUtil.worldCoordFromLocalCoord(section.x, x),
                ChunkUtil.worldCoordFromLocalCoord(section.y, y),
                ChunkUtil.worldCoordFromLocalCoord(section.z, z),
            )
            return GrowingPlant(accessor, blocks, farming, grid, position)
        }
    }
}
