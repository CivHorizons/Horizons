package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.component.Component
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.footprintAt
import org.joml.Vector3i

/**
 * A bench standing in the world.
 */
class PlacedBench private constructor(
    val grid: ChunkGrid,
    val position: Vector3i,
    val blockType: BlockType,
    val rotation: Int,
    val component: BenchBlock,
    private val ref: Ref<ChunkStore>,
) {

    fun <T : Component<ChunkStore>> get(type: ComponentType<ChunkStore, T>): T? = grid.store.getComponent(ref, type)

    /**
     * Every position the bench would newly cover after its next upgrade.
     */
    fun upgradeSpace(): Set<Vector3i> {
        val upgraded = BenchBlock.getBaseBlockType(blockType).getBlockForState("Tier${component.tierLevel + 1}")
        return upgraded?.footprint(position, rotation).orEmpty() - grid.footprintAt(position)
    }

    companion object {
        /**
         * The bench at [position], or null if there isn't one or it isn't loaded.
         */
        @Suppress("ReturnCount")
        fun at(grid: ChunkGrid, position: Vector3i): PlacedBench? {
            val (x, y, z) = Triple(position.x, position.y, position.z)
            val blocks = grid.blocksAt(position) ?: return null
            val blockType = BlockType.getAssetMap().getAsset(blocks.get(x, y, z)) ?: return null
            val sectionRef = grid.getChunkSectionReferenceAtBlock(x, y, z) ?: return null
            val ref = BlockModule.getBlockEntity(grid.store, sectionRef, x, y, z) ?: return null
            val component = grid.store.getComponent(ref, BenchBlock.getComponentType()) ?: return null
            return PlacedBench(grid, Vector3i(position), blockType, blocks.getRotationIndex(x, y, z), component, ref)
        }
    }
}
