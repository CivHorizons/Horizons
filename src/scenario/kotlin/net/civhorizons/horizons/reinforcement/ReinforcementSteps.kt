package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.Component
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.protocol.BlockFace
import com.hypixel.hytale.protocol.Direction
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.protocol.packets.player.ClientMovement
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock
import com.hypixel.hytale.server.core.modules.blockhealth.BlockHealthSection
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.ClientInteraction
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.sectionAt
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.ScenarioContext
import org.joml.Vector3d
import org.joml.Vector3i
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/**
 * Scenario steps for reinforcements.
 *
 * The setup steps add and take away reinforcements directly, through the reinforcement service. Puppets play out the
 * items and the damage a player would use.
 */
@Suppress("TooManyFunctions")
interface ReinforcementSteps : ScenarioContext {

    val reinforcements: ReinforcementService get() = Horizons.instance.reinforcementModule.service

    /**
     * Where the reinforcement store keeps the block at [at], or null if there is no block there. Call it on the world
     * thread.
     */
    fun blockLocation(at: Pos): ReinforcementStore.Location? = reinforcements.store.locate(world.chunkStore, at(at))

    /**
     * The reinforcement on the block at [at], or null if it has none. A copy, read on the world thread.
     */
    fun reinforcementAt(at: Pos): BlockReinforcement? =
        onWorld { blockLocation(at)?.let(reinforcements.store::get)?.copy() }

    /**
     * Reinforce the block at [at] to [group] with [material], at that material's full strength.
     *
     * The reinforcement is removed when the scenario ends.
     */
    fun reinforce(at: Pos, group: Group, material: String = ReinforcementConfig.BASIC) =
        action("Reinforce $at to ${group.name} with $material") {
            val strength = checkNotNull(reinforcements.config.material(material)) {
                "There is no reinforcement material $material"
            }.strength

            onWorld {
                val location = checkNotNull(blockLocation(at)) { "There is no block at $at" }
                reinforcements.reinforce(location, group.uuid, material, strength)
            }

            removeWhenDone(at)
        }

    /**
     * Place [itemId] at [at], and reinforce the new block to [group], as [reinforce] does.
     */
    fun Actor.placeReinforced(itemId: String, at: Pos, group: Group) {
        place(itemId, at)
        reinforce(at, group)
    }

    /**
     * Take the reinforcement off the block at [at], leaving the block, as when a player breaks through it.
     */
    fun removeReinforcement(at: Pos) = action("Remove the reinforcement at $at") {
        onWorld { blockLocation(at)?.let(reinforcements.store::remove) }
    }

    /**
     * Run [block] while the reinforcements around [at] are still loading, as they are right after its chunk loads.
     */
    fun whileLoading(at: Pos, block: () -> Unit) {
        val loaded = action("Reinforcements around $at start loading") {
            onWorld { swapReinforcements(at, BlockReinforcementSection()) }
        }
        try {
            block()
        } finally {
            action("Reinforcements around $at have loaded") { onWorld { swapReinforcements(at, loaded) } }
        }
    }

    /**
     * Put [section] in the place of the reinforcements around [at], which are returned.
     */
    private fun swapReinforcements(at: Pos, section: BlockReinforcementSection): BlockReinforcementSection {
        val target = at(at)
        val ref = checkNotNull(world.chunkStore.getChunkSectionReferenceAtBlock(target.x, target.y, target.z))
        val archetype = ref.store.getArchetype(ref)
        @Suppress("UNCHECKED_CAST")
        val type = (archetype.minIndex until archetype.length()).firstNotNullOf { index ->
            archetype.get(index)?.takeIf { it.typeClass == BlockReinforcementSection::class.java }
        } as ComponentType<ChunkStore, BlockReinforcementSection>
        val previous = checkNotNull(ref.store.getComponent(ref, type))
        ref.store.replaceComponent(ref, type, section)
        return previous
    }

    /**
     * Remove the block at [at] without breaking it, as a world-editing command does: no event says it's gone.
     */
    fun removeBlockSilently(at: Pos) {
        action("Remove the block at $at without breaking it") {
            onWorld {
                val location = checkNotNull(blockLocation(at)) { "There is no block at $at" }
                val origin = location.origin
                BlockOperations.setBlock(
                    location.grid, location.sectionRef, origin.x, origin.y, origin.z,
                    BlockType.EMPTY_ID, BlockType.EMPTY, RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER,
                    SetBlockSettings.NONE,
                )
            }
        }
        expectBlock(at, null)
    }

