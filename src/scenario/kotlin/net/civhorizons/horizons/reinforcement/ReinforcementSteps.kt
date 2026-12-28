package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple
import com.hypixel.hytale.server.core.modules.blockhealth.BlockHealthSection
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.ScenarioContext
import kotlin.math.abs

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
     * Remove whatever reinforcement is at [at] when the scenario ends, such as one a puppet made.
     */
    fun removeWhenDone(at: Pos) = onCleanUp { onWorld { blockLocation(at)?.let(reinforcements.store::remove) } }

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

    private companion object {
        const val CRACK_TOLERANCE = 0.01f
    }
}
