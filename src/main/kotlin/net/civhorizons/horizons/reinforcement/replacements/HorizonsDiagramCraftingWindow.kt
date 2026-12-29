package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.crafting.window.DiagramCraftingWindow
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.entity.entities.player.windows.MaterialExtraResourcesSection
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.bench.BenchMaterials

/**
 * The game's window for a bench that crafts from a diagram, with materials from [BenchMaterials].
 */
class HorizonsDiagramCraftingWindow(
    ref: Ref<EntityStore>,
    accessor: ComponentAccessor<EntityStore>,
    private val materials: BenchMaterials,
) : DiagramCraftingWindow(
    ref,
    accessor,
    materials.bench.grid,
    materials.bench.position.x,
    materials.bench.position.y,
    materials.bench.position.z,
    materials.bench.rotation,
    materials.bench.blockType,
    materials.bench.component,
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
