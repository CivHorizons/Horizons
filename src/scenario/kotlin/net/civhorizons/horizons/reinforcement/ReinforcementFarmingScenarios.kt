package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.DIRT
import net.civhorizons.horizons.ScenarioItems.FALLEN_LEAVES
import net.civhorizons.horizons.ScenarioItems.RIPE_WHEAT
import net.civhorizons.horizons.ScenarioItems.SAPLING
import net.civhorizons.horizons.ScenarioItems.TREE_LEAVES
import net.civhorizons.horizons.ScenarioItems.WHEAT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Crops and trees, which get taller as they grow. Neither may grow over a reinforced block.
 *
 * Each grows on dirt at [PLANT], with [ABOVE] the first spot it grows into. Another of its kind grows at [CONTROL] with
 * nothing in its way, to tell when enough time has passed. Growing takes hours, so each scenario has its own world.
 */
@Scenarios
class ReinforcementFarmingScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `a crop doesn't grow over a reinforced block above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        plant(owner, WHEAT)
        owner.placeReinforced(FALLEN_LEAVES, ABOVE, group)

        growUntil("the other crop is ripe") { idAt(CONTROL) == RIPE_WHEAT }
        expectBlock(ABOVE, FALLEN_LEAVES)
        expectReinforced(ABOVE, group)
    }

    @Scenario(ownWorld = true)
    fun `a tree doesn't grow over a reinforced plant above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        plant(owner, SAPLING)
        owner.placeReinforced(FALLEN_LEAVES, ABOVE, group)

        growUntil("the other tree grows") { idAt(CONTROL) != SAPLING }
        expectBlock(ABOVE, FALLEN_LEAVES)
        expectBlock(PLANT, SAPLING)
        expectReinforced(ABOVE, group)
    }

    @Scenario(ownWorld = true)
    fun `a tree doesn't grow through reinforced dirt`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        plant(owner, SAPLING)
        val around = besideCrown(PLANT)
        for (spot in around) owner.placeReinforced(DIRT, spot, group)

        growUntil("the other tree grows") { idAt(CONTROL) != SAPLING }
        for (spot in around) {
            expectBlock(spot, DIRT)
            expectReinforced(spot, group)
        }
        expectBlock(PLANT, SAPLING)
    }

    @Scenario(ownWorld = true)
    fun `a growing tree doesn't shed a reinforced leaf`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        plant(owner, SAPLING)
        growUntil("both trees grow") { idAt(PLANT) != SAPLING && idAt(CONTROL) != SAPLING }
        // The next tree is taller, and has none this low
        val leaf = lowLeaves(PLANT).first()
        reinforce(leaf, group)

        growUntil("the other tree grows taller") { lowLeaves(CONTROL).isEmpty() }
        expectBlock(leaf, TREE_LEAVES)
        expectReinforced(leaf, group)
    }

    @Scenario(ownWorld = true)
    fun `a reinforced sapling on reinforced dirt still grows`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        plant(owner, SAPLING)
        reinforce(PLANT, group)
        reinforce(PLANT.offset(dy = -1), group)

        growUntil("the tree grows") { idAt(PLANT) != SAPLING }
        expectReinforced(PLANT, group)
        expectReinforced(PLANT.offset(dy = -1), group)
    }

    @Scenario(ownWorld = true)
    fun `a tree due while its reinforcements load grows soon after`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        plant(owner, SAPLING)
        growUntil("the tree grows") { idAt(PLANT) != SAPLING }

        whileLoading(PLANT) {
            advanceGameTime(LONG_AWAY)
            advanceTicks(TICKS)
            expect("the tree waits") { if (lowLeaves(PLANT).isEmpty()) fail("It grew") }
        }
        // Far less than a stage takes
        advanceGameTime(SOON)
        advanceTicks(TICKS)
        expect("the tree has grown taller") { if (lowLeaves(PLANT).isNotEmpty()) fail("It started over") }
    }

    private fun HorizonsScenarioContext.plant(farmer: Actor, itemId: String) {
        for (spot in listOf(PLANT, CONTROL)) {
            farmer.place(DIRT, spot.offset(dy = -1))
            farmer.place(itemId, spot)
        }
    }

    /**
     * Let hours go by until [done], which growing takes several of.
     */
    private fun HorizonsScenarioContext.growUntil(what: String, done: () -> Boolean) {
        eventually(what, within = GROWING_TIME, explain = { "It is ${idAt(CONTROL)}" }) {
            done() || run {
                advanceGameTime(GROWING_STEP)
                advanceTicks(TICKS)
                done()
            }
        }
        // Whatever grew at the same moment has settled
        advanceTicks(TICKS)
    }

    private fun HorizonsScenarioContext.idAt(at: Pos): String? = blockAt(at)?.id

    private fun HorizonsScenarioContext.lowLeaves(tree: Pos): List<Pos> =
        besideCrown(tree).filter { idAt(it) == TREE_LEAVES }

    // Around the trunk of a tree that has grown once, where most spots hold its lowest leaves
    private fun besideCrown(tree: Pos): List<Pos> =
        listOf(tree.offset(dx = 1), tree.offset(dx = -1), tree.offset(dz = 1), tree.offset(dz = -1))
            .map { it.offset(dy = 2) }

    private companion object {
        val PLANT = pos(0, 2, 0)
        val ABOVE = pos(0, 3, 0)
        val CONTROL = pos(8, 2, 0)
        val OWNER_SPOT = pos(4, 1, -2)

        val GROWING_STEP = 6.hours
        val GROWING_TIME = 20.seconds
        const val TICKS = 5

        // Longer than any one stage
        val LONG_AWAY = 24.hours
        val SOON = 10.minutes
    }
}