    /**
     * Leave the reinforcement at [at] with [fraction] of its strength, without counting as a hit.
     */
    fun wearReinforcement(at: Pos, fraction: Float) = action("Wear the reinforcement at $at down to $fraction") {
        onWorld {
            val location = checkNotNull(blockLocation(at)) { "There is no block at $at" }
            val reinforcement = checkNotNull(reinforcements.store.get(location)) { "$at isn't reinforced" }
            reinforcement.health = reinforcement.maxHealth * fraction
            reinforcements.store.markNeedsSaving(location)
        }
    }

    /**
     * End the wait before the block at [at], and any close to it, can be reinforced again after a hit.
     */
    fun endRepairDelay(at: Pos) = action("End the repair delay at $at") { forgetDamage(at) }

    private fun forgetDamage(at: Pos) {
        val target = at(at)
        val reach = -LARGEST_BLOCK..LARGEST_BLOCK
        for (dx in reach) for (dy in reach) for (dz in reach) {
            val key = BlockKey(world.worldConfig.uuid, target.x + dx, target.y + dy, target.z + dz)
            reinforcements.recentDamage.forget(key)
        }
    }

    /**
     * Remove whatever reinforcement is at [at] when the scenario ends, such as one a puppet made, and any trace of hits
     * on it, since another scenario may use the same ground.
     */
    fun removeWhenDone(at: Pos) = onCleanUp {
        onWorld { blockLocation(at)?.let(reinforcements.store::remove) }
        forgetDamage(at)
    }

    /**
     * Expect the block at [at] to be reinforced to [group] with [material].
     */
    fun expectReinforced(at: Pos, group: Group, material: String = ReinforcementConfig.BASIC) {
        var found: BlockReinforcement? = null
        eventually(
            "$at is reinforced to ${group.name} with $material",
            explain = { found?.let { "It is reinforced to ${it.group} with ${it.material}" } ?: "It isn't reinforced" },
        ) {
            found = reinforcementAt(at)
            found?.group == group.uuid && found?.material == material
        }
    }

    /**
     * Expect [blockId] at [at] to be as whole as when it was reinforced to [group]. The reinforcement is looked up
     * through the block that fills the space, so this also fails if another block of the same kind has taken it over.
     */
    fun expectIntact(at: Pos, blockId: String, group: Group) {
        expectBlock(at, blockId)
        expectReinforced(at, group)
        expectDamaged(at, damaged = false)
    }

    fun expectNotReinforced(at: Pos) {
        var found: BlockReinforcement? = null
        eventually("$at isn't reinforced", explain = { "It is: $found" }) {
            found = reinforcementAt(at)
            found == null
        }
    }

    /**
     * Expect the reinforcement at [at] to have lost strength, or to be at full strength.
     */
    fun expectDamaged(at: Pos, damaged: Boolean = true) =
        expect("the reinforcement at $at is ${if (damaged) "damaged" else "at full strength"}") {
            val reinforcement = reinforcementAt(at) ?: fail("It is gone")
            val isDamaged = reinforcement.health < reinforcement.maxHealth
            if (isDamaged != damaged) fail("It is at ${reinforcement.health} of ${reinforcement.maxHealth}")
        }

    /**
     * The health of the block itself at [at], from 0 to 1, which its cracks show.
     */
    fun blockHealthAt(at: Pos): Float = onWorld {
        val location = checkNotNull(blockLocation(at)) { "There is no block at $at" }
        val section = location.grid.store.getComponent(location.sectionRef, BlockHealthSection.getComponentType())
        checkNotNull(section).getHealth(location.origin.x, location.origin.y, location.origin.z)
    }

