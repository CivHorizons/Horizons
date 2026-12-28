package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock
import com.hypixel.hytale.builtin.crafting.window.DiagramCraftingWindow
import com.hypixel.hytale.builtin.crafting.window.ProcessingBenchWindow
import com.hypixel.hytale.builtin.crafting.window.SimpleCraftingWindow
import com.hypixel.hytale.builtin.crafting.window.StructuralCraftingWindow
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.window.TierUpgradeAction
import com.hypixel.hytale.protocol.packets.window.WindowAction
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.player.windows.MaterialExtraResourcesSection
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore

// The game's bench windows, each taking its materials from [BenchMaterials]

private const val CHEST_COUNT = "nearbyChestCount"

/**
 * The window of a workbench and most other benches.
 */
class ReinforcementSimpleCraftingWindow(
    private val materials: BenchMaterials,
) : SimpleCraftingWindow(
    materials.bench.grid,
    materials.bench.position.x,
    materials.bench.position.y,
    materials.bench.position.z,
    materials.bench.rotation,
    materials.bench.blockType,
    materials.bench.component,
) {

    private var isUpgrading = false

    override fun onOpen0(ref: Ref<EntityStore>, store: Store<EntityStore>): Boolean {
        val opened = super.onOpen0(ref, store)
        windowData.addProperty(CHEST_COUNT, materials.search())
        return opened
    }

    override fun handleAction(ref: Ref<EntityStore>, store: Store<EntityStore>, action: WindowAction) {
        val refusal = if (action is TierUpgradeAction) materials.upgradeRefusal() else null
        if (refusal != null) {
            store.getComponent(ref, PlayerRef.getComponentType())?.sendMessage(refusal)
            return
        }
        super.handleAction(ref, store, action)
    }

    override fun updateBenchUpgradeJob(percent: Float) {
        isUpgrading = percent > 0f && percent < 1f
        super.updateBenchUpgradeJob(percent)
    }

    /**
     * Why an upgrade that is under way may not finish, or null if it may, or there is none.
     */
    fun upgradeRefusal(): Message? = if (isUpgrading) materials.upgradeRefusal() else null

    override fun getExtraResourcesSection(): MaterialExtraResourcesSection = materials.current()

    override fun isValid(): Boolean = materials.isValid

    override fun invalidateExtraResources() {
        materials.invalidate()
        invalidate()
    }
}

/**
 * The window of a bench that crafts from a diagram.
 */
class ReinforcementDiagramCraftingWindow(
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
        windowData.addProperty(CHEST_COUNT, materials.search())
        return opened
    }

    override fun getExtraResourcesSection(): MaterialExtraResourcesSection = materials.current()

    override fun isValid(): Boolean = materials.isValid

    override fun invalidateExtraResources() {
        materials.invalidate()
        invalidate()
    }
}

/**
 * The window of a builder's bench.
 */
class ReinforcementStructuralCraftingWindow(
    private val materials: BenchMaterials,
) : StructuralCraftingWindow(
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
        windowData.addProperty(CHEST_COUNT, materials.search())
        return opened
    }

    override fun getExtraResourcesSection(): MaterialExtraResourcesSection = materials.current()

    override fun isValid(): Boolean = materials.isValid

    override fun invalidateExtraResources() {
        materials.invalidate()
        invalidate()
    }
}

/**
 * The window of a furnace or another bench that works on its own. Only upgrading it takes materials from chests.
 */
class ReinforcementProcessingWindow(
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
        windowData.addProperty(CHEST_COUNT, materials.search())
        return opened
    }

    override fun getExtraResourcesSection(): MaterialExtraResourcesSection = materials.current()

    override fun isValid(): Boolean = materials.isValid

    override fun invalidateExtraResources() {
        materials.invalidate()
        invalidate()
    }
}
