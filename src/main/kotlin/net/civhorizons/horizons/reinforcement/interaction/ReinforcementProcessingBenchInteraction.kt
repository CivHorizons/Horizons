package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock
import com.hypixel.hytale.builtin.crafting.interaction.OpenProcessingBenchInteraction
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.protocol.packets.interface_.Page
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.bench.BenchMaterials
import net.civhorizons.horizons.reinforcement.bench.PlacedBench
import net.civhorizons.horizons.reinforcement.bench.ReinforcementProcessingWindow
import net.civhorizons.horizons.util.blockTypeAt
import org.joml.Vector3i

/**
 * The game's interaction for opening a furnace or another bench that works on its own, with our window.
 */
class ReinforcementProcessingBenchInteraction(
    private val service: ReinforcementService,
) : OpenProcessingBenchInteraction() {

    @Suppress("ReturnCount")
    override fun interactWithBlock(
        world: World,
        commandBuffer: CommandBuffer<EntityStore>,
        type: InteractionType,
        context: InteractionContext,
        itemInHand: ItemStack?,
        chunkGrid: ChunkGrid,
        targetBlock: Vector3i,
        cooldownHandler: CooldownHandler,
    ) {
        val ref = context.entity
        val player = commandBuffer.getComponent(ref, Player.getComponentType()) ?: return
        val uuid = commandBuffer.getComponent(ref, PlayerRef.getComponentType())?.uuid ?: return
        val bench = PlacedBench.at(chunkGrid, targetBlock) ?: return
        val processing = bench.get(ProcessingBenchBlock.getComponentType()) ?: return

        val windows = bench.component.windows
        val window = ReinforcementProcessingWindow(BenchMaterials(service, bench, uuid), processing)
        if (windows.putIfAbsent(uuid, window) != null) return
        processing.updateFuelValues(windows)
        if (!player.pageManager.setPageWithWindows(ref, ref.store, Page.Bench, true, window)) {
            windows.remove(uuid, window)
            return
        }

        window.registerCloseEvent {
            windows.remove(uuid, window)
            // Breaking a bench closes it too
            val standing = standing(bench) ?: return@registerCloseEvent
            if (windows.isEmpty()) rest(bench, standing)
            play(ref, bench.blockType.bench.localCloseSoundEventIndex, commandBuffer)
        }
        play(ref, bench.blockType.bench.localOpenSoundEventIndex, commandBuffer)
    }

    /**
     * The block where [bench] is now, or null if it's gone or no longer loaded.
     */
    private fun standing(bench: PlacedBench): BlockType? = bench.grid.takeUnless { it.isDisposed }
        ?.blockTypeAt(bench.position)
        ?.takeUnless { it == BlockType.EMPTY || it == BlockType.UNKNOWN }

    /**
     * Put [bench] back to how it looks when nobody uses it, unless it's working.
     */
    private fun rest(bench: PlacedBench, current: BlockType) {
        if (current.currentInteractionState in WORKING) return
        val grid = bench.grid
        val (x, y, z) = Triple(bench.position.x, bench.position.y, bench.position.z)
        val section = grid.getChunkSectionReferenceAtBlock(x, y, z) ?: return
        val idle = bench.component.tierStateName
        BlockOperations.setBlockInteractionState(
            grid, section, x, y, z, BenchBlock.getBaseBlockType(current), idle, false,
        )
    }

    private fun play(ref: Ref<EntityStore>, sound: Int, commandBuffer: CommandBuffer<EntityStore>) {
        if (sound != SoundEvent.EMPTY_ID) SoundUtil.playSoundEvent2d(ref, sound, SoundCategory.UI, commandBuffer)
    }

    companion object {
        const val ID = "OpenProcessingBench"

        private val WORKING = setOf(ProcessingBenchBlock.PROCESSING, ProcessingBenchBlock.PROCESS_COMPLETED)

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementProcessingBenchInteraction> =
            BuilderCodec.builder(
                ReinforcementProcessingBenchInteraction::class.java,
                { ReinforcementProcessingBenchInteraction(service) },
                OpenProcessingBenchInteraction.CODEC,
            ).build()
    }
}
