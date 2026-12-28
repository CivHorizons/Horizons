package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.BED
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.aegis.AegisScenarioValues.BELOW
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Furniture that fills several blocks, placed outside a Citadel's field so that part of it reaches in.
 *
 * The Citadel stands as in [CitadelScenarios]. A bed at [EDGE] is just past the field, and the half of it nearer the
 * Citadel is inside. One at [PAST_EDGE] is outside altogether. A door at [BELOW] has only its top half in the field.
 */
@Scenarios
class AegisFootprintScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger can't place a bed that reaches into a Citadel's field and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)
        ageAegis(BLOCK, 24f)

        stranger.tryPlace(BED, EDGE)
        expectBlock(EDGE, null)
        expectBlock(REACHED, null)
        stranger.expectChat(STOPPED_PLACE)
        expectAegisStrength(BLOCK, aegis.config.citadel.strength - 1f)
    }

    @Scenario
    fun `a stranger can't stand a door that reaches up into a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)
        ageAegis(BLOCK, 24f)

        stranger.tryPlace(DOOR, BELOW)
        expectBlock(BELOW, null)
        expectBlock(BELOW.offset(dy = 1), null)
        stranger.expectChat(STOPPED_PLACE)
        expectAegisStrength(BLOCK, aegis.config.citadel.strength - 1f)
    }

    @Scenario
    fun `members place a bed that reaches into their Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        raiseCitadel(owner, member)

        member.place(BED, EDGE)
        expectBlock(REACHED, BED)
        member.expectNoChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger places a bed that stops at the edge of a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)

        stranger.place(BED, PAST_EDGE)
        expectBlock(PAST_EDGE.offset(dx = 1), BED)
        stranger.expectNoChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = false)
    }

    private fun HorizonsScenarioContext.raiseCitadel(owner: Actor, vararg members: Actor) {
        val group = owner.createGroup("Keep", *members)
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
    }

    private companion object {
        // A bed fills two blocks towards the Citadel and two up, and the field starts at the height of its upper half
        val EDGE = pos(-17, 1, 0)
        val REACHED = pos(-16, 2, 0)
        val PAST_EDGE = pos(-18, 1, 0)
        val STRANGER_SPOT = pos(-20, 1, 0)
    }
}
