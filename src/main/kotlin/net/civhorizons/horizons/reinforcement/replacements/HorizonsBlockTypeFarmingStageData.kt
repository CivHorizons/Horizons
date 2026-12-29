package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockTypeFarmingStageData
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.farming.GrowingPlant

/**
 * The game's growth stage that turns a plant into another block, which can be taller. The plant waits while a
 * reinforced block is in its way.
 */
class HorizonsBlockTypeFarmingStageData(private val reinforcements: ReinforcementStore) : BlockTypeFarmingStageData() {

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
