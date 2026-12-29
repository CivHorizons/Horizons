package net.civhorizons.horizons

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.BlockFace
import com.hypixel.hytale.protocol.BlockPosition
import com.hypixel.hytale.protocol.BlockRotation
import com.hypixel.hytale.protocol.InteractionChainData
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.protocol.InteractionSyncData
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChain
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import com.hypixel.hytale.server.core.entity.InteractionChain
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.entity.InteractionEntry
import com.hypixel.hytale.server.core.entity.InteractionManager
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler
import com.hypixel.hytale.server.core.modules.interaction.InteractionModule
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.DragPlaceBlockInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.PlaceBlockInteraction
import com.hypixel.hytale.server.core.modules.interaction.interaction.util.InteractionValidation
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.player.blockTypeAt
import org.joml.Vector3i
import java.util.IdentityHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The client's side of one interaction: [puppet] pressing the [type] button while looking at the [face] of the block at
 * [target].
 *
 * The server waits for the client at most steps of an interaction, and a puppet's client says nothing. This sends the
 * packet that starts the interaction, then answers each step the server reaches, until the server is done. The puppet
 * can't predict the steps, so it reads them off the server's chain and agrees with them, refusals included. The server
 * does everything else as for a player: it picks the interaction of the held item, and runs its own checks and assets.
 *
 * The client also decides where a held block goes and which way it faces: [placement], or null to place none.
 */
