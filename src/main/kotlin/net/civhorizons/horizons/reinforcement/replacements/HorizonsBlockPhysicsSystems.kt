package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.builtin.blockphysics.BlockPhysicsSystems
import com.hypixel.hytale.builtin.blockphysics.BlockPhysicsUtil
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.ComponentRegistry
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.asset.type.blocktick.BlockTickStrategy
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.blocktype.component.BlockPhysics
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.reinforcement.model.Protection

/**
 * The game's systems for block support. Only [Ticking] is replaced.
 */
object HorizonsBlockPhysicsSystems {

    /**
     * The game's own block support, where a block falls or breaks once nothing holds it up. A reinforced one stays
     * where it is. Takes the place of the game's system: see [removeVanilla].
     */
    class Ticking(private val reinforcements: ReinforcementStore) : BlockPhysicsSystems.Ticking() {

        // One section failing must not stop the world, as in the game's own
        @Suppress("TooGenericExceptionCaught")
        override fun tick(
            dt: Float,
            index: Int,
            archetypeChunk: ArchetypeChunk<ChunkStore>,
            store: Store<ChunkStore>,
            commandBuffer: CommandBuffer<ChunkStore>,
        ) {
            val section = archetypeChunk.getComponent(index, ChunkSection.getComponentType()) ?: return
            try {
                tickSection(section, index, archetypeChunk, commandBuffer)
            } catch (e: Exception) {
                ReinforcementModule.LOGGER.atSevere().withCause(e).log("Failed to tick block support in %s", section)
            }
        }

        @Suppress("ReturnCount")
        private fun tickSection(
            section: ChunkSection,
            index: Int,
            chunk: ArchetypeChunk<ChunkStore>,
            commandBuffer: CommandBuffer<ChunkStore>,
        ) {
            val blocks = chunk.getComponent(index, BlockSection.getComponentType()) ?: return
            if (blocks.tickingBlocksCountCopy <= 0) return
            val physics = chunk.getComponent(index, BlockPhysics.getComponentType()) ?: return
            val fluids = chunk.getComponent(index, FluidSection.getComponentType()) ?: return
            if (section.chunkColumnReference?.isValid != true) return

            val support = SectionSupport(commandBuffer, chunk.getReferenceTo(index), section, blocks, physics, fluids)
            blocks.forEachTicking(section, support, section.y) { _, _, localX, y, localZ, blockId ->
                support.tickBlock(localX, y, localZ, blockId)
            }
        }

        /**
         * Tests the blocks of one section for support.
         */
        private inner class SectionSupport(
            commandBuffer: CommandBuffer<ChunkStore>,
            private val ref: Ref<ChunkStore>,
            private val section: ChunkSection,
            private val blocks: BlockSection,
            private val physics: BlockPhysics,
            private val fluids: FluidSection,
        ) {
            private val chunkStore = commandBuffer.externalData
            private val entities = chunkStore.world.entityStore.store
            private val accessor = BlockPhysicsSystems.CachedAccessor.of(
                commandBuffer, ref, blocks, physics, fluids,
                section.x, section.y, section.z, BlockPhysicsSystems.MAX_SUPPORT_RADIUS,
            )

            @Suppress("ReturnCount")
            fun tickBlock(localX: Int, y: Int, localZ: Int, blockId: Int): BlockTickStrategy {
                val blockType = BlockType.getAssetMap().getAsset(blockId) ?: return BlockTickStrategy.IGNORED
                if (blockId == BlockType.EMPTY_ID || physics.isDeco(localX, y, localZ)) return BlockTickStrategy.IGNORED

                val x = ChunkUtil.minBlock(section.x) + localX
                val z = ChunkUtil.minBlock(section.z) + localZ
                when (protectionFromFalling(x, y, z, blockType)) {
                    Protection.NONE -> Unit
                    Protection.LOADING -> return BlockTickStrategy.CONTINUE
                    Protection.REINFORCED -> return BlockTickStrategy.IGNORED
                }

                val result = BlockPhysicsUtil.applyBlockPhysics(
                    entities, accessor, ref, blocks, physics, fluids,
                    x, y, z, blockType, blocks.getRotationIndex(x, y, z), blocks.getFiller(x, y, z),
                )
                return when (result) {
                    BlockPhysicsUtil.Result.WAITING_CHUNK -> BlockTickStrategy.WAIT_FOR_ADJACENT_CHUNK_LOAD
                    BlockPhysicsUtil.Result.VALID -> BlockTickStrategy.IGNORED
                    BlockPhysicsUtil.Result.INVALID -> BlockTickStrategy.SLEEP
                }
            }

            /**
             * What keeps the block here from falling, or [Protection.NONE] if it has support or nothing does.
             */
            @Suppress("ReturnCount")
            private fun protectionFromFalling(x: Int, y: Int, z: Int, blockType: BlockType): Protection {
                // The game tests a larger block only at its origin, and all of it falls together
                val filler = blocks.getFiller(x, y, z)
                if (filler != FillerBlockUtil.NO_FILLER) return Protection.NONE
                val protection = reinforcements.protectionAt(chunkStore, x, y, z)
                if (protection == Protection.NONE) return Protection.NONE

                val support = BlockPhysicsUtil.testBlockPhysics(
                    accessor, blocks, physics, fluids, x, y, z, blockType, blocks.getRotationIndex(x, y, z), filler,
                )
                return if (support == BlockPhysicsUtil.DOESNT_SATISFY) protection else Protection.NONE
            }
        }
    }

    /**
     * Take the game's own support system out of [registry], so only one of the two runs.
     *
     * @throws IllegalStateException if it isn't there, since both would then be running under other names
     */
    fun removeVanilla(registry: ComponentRegistry<ChunkStore>) {
        check(registry.hasSystemClass(BlockPhysicsSystems.Ticking::class.java)) {
            "Hytale's block support system has moved, so reinforced blocks would still fall"
        }
        registry.unregisterSystem(BlockPhysicsSystems.Ticking::class.java)
    }
}
