package net.civhorizons.horizons.reinforcement.farming

import com.hypixel.hytale.assetstore.AssetRegistry
import com.hypixel.hytale.builtin.adventure.farming.config.stages.PrefabFarmingStageData
import com.hypixel.hytale.codec.EmptyExtraInfo
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.ComponentAccessor
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.math.util.HashUtil
import com.hypixel.hytale.protocol.BlockMaterial
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import com.hypixel.hytale.server.core.asset.type.blocktype.config.farming.FarmingStageData
import com.hypixel.hytale.server.core.prefab.PrefabRotation
import com.hypixel.hytale.server.core.prefab.selection.buffer.PrefabBufferCall
import com.hypixel.hytale.server.core.prefab.selection.buffer.PrefabBufferUtil
import com.hypixel.hytale.server.core.prefab.selection.buffer.impl.IPrefabBuffer
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.util.blockTypeAt
import org.joml.Vector3i

/**
 * The game's growth stage for trees, which grow over plants and soil and replace the younger tree. A tree waits while
 * any of that is reinforced, other than the block it grows from.
 */
class ReinforcementTreeStage(private val reinforcements: ReinforcementStore) : PrefabFarmingStageData() {

    // Which solid blocks the tree grows over. The game doesn't share it any other way.
    private val replacedTags: List<Int> by lazy {
        CODEC.encode(this, EmptyExtraInfo.EMPTY)[REPLACED_TAGS]?.asArray().orEmpty()
            .map { AssetRegistry.getOrCreateTagIndex(it.asString().value) }
    }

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

        // The game picks these by where the tree stands in its section, and how often it has grown
        val rotation = PrefabRotation.fromRotation(
            Rotation.VALUES[HashUtil.randomInt(x.toLong(), y.toLong(), z.toLong(), Rotation.VALUES.size)],
        )
        return plant.canGrowOver(reinforcements) { changedBy(plant, rotation) }
    }

    /**
     * Where [plant] would replace a block, or take away the younger tree, by growing into this stage.
     */
    private fun changedBy(plant: GrowingPlant, rotation: PrefabRotation): List<Vector3i> {
        val generation = plant.farming.generation
        val grown = blocks(plant.position, rotation, generation + 1)
        val young = (currentStage(plant) as? ReinforcementTreeStage)
            ?.blocks(plant.position, rotation, generation).orEmpty()
        return (grown.keys + young.keys - plant.position)
            .filter { replaces(plant.grid.blockTypeAt(it), young[it]) }
    }

    private fun currentStage(plant: GrowingPlant): FarmingStageData? {
        val farming = plant.farming
        val block = farming.previousBlockType?.let(BlockType.getAssetMap()::getAsset)
            ?: plant.grid.blockTypeAt(plant.position)
        return block?.farming?.stages?.get(farming.currentStageSet)?.getOrNull(farming.growthProgress.toInt())
    }

    /**
     * Whether the tree would replace [block], given what the [young] tree has in its place. Null for [block] is one
     * that isn't loaded.
     */
    private fun replaces(block: BlockType?, young: Int?): Boolean {
        val blocks = BlockType.getAssetMap()
        val index = block?.let { blocks.getIndex(it.id) }
        return index == null || index == young || block.material == BlockMaterial.Empty ||
            replacedTags.any { blocks.getIndexesForTag(it).contains(index) }
    }

    /**
     * The index of every block of the tree at [position], once it has grown [generation] times.
     */
    private fun blocks(position: Vector3i, rotation: PrefabRotation, generation: Int): Map<Vector3i, Int> {
        val seed = HashUtil.random(
            position.x.toLong(), position.y.toLong(), position.z.toLong(), generation.toLong(),
        )
        val prefab = prefabStages.get(seed) ?: return emptyMap()
        val blocks = HashMap<Vector3i, Int>()
        PrefabBufferUtil.getCached(prefab.resolvedPath).forEachRaw<PrefabBufferCall>(
            IPrefabBuffer.iterateAllColumns(),
            IPrefabBuffer.RawBlockPredicate { x, y, z, block, _, _, _, _, _, _ ->
                if (block > BlockType.EMPTY_ID) {
                    blocks[Vector3i(rotation.getX(x, z), y, rotation.getZ(x, z)).add(position)] = block
                }
                true
            },
            IPrefabBuffer.FluidPredicate { _, _, _, _, _, _ -> true },
            null,
            null,
        )
        return blocks
    }

    companion object {
        const val ID = "Prefab"

        private const val REPLACED_TAGS = "ReplaceMaskTags"

        fun codec(reinforcements: ReinforcementStore): BuilderCodec<ReinforcementTreeStage> = BuilderCodec.builder(
            ReinforcementTreeStage::class.java,
            { ReinforcementTreeStage(reinforcements) },
            PrefabFarmingStageData.CODEC,
        ).build()
    }
}
