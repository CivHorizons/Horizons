package net.civhorizons.horizons.reinforcement.fluid

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.server.core.asset.type.blocktick.BlockTickStrategy
import com.hypixel.hytale.server.core.asset.type.fluid.FireFluidTicker
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.Protection

/**
 * The game's behaviour for fire, which is a fluid inside the block it burns. It goes out on a reinforced block, without
 * spreading from it. Runs on any thread.
 */
class ReinforcementFireTicker(private val reinforcements: ReinforcementStore) : FireFluidTicker() {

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
    ): BlockTickStrategy = when (reinforcements.protectionAt(world.chunkStore, worldX, worldY, worldZ)) {
        Protection.NONE -> super.process(
            world, tick, accessor, fluidSection, blockSection, fluid, fluidId, worldX, worldY, worldZ,
        )
        Protection.LOADING -> BlockTickStrategy.CONTINUE
        Protection.REINFORCED -> {
            fluidSection.setFluid(worldX, worldY, worldZ, Fluid.EMPTY_ID, 0)
            BlockTickStrategy.SLEEP
        }
    }

    companion object {
        const val ID = "Fire"

        fun codec(reinforcements: ReinforcementStore): BuilderCodec<ReinforcementFireTicker> = BuilderCodec.builder(
            ReinforcementFireTicker::class.java,
            { ReinforcementFireTicker(reinforcements) },
            FireFluidTicker.CODEC,
        ).build()
    }
}
