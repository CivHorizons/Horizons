package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for reinforcements.
 *
 * These set reinforcements up and take them away directly, through the reinforcement service. They don't play out
 * the items or the damage a player would use.
 */
interface ReinforcementSteps : ScenarioContext {

    val reinforcements: ReinforcementService get() = Horizons.instance.reinforcementModule.service

    /**
     * Where the reinforcement store keeps the block at [x], [y], [z], or null if there is no block there. Call it on
     * the world thread.
     */
    fun blockLocation(x: Int, y: Int, z: Int): ReinforcementStore.Location? =
        reinforcements.store.locate(world.chunkStore, at(x, y, z))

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

            onCleanUp { onWorld { blockLocation(x, y, z)?.let(reinforcements.store::remove) } }
        }

    /**
     * [by] places [itemId] at [x], [y], [z], and the new block is then reinforced to [group], as [reinforce] does.
     */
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
}
