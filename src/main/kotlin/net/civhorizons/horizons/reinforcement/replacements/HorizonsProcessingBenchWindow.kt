package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock
import com.hypixel.hytale.builtin.crafting.window.ProcessingBenchWindow
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.entity.entities.player.windows.MaterialExtraResourcesSection
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.bench.BenchMaterials

/**
 * The game's window for a furnace or another bench that works on its own, with materials from [BenchMaterials]. Only
 * upgrading it takes any from chests.
 */
class HorizonsProcessingBenchWindow(
    private val materials: BenchMaterials,
    processing: ProcessingBenchBlock,
) : ProcessingBenchWindow(
    processing,
    materials.bench.component,
    materials.bench.get(BlockModule.BlockStateInfo.getComponentType()),
    materials.bench.grid,
    materials.bench.position.x,
    materials.bench.position.y,
    materials.bench.position.z,
    materials.bench.rotation,
    materials.bench.blockType,
) {

    override fun onOpen0(ref: Ref<EntityStore>, store: Store<EntityStore>): Boolean {
        val opened = super.onOpen0(ref, store)
        windowData.addProperty(BenchMaterials.CHEST_COUNT, materials.search())
        return opened
    }

    override fun getExtraResourcesSection(): MaterialExtraResourcesSection = materials.current()

    override fun isValid(): Boolean = materials.isValid

    override fun invalidateExtraResources() {
        materials.invalidate()
        invalidate()
    }
}
