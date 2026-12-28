package net.civhorizons.horizons.reinforcement.fluid

import com.hypixel.hytale.assetstore.map.BlockTypeAssetMap
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.server.core.asset.type.blocktick.BlockTickStrategy
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.fluid.DefaultFluidTicker
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.Protection
import org.joml.Vector2i
import org.joml.Vector3i

/**
 * The game's behaviour for water, lava and every other fluid that flows, which washes away plants and other light
 * blocks. Reinforced ones hold it back instead, and so does a [FlowGuard]. Runs on any thread.
 */
class ReinforcementFluidTicker(private val service: ReinforcementService) : DefaultFluidTicker() {

    private val reinforcements: ReinforcementStore get() = service.store

    @Suppress("ReturnCount")
    override fun tick(
        commandBuffer: CommandBuffer<ChunkStore>,
        cachedAccessor: CachedAccessor,
        fluidSection: FluidSection,
        blockSection: BlockSection,
        fluid: Fluid,
        fluidId: Int,
        worldX: Int,
        worldY: Int,
        worldZ: Int,
    ): BlockTickStrategy {
        val blockType = BlockType.getAssetMap().getAsset(blockSection.get(worldX, worldY, worldZ))
        if (blockType != null && breaksBlock(blockType)) {
            when (reinforcements.protectionAt(commandBuffer.externalData, worldX, worldY, worldZ)) {
                Protection.NONE -> Unit
                Protection.LOADING -> return BlockTickStrategy.CONTINUE
                Protection.REINFORCED -> {
                    // Without waking the fluid around it, which would only flow straight back in
                    fluidSection.setFluid(worldX, worldY, worldZ, Fluid.EMPTY_ID, 0)
                    return BlockTickStrategy.SLEEP
                }
            }
        }
        return super.tick(
            commandBuffer, cachedAccessor, fluidSection, blockSection, fluid, fluidId, worldX, worldY, worldZ,
        )
    }

    override fun process(
        world: World,
        tick: Long,
        accessor: Accessor,
        fluidSection: FluidSection,
        blockSection: BlockSection,
        fluid: Fluid,
        fluidId: Int,
        worldX: Int,
        worldY: Int,
        worldZ: Int,
    ): BlockTickStrategy = super.process(
        world, tick, ProtectingAccessor(accessor, world.chunkStore), fluidSection, blockSection, fluid, fluidId,
        worldX, worldY, worldZ,
    )

    @Suppress("ReturnCount")
    override fun spread(
        world: World,
        tick: Long,
        accessor: Accessor,
        fluidSection: FluidSection,
        blockSection: BlockSection,
        fluid: Fluid,
        fluidId: Int,
        fluidLevel: Byte,
        worldX: Int,
        worldY: Int,
        worldZ: Int,
    ): BlockTickStrategy {
        val below = Vector3i(worldX, worldY - 1, worldZ)
        if (service.stopsFlow(world.chunkStore, Vector3i(worldX, worldY, worldZ), below)) {
            val blocksBelow = accessor.getBlockSectionByBlock(below.x, below.y, below.z)
            val fluidsBelow = accessor.getFluidSectionByBlock(below.x, below.y, below.z)
            if (blocksBelow == null || fluidsBelow == null) return BlockTickStrategy.WAIT_FOR_ADJACENT_CHUNK_LOAD
            // It would fall, so it doesn't spread out either. A source resting on another still does, but a flowing
            // fluid, which drains without its source, tops up what flows below.
            val isResting = fluidsBelow.getFluidId(below.x, below.y, below.z) == fluidId && !canDemote()
            val wouldFall = !isResting && canFluidFall(blockSection, blocksBelow, worldX, worldY, worldZ)
            if (wouldFall) return BlockTickStrategy.SLEEP
        }
        return super.spread(
            world, tick, accessor, fluidSection, blockSection, fluid, fluidId, fluidLevel, worldX, worldY, worldZ,
        )
    }

    @Suppress("ReturnCount")
    override fun getSpreadOffsets(
        blockMap: BlockTypeAssetMap<String, BlockType>,
        accessor: Accessor,
        fluidSection: FluidSection,
        blockSection: BlockSection,
        worldX: Int,
        worldY: Int,
        worldZ: Int,
        offsetArray: Array<Vector2i>,
        fluidId: Int,
        maxDropDistance: Int,
    ): Int {
        val chosen = super.getSpreadOffsets(
            blockMap, accessor, fluidSection, blockSection, worldX, worldY, worldZ, offsetArray, fluidId,
            maxDropDistance,
        )
        val grid = (accessor as? ProtectingAccessor)?.grid
        if (grid == null || chosen == SPREAD_NO_CHUNK) return chosen

        val from = Vector3i(worldX, worldY, worldZ)
        val stopped = offsetArray.indices.filter {
            service.stopsFlow(grid, from, Vector3i(from).add(offsetArray[it].x, 0, offsetArray[it].y))
        }
        if (stopped.isEmpty()) return chosen

        // One bit for each direction, or none of them for all
        val nowhere = 1 shl offsetArray.size
        val open = stopped.fold(if (chosen == OFFSET_DROP_NONE) nowhere - 1 else chosen) { bits, direction ->
            bits and (1 shl direction).inv()
        }
        return if (open == 0) nowhere else open
    }

    /**
     * Keeps the stone that forms where two fluids meet from replacing a protected block.
     */
    private inner class ProtectingAccessor(
        private val accessor: Accessor,
        val grid: ChunkStore,
    ) : Accessor {
        override fun getFluidSection(cx: Int, cy: Int, cz: Int): FluidSection? = accessor.getFluidSection(cx, cy, cz)

        override fun getFluidSectionByBlock(bx: Int, by: Int, bz: Int): FluidSection? =
            accessor.getFluidSectionByBlock(bx, by, bz)

        override fun getBlockSection(cx: Int, cy: Int, cz: Int): BlockSection? = accessor.getBlockSection(cx, cy, cz)

        override fun getBlockSectionByBlock(bx: Int, by: Int, bz: Int): BlockSection? =
            accessor.getBlockSectionByBlock(bx, by, bz)

        override fun setTicking(section: BlockSection, x: Int, y: Int, z: Int) = accessor.setTicking(section, x, y, z)

        @Deprecated("Deprecated in the game, but still how it places the stone")
        @Suppress("DEPRECATION", "removal")
        override fun setBlock(x: Int, y: Int, z: Int, blockId: Int) {
            val isEmpty = getBlockSectionByBlock(x, y, z)?.get(x, y, z) == BlockType.EMPTY_ID
            if (isEmpty || reinforcements.protectionAt(grid, x, y, z) == Protection.NONE) {
                accessor.setBlock(x, y, z, blockId)
            }
        }
    }

    companion object {
        const val ID = "Default"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementFluidTicker> = BuilderCodec.builder(
            ReinforcementFluidTicker::class.java,
            { ReinforcementFluidTicker(service) },
            DefaultFluidTicker.CODEC,
        ).build()
    }
}
