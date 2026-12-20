package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.scenario.ScenarioContext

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
     * Where the reinforcement store keeps the block at [x], [y], [z], or null if there is no block there. Call it on
     * the world thread.
     */
    fun blockLocation(x: Int, y: Int, z: Int): ReinforcementStore.Location? =
        reinforcements.store.locate(world.chunkStore, at(x, y, z))

    /**
     * The reinforcement on the block at [x], [y], [z], or null if it has none. A copy, read on the world thread.
     */
    fun reinforcementAt(x: Int, y: Int, z: Int): BlockReinforcement? =
        onWorld { blockLocation(x, y, z)?.let(reinforcements.store::get)?.copy() }

    /**
     * Reinforce the block at [x], [y], [z] to [group] with [material], at that material's full strength.
     *
     * The reinforcement is removed when the scenario ends.
     */
    fun reinforce(x: Int, y: Int, z: Int, group: Group, material: String = ReinforcementConfig.BASIC) =
        action("Reinforce $x, $y, $z to ${group.name} with $material") {
            val strength = checkNotNull(reinforcements.config.material(material)) {
                "There is no reinforcement material $material"
            }.strength

            onWorld {
                val location = checkNotNull(blockLocation(x, y, z)) { "There is no block at $x, $y, $z" }
                reinforcements.reinforce(location, group.uuid, material, strength)
            }

            removeWhenDone(x, y, z)
        }

    /**
     * [by] places [itemId] at [x], [y], [z], and the new block is then reinforced to [group], as [reinforce] does.
     */
    @Suppress("LongParameterList")
    fun placeReinforced(by: Puppet, itemId: String, x: Int, y: Int, z: Int, group: Group) {
        place(by, itemId, x, y, z)
        reinforce(x, y, z, group)
    }

    /**
     * Take the reinforcement off the block at [x], [y], [z], leaving the block, as when a player breaks through it.
     */
    fun removeReinforcement(x: Int, y: Int, z: Int) = action("Remove the reinforcement at $x, $y, $z") {
        onWorld { blockLocation(x, y, z)?.let(reinforcements.store::remove) }
    }

    /**
     * Remove whatever reinforcement is at [x], [y], [z] when the scenario ends, such as one a puppet made.
     */
    fun removeWhenDone(x: Int, y: Int, z: Int) =
        onCleanUp { onWorld { blockLocation(x, y, z)?.let(reinforcements.store::remove) } }

    /**
     * [puppet] tries to place [itemId] at [x], [y], [z], which may be refused.
     *
     * @return true if the block is there afterwards
     */
    fun tryPlace(puppet: Puppet, itemId: String, x: Int, y: Int, z: Int): Boolean =
        action("${puppet.name} tries to place $itemId at $x, $y, $z") {
            val at = at(x, y, z)
            puppet.placeBlock(itemId, at.x, at.y, at.z).await()
            blockAt(x, y, z)?.id == itemId
        }

    /**
     * [puppet] tries to use the block at [x], [y], [z].
     *
     * @return false if the use was refused
     */
    fun tryUse(puppet: Puppet, x: Int, y: Int, z: Int): Boolean = action("${puppet.name} tries to use $x, $y, $z") {
        val at = at(x, y, z)
        puppet.useBlock(at.x, at.y, at.z).await()
    }

    /**
     * [puppet] hits the block at [x], [y], [z] with what it holds until it breaks, at most [maxHits] times.
     *
     * @return how many hits it took
     */
    fun hitUntilBroken(puppet: Puppet, x: Int, y: Int, z: Int, maxHits: Int = 500): Int =
        action("${puppet.name} hits $x, $y, $z until it breaks") {
            val at = at(x, y, z)
            val before = blockAt(x, y, z)?.id
            var hits = 0
            while (blockAt(x, y, z)?.id == before) {
                check(hits < maxHits) { "It still stands after $maxHits hits" }
                puppet.hitBlock(at.x, at.y, at.z).await()
                hits++
            }
            hits
        }

    /**
     * Expect the block at [x], [y], [z] to be reinforced to [group] with [material].
     */
    fun expectReinforced(x: Int, y: Int, z: Int, group: Group, material: String = ReinforcementConfig.BASIC) {
        var found: BlockReinforcement? = null
        eventually(
            "$x, $y, $z is reinforced to ${group.name} with $material",
            explain = { found?.let { "It is reinforced to ${it.group} with ${it.material}" } ?: "It isn't reinforced" },
        ) {
            found = reinforcementAt(x, y, z)
            found?.group == group.uuid && found?.material == material
        }
    }

    fun expectNotReinforced(x: Int, y: Int, z: Int) {
        var found: BlockReinforcement? = null
        eventually("$x, $y, $z isn't reinforced", explain = { "It is: $found" }) {
            found = reinforcementAt(x, y, z)
            found == null
        }
    }

    /**
     * Expect the block at [x], [y], [z] to be [blockId], or gone if null.
     */
    fun expectBlock(x: Int, y: Int, z: Int, blockId: String?) {
        var found: String? = null
        eventually("$x, $y, $z is ${blockId ?: "empty"}", explain = { "It is ${found ?: "empty"}" }) {
            found = blockAt(x, y, z)?.id?.takeUnless { it == "Empty" }
            found == blockId
        }
    }

    /**
     * Expect [puppet] to carry [count] of [itemId].
     */
    fun expectCarrying(puppet: Puppet, itemId: String, count: Int) {
        var found = 0
        eventually("${puppet.name} carries $count $itemId", explain = { "It carries $found" }) {
            found = countItem(puppet, itemId)
            found == count
        }
    }
}
