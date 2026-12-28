package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.ScenarioItems.WIDE_DOOR
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Blocks that change shape to join the ones beside them: chests become one large chest, and a wide door turns to face
 * another door. The new shape can reach into spaces next to it, where it mustn't replace a reinforced block.
 *
 * The first block stands at [BLOCK] and a stranger places the next one at [EAST] of it. The owner stands at
 * [OWNER_SPOT], and strangers at [STRANGER_SPOT] in reach of every spot.
 */
@Scenarios
class ReinforcementGrowthScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's chest doesn't take over the reinforced chest beside it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        fillChest(BLOCK, CONTENTS)

        stranger.tryPlace(CHEST, EAST)
        expectIntact(BLOCK, CHEST, group)
        expectChest(BLOCK, CONTENTS)
        expectBlock(EAST, CHEST)
    }

    @Scenario
    fun `two unreinforced chests become one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        owner.place(CHEST, BLOCK)
        fillChest(BLOCK, CONTENTS)

        stranger.tryPlace(CHEST, EAST)
        expectBlock(BLOCK, LARGE_CHEST)
        expectBlock(EAST, LARGE_CHEST)
        expectChest(EAST, CONTENTS)
    }

    @Scenario
    fun `a stranger's wide door doesn't turn over the reinforced door beside it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, BLOCK, group)

        stranger.tryPlace(WIDE_DOOR, EAST)
        expectIntact(BLOCK, DOOR, group)
        expectIntact(BLOCK.offset(dy = 1), DOOR, group)
    }

    @Scenario
    fun `a stranger's wide door doesn't turn over reinforced stone above their own door`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        for (stone in ABOVE_DOOR) owner.placeReinforced(STONE, stone, group)
        stranger.place(DOOR, BLOCK)

        stranger.tryPlace(WIDE_DOOR, EAST)
        for (stone in ABOVE_DOOR) expectIntact(stone, STONE, group)
    }

    @Scenario
    fun `a wide door turns over an unreinforced door and the stone above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        for (stone in ABOVE_DOOR) owner.place(STONE, stone)
        owner.place(DOOR, BLOCK)

        stranger.tryPlace(WIDE_DOOR, EAST)
        expectBlock(BLOCK, WIDE_DOOR)
        for (stone in ABOVE_DOOR) expectBlock(stone, WIDE_DOOR)
        expectBlock(EAST.offset(dx = 1), null)
    }

    private companion object {
        val EAST = pos(1, 1, 0)
        val STRANGER_SPOT = pos(-3, 1, 0)

        // The two blocks above a door, as high as a wide door reaches
        val ABOVE_DOOR = listOf(pos(0, 3, 0), pos(0, 4, 0))

        val CONTENTS = mapOf(STONE to 5)
    }
}
