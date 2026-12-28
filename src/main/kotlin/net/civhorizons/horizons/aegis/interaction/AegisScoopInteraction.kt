package net.civhorizons.horizons.aegis.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.math.iterator.BlockIterator
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.RefillContainerInteraction
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisAction
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.aegisTranslation
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3d
import org.joml.Vector3i

/**
 * The game's interaction for filling a container from the fluid the player looks at. Aegis fields that stop placing
 * stop the ones that take the fluid away, like a bucket. A mug leaves it where it is.
 */
class AegisScoopInteraction(private val service: AegisService) : RefillContainerInteraction() {

    override fun firstRun(type: InteractionType, context: InteractionContext, cooldownHandler: CooldownHandler) {
        val commandBuffer = context.commandBuffer
        val player = commandBuffer?.let { context.player(it) }
        if (commandBuffer != null && player != null && context.targetEntity == null) {
            val grid = commandBuffer.externalData.world.chunkStore
            val stopped = scoopedFrom(grid, context, commandBuffer)
                ?.let { service.stop(grid, it, player.uuid, AegisAction.PLACE) }
            if (stopped != null) {
                context.refuse(player, aegisTranslation("stopped.scoop").param("group", stopped.group.path))
                return
            }
        }
        super.firstRun(type, context, cooldownHandler)
    }

    /**
     * Where the game takes the fluid from: the first the container accepts, along the player's view. Null if nothing
     * is in reach, or it would stay there.
     */
    private fun scoopedFrom(
        grid: ChunkGrid,
        context: InteractionContext,
        commandBuffer: CommandBuffer<EntityStore>,
    ): Vector3i? {
        val (from, to) = view(context, commandBuffer) ?: return null
        val states = getFluidToState()
        var found: Vector3i? = null
        BlockIterator.iterateFromTo(from, to) { x, y, z, _, _, _, _, _, _ ->
            val section = grid.getChunkSectionReferenceAtBlock(x, y, z)
            val blocks = section?.let { grid.store.getComponent(it, BlockSection.getComponentType()) }
            val fluids = section?.let { grid.store.getComponent(it, FluidSection.getComponentType()) }
            val block = blocks?.let { BlockType.getAssetMap().getAsset(it.get(x, y, z)) }
            when {
                block != null && FluidTicker.isSolid(block) -> false
                fluids == null || !states.containsKey(fluids.getFluidId(x, y, z)) -> true
                else -> {
                    val filled = refillStateMap[states[fluids.getFluidId(x, y, z)]]
                    if (filled?.transformFluid != null) found = Vector3i(x, y, z)
                    false
                }
            }
        }
        return found
    }

    /**
     * The player's eyes, and as far as they reach with what they hold.
     */
    @Suppress("ReturnCount")
    private fun view(
        context: InteractionContext,
        commandBuffer: CommandBuffer<EntityStore>,
    ): Pair<Vector3d, Vector3d>? {
        val ref = context.entity
        val player = commandBuffer.getComponent(ref, Player.getComponentType()) ?: return null
        val position = commandBuffer.getComponent(ref, TransformComponent.getComponentType())?.position ?: return null
        val head = commandBuffer.getComponent(ref, HeadRotation.getComponentType()) ?: return null
        val model = commandBuffer.getComponent(ref, ModelComponent.getComponentType())?.model ?: return null
        val reach = context.heldItem?.item?.interactionConfig?.getUseDistance(player.gameMode) ?: return null

        val eyes = Vector3d(position).add(0.0, model.getEyeHeight(ref, commandBuffer).toDouble(), 0.0)
        return eyes to Vector3d(eyes).add(head.direction.mul(reach.toDouble()))
    }

    companion object {
        const val ID = "RefillContainer"

        fun codec(service: AegisService): BuilderCodec<AegisScoopInteraction> = BuilderCodec.builder(
            AegisScoopInteraction::class.java,
            { AegisScoopInteraction(service) },
            RefillContainerInteraction.CODEC,
        ).build()
    }
}