internal class ClientInteraction(
    private val puppet: Puppet,
    private val type: InteractionType,
    private val target: Vector3i,
    private val face: BlockFace,
    private val placement: Placement? = null,
) {
    private val id = nextChainId.incrementAndGet()
    private val answered = IdentityHashMap<InteractionChain, Progress>()
    private val steps = linkedSetOf<Interaction?>()

    /**
     * The held item's block, [blockId], placed at [at] and turned by [yaw].
     */
    class Placement(val blockId: String, val at: Vector3i, val yaw: Rotation)

    /**
     * How far the puppet has answered a chain: the first step it hasn't finished, and when it first saw that step.
     */
    private class Progress(var step: Int = 0, var since: Long = System.nanoTime())

    /**
     * Run the interaction to its end.
     */
    fun run() {
        send(listOf(onWorld(::start)))
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
        while (true) {
            val answers = onWorld { ref, store -> answers(ref, store) } ?: break
            check(System.nanoTime() < deadline) {
                "The interaction didn't finish. It is at ${onWorld { ref, store -> manager(ref, store).chains[id] }}"
            }
            send(answers)
            Thread.sleep(POLL_MS)
        }
        // Without this, a placement the server never got to would look like one it refused
        check(placement == null || steps.any { it is PlaceBlockInteraction }) {
            "The server never came to placing the block. It ran ${steps.map { it?.javaClass?.simpleName }}"
        }
    }

    private fun send(updates: List<SyncInteractionChain>) {
        if (updates.isNotEmpty()) puppet.connection.send(SyncInteractionChains(updates.toTypedArray()))
    }

    private fun <T> onWorld(block: (Ref<EntityStore>, Store<EntityStore>) -> T): T =
        puppet.onWorld(block).get(TIMEOUT_SECONDS, TimeUnit.SECONDS)

    // A client only starts an interaction its item has, on a block it can reach. The server drops any other without a
    // word, which would look like a refusal.
    private fun start(ref: Ref<EntityStore>, store: Store<EntityStore>): SyncInteractionChain {
        val hotbar = checkNotNull(store.getComponent(ref, InventoryComponent.Hotbar.getComponentType()))
        val utility = checkNotNull(store.getComponent(ref, InventoryComponent.Utility.getComponentType()))
        val held = hotbar.activeItem
        val context = InteractionContext.forInteraction(manager(ref, store), ref, type, store)
        checkNotNull(context.getRootInteractionId(type)) { "${held?.itemId ?: "An empty hand"} does nothing on $type" }
        for (reached in listOfNotNull(target, placement?.at)) {
            check(InteractionValidation.canPlayerInteractWithBlock(ref, store, held, reached)) {
                "$reached is out of reach"
            }
        }
        val block = blockTypeAt(store.externalData.world.chunkStore, target)?.id
        check(block != null && block != EMPTY) { "There is no block at $target to look at" }

        return SyncInteractionChain().apply {
            chainId = id
            initial = true
            interactionType = type
            activeHotbarSlot = hotbar.activeSlot.toInt()
            activeUtilitySlot = utility.activeSlot.toInt()
            itemInHandId = held?.itemId
            utilityItemId = utility.activeItem?.itemId
            state = InteractionState.NotFinished
            data = InteractionChainData().apply { blockPosition = position() }
        }
    }

    // What to send for where the server is now, or null once it is done with the interaction
    private fun answers(ref: Ref<EntityStore>, store: Store<EntityStore>): List<SyncInteractionChain>? {
        val chain = manager(ref, store).chains[id]
        val queue = (checkNotNull(puppet.playerRef).packetHandler as GamePacketHandler).interactionPacketQueue
        return when {
            chain != null -> answer(chain)
            queue.any { it.chainId == id && it.initial } -> emptyList()
            else -> null
        }
    }

    // One packet for the chain and one for each that forked off it, such as the blocks a swing hits
    private fun answer(chain: InteractionChain): List<SyncInteractionChain> {
        val progress = answered.getOrPut(chain) { Progress() }
        val first = progress.step
        val steps = generateSequence(first) { it + 1 }
            .map { chain.getInteraction(it) }
            .takeWhile { it != null }
            .filterNotNull()
            .map { answer(it, progress) }
            .toList()
        val packet = SyncInteractionChain().apply {
            chainId = id
            forkedId = chain.forkedChainId
            interactionType = chain.type
            data = chain.chainData
            state = chain.serverState
            operationBaseIndex = first
            interactionData = steps.toTypedArray()
        }
        return listOf(packet) + chain.forkedChains.values.flatMap(::answer)
    }

    // A step the server has ended ended the same way here. Any other lasts as long as its asset says.
    private fun answer(entry: InteractionEntry, progress: Progress): InteractionSyncData {
        val server = entry.serverState
        val step = interactionAt(server)
        // Noted here, since the server can be done with a step before it is answered a second time
        steps += step
        val elapsed = if (entry.index == progress.step) (System.nanoTime() - progress.since) / NANOS else 0f
        val answer = InteractionSyncData().apply {
            state = when {
                server.state != InteractionState.NotFinished -> server.state
                elapsed >= (step?.runTime ?: 0f) -> InteractionState.Finished
                else -> InteractionState.NotFinished
            }
            this.progress = elapsed
            operationCounter = server.operationCounter
            rootInteraction = server.rootInteraction
            blockPosition = position()
            blockFace = face
            blockRotation = BlockRotation()
            chainingIndex = 0
            if (placement != null) place(placement, step)
        }
        if (answer.state != InteractionState.NotFinished && entry.index == progress.step) {
            progress.step++
            progress.since = System.nanoTime()
        }
        return answer
    }

    // Holding the button places a row of blocks, each in a fork of its own. A click is a row of one.
    private fun InteractionSyncData.place(placement: Placement, step: Interaction?) {
        when (step) {
            is DragPlaceBlockInteraction -> forkCounts = mapOf(type to 1)
            is PlaceBlockInteraction -> {
                placedBlockId = BlockType.getAssetMap().getIndex(placement.blockId)
                blockPosition = position(placement.at)
                blockRotation = BlockRotation().apply { rotationYaw = placement.yaw.toPacket() }
            }
        }
    }

    private fun interactionAt(step: InteractionSyncData): Interaction? {
        val root = RootInteraction.getAssetMap().getAsset(step.rootInteraction)
        return root?.getOperation(step.operationCounter)?.innerOperation as? Interaction
    }

    private fun manager(ref: Ref<EntityStore>, store: Store<EntityStore>): InteractionManager =
        checkNotNull(store.getComponent(ref, InteractionModule.get().interactionManagerComponent))

    private fun position(of: Vector3i = target) = BlockPosition(of.x, of.y, of.z)

    private companion object {
        // The server refuses an id that isn't higher than the player's last
        val nextChainId = AtomicInteger()

        const val EMPTY = "Empty"
        const val POLL_MS = 10L
        const val TIMEOUT_SECONDS = 10L
        const val NANOS = 1_000_000_000f
    }
}
