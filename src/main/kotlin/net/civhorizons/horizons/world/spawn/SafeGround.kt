package net.civhorizons.horizons.world.spawn

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.protocol.BlockMaterial
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.buildertool.config.BlockTypeListAsset
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue

class SafeGround(private val world: World) {

    private val chunkStore: ChunkStore = world.chunkStore

    fun find(column: BlockColumn): CompletableFuture<Int?> {
        val held = ConcurrentLinkedQueue<() -> Unit>()
        return load(column, held)
            .thenApplyAsync({ standingY(column) }, world)
            .whenComplete { _, _ -> held.forEach { release -> release() } }
    }

    private fun load(column: BlockColumn, held: MutableCollection<() -> Unit>): CompletableFuture<Void> {
        val index = ChunkUtil.indexChunkFromBlock(column.x, column.z)
        return chunkStore.getChunkReferenceAsync(index, GetChunkFlags.HIGH_PRIORITY).thenCompose { ref ->
            val loads = sectionsToRead(ref, column).map { sectionY ->
                chunkStore.getChunkSectionReferenceAsync(
                    ChunkUtil.chunkCoordinate(column.x),
                    sectionY,
                    ChunkUtil.chunkCoordinate(column.z),
                    GetChunkFlags.HIGH_PRIORITY,
                ).thenAccept { holdSection(it, held) }
            }
            holdColumn(ref, held)
            CompletableFuture.allOf(*loads.toTypedArray())
        }
    }

    private fun sectionsToRead(ref: Ref<ChunkStore>?, column: BlockColumn): IntRange {
        val heights = ref?.takeIf { it.isValid }
            ?.let { chunkStore.store.getComponentConcurrent(it, HeightmapColumn.getComponentType()) }
            ?: return IntRange.EMPTY
        val tops = listOf(heights.getCollisionHeight(column.x, column.z), heights.getHeight(column.x, column.z))
            .filter { it != HeightmapColumn.NO_HEIGHT }
            .map { ChunkUtil.chunkCoordinate(it) }
        return if (tops.isEmpty()) IntRange.EMPTY else tops.min() - 1..tops.max() + 1
    }

    private fun holdColumn(ref: Ref<ChunkStore>?, held: MutableCollection<() -> Unit>) {
        val chunk = ref?.takeIf { it.isValid }
            ?.let { chunkStore.store.getComponentConcurrent(it, WorldChunk.getComponentType()) } ?: return
        chunk.addKeepLoaded()
        held += chunk::removeKeepLoaded
    }

    private fun holdSection(ref: Ref<ChunkStore>?, held: MutableCollection<() -> Unit>) {
        val section = ref?.takeIf { it.isValid }
            ?.let { chunkStore.store.getComponentConcurrent(it, ChunkSection.getComponentType()) } ?: return
        section.addKeepLoaded()
        held += section::removeKeepLoaded
    }

    private fun standingY(column: BlockColumn): Int? {
        val ground = chunkStore.getChunkReference(ChunkUtil.indexChunkFromBlock(column.x, column.z))
            ?.takeIf { it.isValid }
            ?.let { chunkStore.store.getComponent(it, HeightmapColumn.getComponentType()) }
            ?.getCollisionHeight(column.x, column.z)
            ?.takeIf { it != HeightmapColumn.NO_HEIGHT }
            ?: return null

        val feet = ground + 1
        val safe = isHarmless(column, ground, BlockMaterial.Solid) &&
            isHarmless(column, feet, BlockMaterial.Empty) &&
            isHarmless(column, feet + 1, BlockMaterial.Empty)
        return feet.takeIf { safe }
    }

    private fun isHarmless(column: BlockColumn, y: Int, material: BlockMaterial): Boolean {
        val section = chunkStore.getChunkSectionReferenceAtBlock(column.x, y, column.z)?.takeIf { it.isValid }
        val type = section?.let { chunkStore.store.getComponent(it, BlockSection.getComponentType()) }
            ?.let { BlockType.getAssetMap().getAsset(it.get(column.x, y, column.z)) }
            ?: return false
        val fluid = chunkStore.store.getComponent(section, FluidSection.getComponentType())
            ?.getFluidId(column.x, y, column.z) ?: Fluid.EMPTY_ID

        return type.material == material && fluid == Fluid.EMPTY_ID && !type.isTrigger && !isTree(type)
    }

    private fun isTree(type: BlockType): Boolean =
        BlockTypeListAsset.getAssetMap().getAsset(TREE_BLOCKS)?.blockTypeKeys?.contains(type.id) == true

    companion object {
        private const val TREE_BLOCKS = "TreeWoodAndLeaves"
    }
}