    /**
     * Expect the block at [at] to be cracked by as much as its reinforcement is damaged, or to have no cracks.
     */
    fun expectCracks(at: Pos, cracked: Boolean = true) {
        var found = ""
        val expected = if (cracked) "has cracks matching its reinforcement" else "has no cracks"
        eventually("$at $expected", explain = { found }) {
            val fraction = reinforcementAt(at)?.let { it.health / it.maxHealth }
            val health = blockHealthAt(at)
            found = "The block is at $health and the reinforcement at $fraction"
            fraction != null && (health < 1f) == cracked && abs(health - fraction) < CRACK_TOLERANCE
        }
    }

    /**
     * Press the [type] button while looking at the [face] of the block at [at], as a player does: Primary and
     * Secondary use the held item, such as a hammer or a bucket, and Use uses the block, such as a door or a bench.
     *
     * Unlike [Actor.use], this sends what a client sends, so the whole interaction runs, including the steps that wait
     * for the client. It ends when the server is done, whether it did something or refused. The puppet must be within
     * reach.
     */
    fun Actor.interact(type: InteractionType, at: Pos, face: BlockFace = BlockFace.Up) =
        action("$name presses $type on $at") { ClientInteraction(puppet, type, at(at), face).run() }

    /**
     * Try to place [itemId] at [at], turned by [yaw], by holding one and clicking the top of the block below, as a
     * player does. [Actor.place] can't turn a block. The puppet must be within reach.
     */
    fun Actor.placeTurned(itemId: String, at: Pos, yaw: Rotation) {
        hold(itemId)
        action("$name places $itemId at $at, turned by ${yaw.degrees} degrees") {
            val placement = ClientInteraction.Placement(itemId, at(at), yaw)
            val below = at(at.offset(dy = -1))
            ClientInteraction(puppet, InteractionType.Secondary, below, BlockFace.Up, placement).run()
        }
    }

    /**
     * Expect the puppet to hold [quantity] of [itemId], and for a tool, to have worn it by using it or not.
     */
    fun Actor.expectHolding(itemId: String, quantity: Int = 1, worn: Boolean = false) =
        expect("$name holds $quantity ${if (worn) "worn" else "unworn"} $itemId") {
            val held = puppet.onWorld { ref, store -> InventoryComponent.getItemInHand(store, ref) }.await()
            if (held?.itemId != itemId || held.quantity != quantity) fail("It holds ${held?.quantity} ${held?.itemId}")
            val isWorn = held.durability < held.maxDurability
            if (isWorn != worn) fail("It is at ${held.durability} of ${held.maxDurability}")
        }

    /**
     * Turn the puppet's head towards the middle of the block at [at]. Some items, such as an empty bucket or a sickle,
     * reach along the player's look instead of using the block that was clicked.
     */
    fun Actor.lookAt(at: Pos) {
        val direction = action("$name looks at $at") {
            val eyes = puppet.onWorld { ref, store ->
                val feet = checkNotNull(store.getComponent(ref, TransformComponent.getComponentType())).position
                Vector3d(feet).add(0.0, ModelComponent.getEyeHeight(ref, store).toDouble(), 0.0)
            }.await()
            val towards = Vector3d(at(at)).add(0.5, 0.5, 0.5).sub(eyes).normalize()
            val direction = Direction(atan2(-towards.x, -towards.z).toFloat(), asin(towards.y).toFloat(), 0f)
            puppet.connection.send(ClientMovement().apply { lookOrientation = direction })
            direction
        }
        var found = ""
        eventually("$name has turned its head", explain = { "Its head is at $found" }) {
            val head = puppet.onWorld { ref, store ->
                checkNotNull(store.getComponent(ref, HeadRotation.getComponentType())).rotation
            }.await()
            found = "yaw ${head.yaw()}, pitch ${head.pitch()}"
            abs(head.yaw() - direction.yaw) < LOOK_TOLERANCE && abs(head.pitch() - direction.pitch) < LOOK_TOLERANCE
        }
    }

    /**
     * Change the block at [at] to its [state], such as a crop to its ripe stage, as the game does.
     */
    fun setBlockState(at: Pos, state: String) = action("The block at $at becomes $state") {
        onWorld {
            val location = checkNotNull(blockLocation(at)) { "There is no block at $at" }
            val type = checkNotNull(location.blockType)
            checkNotNull(type.getBlockForState(state)) { "${type.id} has no state $state" }
            val origin = location.origin
            BlockOperations.setBlockInteractionState(
                location.grid, location.sectionRef, origin.x, origin.y, origin.z, type, state, true,
            )
        }
    }

