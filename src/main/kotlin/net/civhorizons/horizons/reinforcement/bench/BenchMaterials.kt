package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.builtin.crafting.CraftingPlugin
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.spatial.SpatialResource
import com.hypixel.hytale.math.shape.Box
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.protocol.ItemQuantity
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes
import com.hypixel.hytale.server.core.entity.entities.player.windows.MaterialExtraResourcesSection
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer
import com.hypixel.hytale.server.core.inventory.container.EmptyItemContainer
import com.hypixel.hytale.server.core.inventory.container.ItemContainer
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
import net.civhorizons.horizons.util.worldPosition
import org.joml.Vector3d
import org.joml.Vector3i
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * What a player at a bench can craft with besides what they carry: the contents of the chests around it that they
 * could open. Also whether there is room to upgrade it.
 */
class BenchMaterials(
    private val service: ReinforcementService,
    val bench: PlacedBench,
    private val player: UUID,
) {

    private val section = MaterialExtraResourcesSection()

    val isValid: Boolean get() = section.isValid

    fun invalidate() {
        section.isValid = false
    }

    /**
     * Why the player may not upgrade the bench, which can make it taller, or null if nothing is in the way.
     */
    fun upgradeRefusal(): Message? {
        val space = bench.upgradeSpace()
        return if (service.store.isClear(bench.grid, space)) {
            service.growthRefusal(bench.grid, bench.position, space, player)
        } else {
            reinforcementTranslation("upgrade.blocked")
        }
    }

    /**
     * The materials, searched for again if they are out of date.
     */
    fun current(): MaterialExtraResourcesSection {
        if (!section.isValid) search()
        return section
    }

    /**
     * Search the chests around the bench.
     *
     * @return how many the player can use
     */
    fun search(): Int {
        val chests = chestsAround()
        section.itemContainer =
            if (chests.isEmpty()) EmptyItemContainer.INSTANCE else CombinedItemContainer(*chests.toTypedArray())
        section.setExtraMaterials(count(chests))
        section.isValid = true
        return chests.size
    }

    private fun count(chests: List<ItemContainer>): Array<ItemQuantity> {
        val totals = HashMap<String, ItemQuantity>()
        chests.forEach { chest ->
            chest.forEach { _, stack ->
                if (isMaterial(stack)) {
                    totals.getOrPut(stack.itemId) { ItemQuantity(stack.itemId, 0) }.quantity += stack.quantity
                }
            }
        }
        return totals.values.toTypedArray()
    }

    private fun isMaterial(stack: ItemStack): Boolean {
        val asset = bench.blockType.bench ?: return false
        return CraftingPlugin.isValidUpgradeMaterialForBench(asset, bench.component.tierLevel, stack) ||
            CraftingPlugin.isValidCraftingMaterialForBench(asset, stack)
    }

    /**
     * The closest chests in reach of the bench that the player could open, as far away and as many as the game allows.
     */
    @Suppress("ReturnCount")
    private fun chestsAround(): List<ItemContainer> {
        val grid = bench.grid
        if (grid.isDisposed || !grid.isMainChunkGrid) return emptyList()
        val hitbox = BlockBoundingBoxes.getAssetMap().getAsset(bench.blockType.hitboxTypeIndex) ?: return emptyList()
        val crafting = grid.world.gameplayConfig.craftingConfig
        val reach = Reach(
            bench,
            hitbox.get(bench.rotation).boundingBox,
            crafting.benchMaterialHorizontalChestSearchRadius,
            crafting.benchMaterialVerticalChestSearchRadius,
        )
        return reach.blocks()
            .mapNotNull { chestAt(it, reach) }
            .take(crafting.benchMaterialChestLimit)
            .toList()
    }

    @Suppress("ReturnCount")
    private fun chestAt(ref: Ref<ChunkStore>, reach: Reach): ItemContainer? {
        if (!ref.isValid) return null
        val store = bench.grid.store
        val chest = store.getComponent(ref, ItemContainerBlock.getComponentType()) ?: return null
        val position = positionOf(ref)?.takeIf { it in reach } ?: return null
        val container = BenchChest(chest.itemContainer, bench.grid.world) {
            service.useRefusal(bench.grid, position, player) == null
        }
        return container.takeIf { it.isOpen() }
    }

    @Suppress("ReturnCount")
    private fun positionOf(ref: Ref<ChunkStore>): Vector3i? {
        val store = bench.grid.store
        val info = store.getComponent(ref, BlockModule.BlockStateInfo.getComponentType()) ?: return null
        val section = store.getComponent(info.sectionRef, ChunkSection.getComponentType()) ?: return null
        val index = info.index
        return section.worldPosition(
            ChunkUtil.xFromIndex(index), ChunkUtil.yFromIndex(index), ChunkUtil.zFromIndex(index),
        )
    }

    /**
     * The space around a bench it takes materials from, measured from its edges.
     */
    private class Reach(
        private val bench: PlacedBench,
        private val box: Box,
        private val horizontal: Int,
        private val vertical: Int,
    ) {

        private val x = side(bench.position.x, box.min.x, box.max.x, horizontal)
        private val y = side(bench.position.y, box.min.y, box.max.y, vertical)
        private val z = side(bench.position.z, box.min.z, box.max.z, horizontal)

        operator fun contains(position: Vector3i): Boolean = position.x in x && position.y in y && position.z in z

        /**
         * Every block holding items close enough to be in reach, closest first.
         */
        fun blocks(): Sequence<Ref<ChunkStore>> {
            // Wide enough for a long bench in any rotation
            val extra = max(box.width(), max(box.depth(), box.height())) - 1
            val found = SpatialResource.getThreadLocalReferenceList<ChunkStore>()
            bench.grid.store.getResource(BlockModule.get().itemContainerSpatialResourceType).spatialStructure
                .ordered3DAxis(
                    Vector3d(bench.position),
                    horizontal + extra,
                    vertical + extra,
                    horizontal + extra,
                    found,
                )
            return found.toList().asSequence()
        }

        private fun side(origin: Int, min: Double, max: Double, radius: Int): IntRange =
            origin + floor(min).toInt() - radius..origin + ceil(max).toInt() - 1 + radius
    }

    companion object {
        // Where a bench's window tells the client how many chests it takes from
        const val CHEST_COUNT = "nearbyChestCount"
    }
}
