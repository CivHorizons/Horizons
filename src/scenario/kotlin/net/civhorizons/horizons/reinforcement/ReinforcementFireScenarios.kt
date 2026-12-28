package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.FIRE
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.ScenarioItems.PLANKS
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * Fire next to reinforced blocks. It shares the space of the block it burns, takes a step every two seconds, and burns
 * the block away by chance once it is hot enough: at 1 in 2 per step for wood, and 9 in 10 for furniture.
 *
 * Fire isn't put out between scenarios, so each has a world of its own. The owner stands well away, at [OWNER_SPOT].
 */
@Scenarios
class ReinforcementFireScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `fire that burns away planks leaves the reinforced ones beside them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        for (dx in ROW) {
            owner.placeReinforced(PLANKS, WALL.offset(dx = dx), group)
            owner.place(PLANKS, FUEL.offset(dx = dx))
        }

        for (dx in ROW) setFluid(FUEL.offset(dx = dx), FIRE)
        for (dx in ROW) expectBurned(FUEL.offset(dx = dx))
        // The fire takes 6 steps to get hot enough in the planks beside, then has 4 more chances at each of them
        advanceTicks(SPREAD_TICKS)
        for (dx in ROW) {
            expectBlock(WALL.offset(dx = dx), PLANKS)
            expectReinforced(WALL.offset(dx = dx), group)
            expectDamaged(WALL.offset(dx = dx), damaged = false)
        }
    }

    @Scenario(ownWorld = true)
    fun `fire on every part of a reinforced door doesn't burn it`() = scenario {
        expectFireproof(DOOR, otherPart = { it.offset(dy = 1) })
    }

    @Scenario(ownWorld = true)
    fun `fire on every part of a reinforced large chest doesn't burn it`() = scenario {
        expectFireproof(LARGE_CHEST, otherPart = { it.offset(dx = -1) })
    }

    @Scenario(ownWorld = true)
    fun `fire burns away unreinforced planks, doors and chests`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val spots = listOf(PLANKS, DOOR, LARGE_CHEST).withIndex().associate { (i, item) -> item to pos(4 * i, 1, 0) }

        for ((item, spot) in spots) owner.place(item, spot)
        for (spot in spots.values) setFluid(spot, FIRE)
        for (spot in spots.values) expectBurned(spot)
    }

    // A burning unreinforced one beside it shows the fire is hot enough
    private fun HorizonsScenarioContext.expectFireproof(item: String, otherPart: (Pos) -> Pos) {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(item, WALL, group)
        owner.place(item, SEPARATE)
        check(blockAt(otherPart(WALL))?.id == item) { "The other part of $item isn't at ${otherPart(WALL)}" }

        for (part in listOf(WALL, SEPARATE).flatMap { listOf(it, otherPart(it)) }) setFluid(part, FIRE)
        expectBurned(SEPARATE)
        advanceTicks(BURN_TICKS)
        expectBlock(WALL, item)
        expectBlock(otherPart(WALL), item)
        expectReinforced(WALL, group)
        expectDamaged(WALL, damaged = false)
    }

    private fun HorizonsScenarioContext.expectBurned(at: Pos) {
        eventually("$at burns away", within = BURN_TIME, explain = { "It is ${blockAt(at)?.id}" }) {
            blockAt(at)?.id.let { it == null || it == "Empty" }
        }
    }

    private companion object {
        val ROW = 0..5
        val WALL = pos(0, 1, 0)
        val FUEL = pos(0, 1, 1)

        // Far enough from WALL that fire can't spread between them
        val SEPARATE = pos(6, 1, 0)
        val OWNER_SPOT = pos(2, 1, -4)

        val BURN_TIME = 40.seconds

        // Ten steps of fire, and five
        const val SPREAD_TICKS = 600
        const val BURN_TICKS = 300
    }
}
