package net.civhorizons.horizons.reinforcement.farming

import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockStateFarmingStageData
import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockTypeFarmingStageData
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.util.spaceGained

// The game's growth stages for crops, which can get taller. A crop waits while a reinforced block is in its way.

/**
 * A stage that turns a plant into another block.
 */
class ReinforcementBlockStage(private val reinforcements: ReinforcementStore) : BlockTypeFarmingStageData() {

    @Suppress("ReturnCount")
    override fun canApply(
        accessor: ComponentAccessor<ChunkStore>,
        sectionRef: Ref<ChunkStore>,
        blockRef: Ref<ChunkStore>,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (!super.canApply(accessor, sectionRef, blockRef, x, y, z)) return false
        val plant = GrowingPlant.of(accessor, sectionRef, blockRef, x, y, z) ?: return true
        return plant.tryBecome(reinforcements) { BlockType.getAssetMap().getAsset(block) }
    }
}

/**
 * A stage that puts a plant in another of its block's states.
 */
class ReinforcementStateStage(private val reinforcements: ReinforcementStore) : BlockStateFarmingStageData() {

    @Suppress("ReturnCount")
    override fun canApply(
        accessor: ComponentAccessor<ChunkStore>,
        sectionRef: Ref<ChunkStore>,
        blockRef: Ref<ChunkStore>,
        x: Int,
        y: Int,
        z: Int,
    ): Boolean {
        if (!super.canApply(accessor, sectionRef, blockRef, x, y, z)) return false
        val plant = GrowingPlant.of(accessor, sectionRef, blockRef, x, y, z) ?: return true
        return plant.tryBecome(reinforcements) { it.getBlockForState(state) }
    }
}

/**
 * Whether the plant can become what [next] makes of its block without covering a reinforced one. If there's no telling
 * yet, it tries again soon.
 */
private fun GrowingPlant.tryBecome(reinforcements: ReinforcementStore, next: (BlockType) -> BlockType?): Boolean =
    tryGrowOver(reinforcements) { grid.spaceGained(position, grid.blockTypeAt(position)?.let(next)) }
