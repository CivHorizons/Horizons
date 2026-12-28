package net.civhorizons.horizons.reinforcement.farming

import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockStateFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockTypeFarmingStageData
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.footprintAt

// The game's growth stages for crops, which can get taller. A crop waits while a reinforced block is in its way.

/**
 * A stage that turns a plant into another block.
 */
class ReinforcementBlockStage(private val reinforcements: ReinforcementStore) : BlockTypeFarmingStageData() {

    override fun canApply(
        accessor: ComponentAccessor<ChunkStore>,
        sectionRef: Ref<ChunkStore>,
        blockRef: Ref<ChunkStore>,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean = super.canApply(accessor, sectionRef, blockRef, x, y, z) &&
        reinforcements.hasRoomFor(GrowingPlant.of(accessor, sectionRef, blockRef, x, y, z)) {
            BlockType.getAssetMap().getAsset(block)
        }

    companion object {
        const val ID = "BlockType"

        fun codec(reinforcements: ReinforcementStore): BuilderCodec<ReinforcementBlockStage> = BuilderCodec.builder(
            ReinforcementBlockStage::class.java,
            { ReinforcementBlockStage(reinforcements) },
            BlockTypeFarmingStageData.CODEC,
        ).build()
    }
}

/**
 * A stage that puts a plant in another of its block's states.
 */
class ReinforcementStateStage(private val reinforcements: ReinforcementStore) : BlockStateFarmingStageData() {

    override fun canApply(
        accessor: ComponentAccessor<ChunkStore>,
        sectionRef: Ref<ChunkStore>,
        blockRef: Ref<ChunkStore>,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean = super.canApply(accessor, sectionRef, blockRef, x, y, z) &&
        reinforcements.hasRoomFor(GrowingPlant.of(accessor, sectionRef, blockRef, x, y, z)) {
            it.getBlockForState(state)
        }

    companion object {
        const val ID = "BlockState"

        fun codec(reinforcements: ReinforcementStore): BuilderCodec<ReinforcementStateStage> = BuilderCodec.builder(
            ReinforcementStateStage::class.java,
            { ReinforcementStateStage(reinforcements) },
            BlockStateFarmingStageData.CODEC,
        ).build()
    }
}

/**
 * Whether [plant] can become what [next] makes of it without covering a reinforced block.
 */
private fun ReinforcementStore.hasRoomFor(plant: GrowingPlant?, next: (BlockType) -> BlockType?): Boolean =
    plant == null || plant.canGrowOver(this) {
        val position = plant.position
        val rotation = plant.grid.blocksAt(position)?.getRotationIndex(position.x, position.y, position.z)
        val grown = plant.grid.blockTypeAt(position)?.let(next)
        if (rotation == null || grown == null) {
            emptySet()
        } else {
            grown.footprint(position, rotation) - plant.grid.footprintAt(position)
        }
    }
