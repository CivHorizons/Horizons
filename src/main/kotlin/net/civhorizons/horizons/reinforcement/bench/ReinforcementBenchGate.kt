package net.civhorizons.horizons.reinforcement.bench

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.window.BenchWindow
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.protocol.BenchType
import com.hypixel.hytale.protocol.packets.interface_.Page
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.replacements.HorizonsDiagramCraftingWindow
import net.civhorizons.horizons.reinforcement.replacements.HorizonsSimpleCraftingWindow
import net.civhorizons.horizons.reinforcement.replacements.HorizonsStructuralCraftingWindow
import org.joml.Vector3i

/**
 * Opens our window in place of the game's when a player uses a crafting bench.
 */
class ReinforcementBenchGate(private val service: ReinforcementService) : BenchBlock.OpenGate {

    /**
     * @return false always, so the game doesn't open its own window
     */
    override fun tryOpen(
        playerRef: Ref<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        benchRef: Ref<ChunkStore>,
        position: Vector3i,
    ): Boolean {
        val bench = ChunkGrid.getParentChunkGrid(benchRef.store, benchRef)?.let { PlacedBench.at(it, position) }
        if (bench != null) open(playerRef, commandBuffer, bench)
        return false
    }

    @Suppress("ReturnCount")
    private fun open(ref: Ref<EntityStore>, commandBuffer: CommandBuffer<EntityStore>, bench: PlacedBench) {
        val player = commandBuffer.getComponent(ref, Player.getComponentType()) ?: return
        val uuid = commandBuffer.getComponent(ref, PlayerRef.getComponentType())?.uuid ?: return
        val window = window(ref, commandBuffer, BenchMaterials(service, bench, uuid)) ?: return

        val windows = bench.component.windows
        if (windows.putIfAbsent(uuid, window) == null) {
            window.registerCloseEvent { windows.remove(uuid, window) }
        }
        player.pageManager.setPageWithWindows(ref, ref.store, Page.Bench, true, window)
    }

    private fun window(
        ref: Ref<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        materials: BenchMaterials,
    ): BenchWindow? = when (materials.bench.blockType.bench?.type) {
        BenchType.Crafting -> HorizonsSimpleCraftingWindow(materials)
        BenchType.DiagramCrafting -> HorizonsDiagramCraftingWindow(ref, commandBuffer, materials)
        BenchType.StructuralCrafting -> HorizonsStructuralCraftingWindow(materials)
        else -> null
    }
}
