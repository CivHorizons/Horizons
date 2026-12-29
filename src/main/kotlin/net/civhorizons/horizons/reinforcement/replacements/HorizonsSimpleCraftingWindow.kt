package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.crafting.window.SimpleCraftingWindow
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.window.TierUpgradeAction
import com.hypixel.hytale.protocol.packets.window.WindowAction
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.player.windows.MaterialExtraResourcesSection
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.bench.BenchMaterials
import net.civhorizons.horizons.util.notifyRefusal

/**
 * The game's window for a workbench and most other benches, with materials from [BenchMaterials].
 */
class HorizonsSimpleCraftingWindow(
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
        windowData.addProperty(BenchMaterials.CHEST_COUNT, materials.search())
        return opened
    }

    override fun handleAction(ref: Ref<EntityStore>, store: Store<EntityStore>, action: WindowAction) {
        val refusal = if (action is TierUpgradeAction) materials.upgradeRefusal() else null
        if (refusal != null) {
            store.getComponent(ref, PlayerRef.getComponentType())?.notifyRefusal(refusal)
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
