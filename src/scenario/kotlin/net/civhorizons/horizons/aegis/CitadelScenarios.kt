package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.BELOW
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OUTSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.SOUTH_OF_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.world.shape.FaceShape
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Citadel Aegis: a field from its base to the sky that stops strangers building.
 *
 * Each scenario has its own patch of flat ground. The Citadel stands at [BLOCK], on a stone at [PEDESTAL], so there is
 * room below its field. Its owner stands at [OWNER_SPOT]. Strangers start at [STRANGER_SPOT], outside the field.
 */
@Scenarios
class CitadelScenarios : ScenarioSuite {

    @Scenario
    fun `reinforcing a Citadel raises its field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")

        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        expectAegis(BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger can't build inside a Citadel's field and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        check(!stranger.tryPlace(STONE, INSIDE)) { "The stranger built inside the field" }
        stranger.expectChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = true)
    }

    @Scenario
    fun `members build freely inside their Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        member.place(STONE, INSIDE)
        member.expectNoChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger builds freely below a Citadel and past its edge`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        stranger.place(STONE, BELOW)
        stranger.place(STONE, OUTSIDE)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario
    fun `a Citadel worn to nothing stops nobody`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        setAegisStrength(BLOCK, 1f)

        check(!stranger.tryPlace(STONE, INSIDE)) { "The last of its strength didn't stop the stranger" }
        stranger.place(STONE, INSIDE)
    }

    @Scenario
    fun `a new Citadel starts at a tenth of its strength and grows to full over a day`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        val full = aegis.config.citadel.strength

        expectAegisStrength(BLOCK, full * 0.1f)
        ageAegis(BLOCK, 12f)
        expectAegisStrength(BLOCK, full * 0.55f)
        ageAegis(BLOCK, 12f)
        expectAegisStrength(BLOCK, full)
    }

    @Scenario
    fun `wear on a young Citadel stays until it is repaired`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        val young = aegis.config.citadel.strength * 0.1f

        check(!stranger.tryPlace(STONE, INSIDE)) { "The young Citadel didn't stop the stranger" }
        ageAegis(BLOCK, 24f)
        expectAegisStrength(BLOCK, young - 1f)
    }

    @Scenario
    fun `losing its reinforcement takes a Citadel's field away`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        removeReinforcement(BLOCK)
        expectNoAegis(BLOCK)
        stranger.place(STONE, INSIDE)
    }

    @Scenario
    fun `a Citadel goes flat on a side a block is placed against, and back when it's broken`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        // It stands on the pedestal, so its bottom is always covered
        expectShape(BLOCK, "Covered_D")

        owner.place(STONE, SOUTH_OF_BLOCK)
        expectShape(BLOCK, "Covered_SD")

        owner.breakBlock(SOUTH_OF_BLOCK)
        expectShape(BLOCK, "Covered_D")
    }

    @Scenario
    fun `a Citadel with nothing around it shows its pillar on every face`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        owner.breakBlock(PEDESTAL)
        expectShape(BLOCK, FaceShape.OPEN)
        expectAegis(BLOCK)
    }

    @Scenario
    fun `a Citadel placed against blocks takes their shape at once, and keeps its field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.place(STONE, SOUTH_OF_BLOCK)
        owner.place(STONE, BLOCK.offset(dy = 1))
        owner.placeAegis(CITADEL, BLOCK)
        reinforce(BLOCK, group)

        expectShape(BLOCK, "Covered_SUD")
        expectAegis(BLOCK, worn = false)
        check(!stranger.tryPlace(STONE, INSIDE)) { "The stranger built inside the field" }
    }
}
