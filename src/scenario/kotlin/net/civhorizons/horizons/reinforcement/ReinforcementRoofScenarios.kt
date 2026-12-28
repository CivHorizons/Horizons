package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.ROOF
import net.civhorizons.horizons.ScenarioItems.ROOF_CORNER
import net.civhorizons.horizons.ScenarioItems.ROOF_INNER_CORNER
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Shallow roofs, which become a corner two blocks wide when another is placed across their back or front, and split up
 * again. A corner mustn't replace a reinforced roof, and a reinforced one mustn't leave part of itself behind.
 *
 * Two roofs lie at [BLOCK] and [EAST], each reaching one block back. The owner stands at [OWNER_SPOT], and strangers at
 * [STRANGER_SPOT] in reach of every spot.
 */
@Scenarios
class ReinforcementRoofScenarios : ScenarioSuite {

    @Scenario
    fun `a roof placed behind others doesn't make a corner over a reinforced one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        placeRoofs(owner)
        reinforce(EAST, group)

        stranger.placeTurned(ROOF, BEHIND, Rotation.TwoSeventy)
        expectIntact(EAST, ROOF, group)
        expectIntact(EAST.offset(dz = -1), ROOF, group)
    }

    @Scenario
    fun `a roof placed in front of others doesn't make a corner over a reinforced one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        placeRoofs(owner)
        reinforce(EAST, group)

        stranger.placeTurned(ROOF, IN_FRONT, Rotation.TwoSeventy)
        expectIntact(EAST, ROOF, group)
        expectIntact(EAST.offset(dz = -1), ROOF, group)
    }

    @Scenario
    fun `a roof placed beside a reinforced corner doesn't split it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        placeRoofs(owner)
        owner.placeTurned(ROOF, BEHIND, Rotation.TwoSeventy)
        expectCorner(ROOF_CORNER)
        reinforce(BLOCK, group)

        stranger.tryPlace(ROOF, WEST)
        for (part in CORNER) expectIntact(part, ROOF_CORNER, group)
    }

    @Scenario
    fun `a member's reinforced roofs become one reinforced corner, and the spare material comes back`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        placeRoofs(owner)
        reinforce(BLOCK, group)
        reinforce(EAST, group)
        owner.clearInventory()

        owner.placeTurned(ROOF, BEHIND, Rotation.TwoSeventy)
        for (part in CORNER) expectIntact(part, ROOF_CORNER, group)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `unreinforced roofs become a corner and split again`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        placeRoofs(owner)

        stranger.placeTurned(ROOF, BEHIND, Rotation.TwoSeventy)
        expectCorner(ROOF_CORNER)

        stranger.tryPlace(ROOF, WEST)
        expectCorner(ROOF)
    }

    @Scenario
    fun `unreinforced roofs become a corner when one is placed in front of them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        placeRoofs(owner)

        stranger.placeTurned(ROOF, IN_FRONT, Rotation.TwoSeventy)
        expectCorner(ROOF_INNER_CORNER)
    }

    // Two side by side, which is as wide as a corner
    private fun HorizonsScenarioContext.placeRoofs(builder: Actor) {
        builder.place(ROOF, BLOCK)
        builder.place(ROOF, EAST)
    }

    private fun HorizonsScenarioContext.expectCorner(blockId: String) {
        for (part in CORNER) expectBlock(part, blockId)
    }

    private companion object {
        val EAST = pos(1, 1, 0)
        val WEST = pos(-1, 1, 0)
        val STRANGER_SPOT = pos(-3, 1, 0)

        // Where a roof turned by 270 degrees lies across the back and the front of the two
        val BEHIND = pos(0, 1, -2)
        val IN_FRONT = pos(0, 1, 1)

        // Every space the two roofs fill, and the corner they become
        val CORNER = listOf(BLOCK, EAST, BLOCK.offset(dz = -1), EAST.offset(dz = -1))
    }
}
