package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.adventure.farming.config.stages.BlockStateFarmingStageData
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.farming.GrowingPlant

/**
 * The game's growth stage that puts a plant in another of its block's states, which can be taller. The plant waits
 * while a reinforced block is in its way.
 */
class HorizonsBlockStateFarmingStageData(
    private val reinforcements: ReinforcementStore,
) : BlockStateFarmingStageData() {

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
