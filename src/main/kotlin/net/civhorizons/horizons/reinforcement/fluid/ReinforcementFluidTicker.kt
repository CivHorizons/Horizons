package net.civhorizons.horizons.reinforcement.fluid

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
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.Protection

/**
 * The game's behaviour for water, lava and every other fluid that flows, which washes away plants and other light
 * blocks. Reinforced ones hold it back instead. Runs on any thread.
 */
class ReinforcementFluidTicker(private val reinforcements: ReinforcementStore) : DefaultFluidTicker() {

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

    /**
     * Keeps the stone that forms where two fluids meet from replacing a protected block.
     */
    private inner class ProtectingAccessor(
        private val accessor: Accessor,
        private val grid: ChunkStore,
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

        fun codec(reinforcements: ReinforcementStore): BuilderCodec<ReinforcementFluidTicker> = BuilderCodec.builder(
            ReinforcementFluidTicker::class.java,
            { ReinforcementFluidTicker(reinforcements) },
            DefaultFluidTicker.CODEC,
        ).build()
    }
}