    /**
     * The [type] component of the block entity at [at], or null if there is none. Call it on the world thread.
     */
    fun <T : Component<ChunkStore>> blockEntityAt(at: Pos, type: ComponentType<ChunkStore, T>): T? {
        val target = at(at)
        val ref = BlockModule.getBlockEntity(world, target.x, target.y, target.z) ?: return null
        return ref.store.getComponent(ref, type)
    }

    /**
     * Put [contents], quantities by item id, in the chest at [at].
     */
    fun fillChest(at: Pos, contents: Map<String, Int>) = action("Put $contents in the chest at $at") {
        onWorld {
            val chest = checkNotNull(blockEntityAt(at, ItemContainerBlock.getComponentType())).itemContainer
            for ((itemId, quantity) in contents) {
                check(chest.addItemStack(ItemStack(itemId, quantity)).succeeded()) { "$itemId didn't fit" }
            }
        }
    }

    /**
     * What the chest at [at] holds, as quantities by item id.
     */
    fun chestAt(at: Pos): Map<String, Int> = onWorld {
        val chest = blockEntityAt(at, ItemContainerBlock.getComponentType())
        val items = checkNotNull(chest) { "There is no chest at $at" }.itemContainer
        (0 until items.capacity).mapNotNull { items.getItemStack(it.toShort()) }
            .groupingBy { it.itemId }
            .fold(0) { total, stack -> total + stack.quantity }
    }

    /**
     * Expect the chest at [at] to hold [contents] and nothing else.
     */
    fun expectChest(at: Pos, contents: Map<String, Int>) = expect("the chest at $at holds $contents") {
        val found = chestAt(at)
        if (found != contents) fail("It holds $found")
    }

    /**
     * Put a full [fluidId] at [at] and let it flow, as a bucket does. Fluids aren't cleared away between scenarios, so
     * a scenario that uses them needs `ownWorld = true`.
     */
    fun setFluid(at: Pos, fluidId: String) = action("Put $fluidId at $at") {
        onWorld {
            val target = at(at)
            val grid = world.chunkStore
            val ref = checkNotNull(grid.sectionAt(target))
            val fluid = checkNotNull(Fluid.getAssetMap().getAsset(fluidId)) { "There is no fluid $fluidId" }
            fluidsAt(target).setFluid(target.x, target.y, target.z, fluid, fluid.maxFluidLevel.toByte())
            BlockOperations.updateBlockArea(
                grid,
                checkNotNull(grid.store.getComponent(ref, ChunkSection.getComponentType())),
                checkNotNull(grid.store.getComponent(ref, BlockSection.getComponentType())),
                target.x, target.y, target.z,
            )
        }
    }

    /**
     * The id of the fluid at [at], or null if it is dry.
     */
    fun fluidAt(at: Pos): String? = onWorld {
        val target = at(at)
        fluidsAt(target).getFluid(target.x, target.y, target.z)?.id?.takeUnless { it == Fluid.EMPTY.id }
    }

    /**
     * How full the fluid at [at] is, or 0 if it is dry.
     */
    fun fluidLevelAt(at: Pos): Int = onWorld {
        val target = at(at)
        fluidsAt(target).getFluidLevel(target.x, target.y, target.z).toInt()
    }

    private fun fluidsAt(target: Vector3i): FluidSection {
        val grid = world.chunkStore
        val ref = checkNotNull(grid.sectionAt(target)) { "$target isn't loaded" }
        return checkNotNull(grid.store.getComponent(ref, FluidSection.getComponentType()))
    }

    /**
     * Expect the fluid at [at] to be [fluidId], or null for dry.
     */
    fun expectFluid(at: Pos, fluidId: String?) {
        var found: String? = null
        eventually("$at is ${fluidId ?: "dry"}", explain = { "It is ${found ?: "dry"}" }) {
            found = fluidAt(at)
            found == fluidId
        }
    }

    private companion object {
        const val LOOK_TOLERANCE = 0.01f
        const val CRACK_TOLERANCE = 0.01f

        // How many blocks the largest ones in the scenarios reach, in any direction
        const val LARGEST_BLOCK = 4
    }
}
